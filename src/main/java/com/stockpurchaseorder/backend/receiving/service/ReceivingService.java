package com.stockpurchaseorder.backend.receiving.service;

import com.stockpurchaseorder.backend.receiving.dto.*;
import com.stockpurchaseorder.backend.common.dto.PageResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Service
public class ReceivingService {
    private final JdbcTemplate jdbc;
    public ReceivingService(JdbcTemplate jdbc){this.jdbc=jdbc;}
    private record Existing(long id,String fingerprint) {}
    private record Header(long id,long orderId,Long actor,Instant recordedAt,String status) {}
    private record JoinedReceipt(Header header,ReceiptResponse.Line line) {}
    private record OrderLine(String sku,int ordered,int received) {}

    @Transactional
    public ReceiptResponse receive(long orderId,long actor,ReceiptRequest request){
        var quantities=new TreeMap<String,Integer>();
        for(var line:request.lines()){
            if(quantities.putIfAbsent(line.sku(),line.quantity())!=null)
                throw error(HttpStatus.BAD_REQUEST,"Duplicate receipt SKU: "+line.sku());
        }
        String fingerprint=fingerprint(quantities);
        // Serialize every receipt for the same order, including idempotent retries.
        var statuses=jdbc.query("select status from purchase_order where id=? for update",(rs,n)->rs.getString(1),orderId);
        if(statuses.isEmpty())throw error(HttpStatus.NOT_FOUND,"Purchase order not found");
        var existing=jdbc.query("select id,request_fingerprint from receipt where purchase_order_id=? and idempotency_key=?",
            (rs,n)->new Existing(rs.getLong(1),rs.getString(2)),orderId,request.idempotencyKey());
        if(!existing.isEmpty()){
            var receipt=existing.getFirst();
            if(!receipt.fingerprint().equals(fingerprint))throw error(HttpStatus.CONFLICT,"Receipt key already used with different quantities");
            return getReceipt(receipt.id());
        }
        if(!Set.of("APPROVED","PARTIALLY_RECEIVED").contains(statuses.getFirst()))
            throw error(HttpStatus.CONFLICT,"Only approved or partially received orders can accept deliveries");
        var lines=new TreeMap<String,OrderLine>();
        jdbc.query("select sku,ordered_quantity,received_quantity from purchase_order_line where purchase_order_id=?",
            (rs,n)->new OrderLine(rs.getString(1),rs.getInt(2),rs.getInt(3)),orderId).forEach(line->lines.put(line.sku(),line));
        for(var entry:quantities.entrySet()){
            var line=lines.get(entry.getKey());
            if(line==null)throw error(HttpStatus.UNPROCESSABLE_CONTENT,"SKU is not on this order: "+entry.getKey());
            if(entry.getValue()>line.ordered()-line.received())
                throw error(HttpStatus.CONFLICT,"Quantity exceeds outstanding units for "+entry.getKey());
        }
        // Acquire product locks in a stable order across different purchase orders.
        // This also serializes creation/update of each stock balance.
        for(String sku:quantities.keySet()){
            jdbc.queryForObject("select sku from product where sku=? for update",String.class,sku);
            var balance=jdbc.query("select quantity_on_hand from inventory_balance where sku=?",(rs,n)->rs.getInt(1),sku);
            if(!balance.isEmpty()&&(long)balance.getFirst()+quantities.get(sku)>Integer.MAX_VALUE)
                throw error(HttpStatus.CONFLICT,"Inventory quantity limit exceeded for "+sku);
        }
        boolean complete=lines.values().stream().allMatch(line->line.ordered()-line.received()==quantities.getOrDefault(line.sku(),0));
        String next=complete?"RECEIVED":"PARTIALLY_RECEIVED";
        long receiptId=jdbc.queryForObject("insert into receipt(purchase_order_id,idempotency_key,request_fingerprint,order_status_after,recorded_by) values (?,?,?,?,?) returning id",Long.class,orderId,request.idempotencyKey(),fingerprint,next,actor);
        for(var entry:quantities.entrySet()){
            String sku=entry.getKey();int quantity=entry.getValue();
            int outstanding=lines.get(sku).ordered()-lines.get(sku).received()-quantity;
            jdbc.update("update purchase_order_line set received_quantity=received_quantity+? where purchase_order_id=? and sku=?",quantity,orderId,sku);
            jdbc.update("insert into receipt_line(receipt_id,purchase_order_id,sku,quantity,outstanding_quantity_after) values (?,?,?,?,?)",receiptId,orderId,sku,quantity,outstanding);
            jdbc.update("insert into inventory_balance(sku,quantity_on_hand) values (?,?) on conflict(sku) do update set quantity_on_hand=inventory_balance.quantity_on_hand+excluded.quantity_on_hand",sku,quantity);
            jdbc.update("insert into stock_movement(receipt_id,sku,quantity_change) values (?,?,?)",receiptId,sku,quantity);
        }
        jdbc.update("update purchase_order set status=? where id=?",next,orderId);
        return getReceipt(receiptId);
    }

    @Transactional(readOnly=true)
    public PageResponse<ReceiptResponse> history(long orderId,int page,int size){
        validatePage(page,size);
        if(jdbc.queryForObject("select count(*) from purchase_order where id=?",Long.class,orderId)==0)
            throw error(HttpStatus.NOT_FOUND,"Purchase order not found");
        long count=jdbc.queryForObject("select count(*) from receipt where purchase_order_id=?",Long.class,orderId);
        // Page receipt headers before joining lines so a multi-line receipt never splits across pages.
        var joined = jdbc.query("""
                with page_headers as (
                    select id, purchase_order_id, recorded_by, recorded_at, order_status_after
                    from receipt where purchase_order_id=?
                    order by recorded_at desc, id desc limit ? offset ?
                )
                select h.id, h.purchase_order_id, h.recorded_by, h.recorded_at,
                       h.order_status_after, l.sku, l.quantity, l.outstanding_quantity_after
                from page_headers h left join receipt_line l on l.receipt_id=h.id
                order by h.recorded_at desc, h.id desc, l.sku
                """, (rs,n) -> new JoinedReceipt(
                    new Header(rs.getLong(1),rs.getLong(2),rs.getObject(3,Long.class),rs.getTimestamp(4).toInstant(),rs.getString(5)),
                    rs.getString(6)==null ? null : new ReceiptResponse.Line(rs.getString(6),rs.getInt(7),rs.getInt(8))),
                orderId,size,(long)page*size);
        var headers = new LinkedHashMap<Long, Header>();
        var lines = new LinkedHashMap<Long, List<ReceiptResponse.Line>>();
        for (var row : joined) {
            long id = row.header().id();
            headers.putIfAbsent(id,row.header());
            var receiptLines = lines.computeIfAbsent(id, ignored -> new ArrayList<>());
            if (row.line()!=null) receiptLines.add(row.line());
        }
        var receipts = headers.values().stream()
                .map(h -> new ReceiptResponse(h.id(),h.orderId(),h.actor(),h.recordedAt(),h.status(),List.copyOf(lines.get(h.id()))))
                .toList();
        return new PageResponse<>(receipts,page,size,count,pages(count,size));
    }

    private ReceiptResponse getReceipt(long id){
        var header=jdbc.queryForObject("select id,purchase_order_id,recorded_by,recorded_at,order_status_after from receipt where id=?",
            (rs,n)->new Header(rs.getLong(1),rs.getLong(2),rs.getObject(3,Long.class),rs.getTimestamp(4).toInstant(),rs.getString(5)),id);
        var lines=jdbc.query("select sku,quantity,outstanding_quantity_after from receipt_line where receipt_id=? order by sku",
            (rs,n)->new ReceiptResponse.Line(rs.getString(1),rs.getInt(2),rs.getInt(3)),id);
        return new ReceiptResponse(header.id(),header.orderId(),header.actor(),header.recordedAt(),header.status(),lines);
    }
    private String fingerprint(SortedMap<String,Integer> lines){
        try{
            var digest=MessageDigest.getInstance("SHA-256");
            lines.forEach((sku,quantity)->{
                byte[] bytes=sku.getBytes(StandardCharsets.UTF_8);
                digest.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.length).array());
                digest.update(bytes);
                digest.update(java.nio.ByteBuffer.allocate(4).putInt(quantity).array());
            });
            return HexFormat.of().formatHex(digest.digest());
        }catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    static void validatePage(int page,int size){
        if(page<0||size<1||size>100)throw error(HttpStatus.BAD_REQUEST,"Invalid pagination");
    }
    static int pages(long count,int size){return (int)Math.min(Integer.MAX_VALUE,(count+size-1)/size);}
    static ResponseStatusException error(HttpStatus status,String reason){return new ResponseStatusException(status,reason);}
}

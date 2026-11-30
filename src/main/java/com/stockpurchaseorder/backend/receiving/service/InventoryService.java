package com.stockpurchaseorder.backend.receiving.service;

import com.stockpurchaseorder.backend.common.dto.PageResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import java.time.Instant;

@Service
public class InventoryService {
    private final JdbcTemplate jdbc;
    public InventoryService(JdbcTemplate jdbc){this.jdbc=jdbc;}
    public record Balance(String sku,String productName,boolean active,int quantityOnHand){}
    public record Movement(long id,long receiptId,long purchaseOrderId,int quantityChange,Instant recordedAt,Long recordedBy){}

    @Transactional(readOnly=true)
    public PageResponse<Balance> list(int page,int size,String search){
        ReceivingService.validatePage(page,size);
        String query="%"+(search==null?"":search.strip().toLowerCase(java.util.Locale.ROOT).replace("!","!!").replace("%","!%").replace("_","!_"))+"%";
        String where=" where (lower(p.sku) like ? escape '!' or lower(p.name) like ? escape '!')";
        long count=jdbc.queryForObject("select count(*) from product p"+where,Long.class,query,query);
        var rows=jdbc.query("select p.sku,p.name,p.active,coalesce(b.quantity_on_hand,0) from product p left join inventory_balance b on b.sku=p.sku"+where+" order by p.sku limit ? offset ?",
            (rs,n)->new Balance(rs.getString(1),rs.getString(2),rs.getBoolean(3),rs.getInt(4)),query,query,size,(long)page*size);
        return new PageResponse<>(rows,page,size,count,ReceivingService.pages(count,size));
    }

    @Transactional(readOnly=true)
    public PageResponse<Movement> movements(String sku,int page,int size){
        ReceivingService.validatePage(page,size);
        if(jdbc.queryForObject("select count(*) from product where sku=?",Long.class,sku)==0)
            throw ReceivingService.error(HttpStatus.NOT_FOUND,"Product not found");
        long count=jdbc.queryForObject("select count(*) from stock_movement where sku=?",Long.class,sku);
        var rows=jdbc.query("select m.id,m.receipt_id,r.purchase_order_id,m.quantity_change,m.recorded_at,r.recorded_by from stock_movement m join receipt r on r.id=m.receipt_id where m.sku=? order by m.recorded_at desc,m.id desc limit ? offset ?",
            (rs,n)->new Movement(rs.getLong(1),rs.getLong(2),rs.getLong(3),rs.getInt(4),rs.getTimestamp(5).toInstant(),rs.getObject(6,Long.class)),sku,size,(long)page*size);
        return new PageResponse<>(rows,page,size,count,ReceivingService.pages(count,size));
    }
}

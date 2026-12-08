package com.stockpurchaseorder.backend.reporting;

import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ReportingService {
    private static final ZoneId BUSINESS_ZONE=ZoneId.of("Africa/Johannesburg");
    private final JdbcTemplate jdbc;
    public ReportingService(JdbcTemplate jdbc){this.jdbc=jdbc;}

    public record StatusCount(String status,long count){}
    public record Activity(String type,long orderId,String supplierName,Instant occurredAt,Long employeeId){}
    public record Dashboard(long orders,long drafts,long approvals,long approved,long rejected,long deliveries,long partial,long completed,long inventory,long unitsOnHand,long outOfStock,long receipts,Long employees,BigDecimal committedValue,List<StatusCount> statuses,List<Activity> activity){}
    public record SupplierTotal(long supplierId,String supplierName,long orders,BigDecimal committedValue,BigDecimal receivedValue,BigDecimal outstandingValue){}
    public record Procurement(LocalDate from,LocalDate to,long orders,long deliveries,long outstandingUnits,BigDecimal committedValue,BigDecimal receivedValue,BigDecimal outstandingValue,long receiptsInPeriod,List<StatusCount> statuses,List<SupplierTotal> suppliers){}

    private record InventoryTotals(long activeProducts, long unitsOnHand, long outOfStock){}

    private static final String COMMITTED="('APPROVED','PARTIALLY_RECEIVED','RECEIVED')";
    private static final String OPEN="('APPROVED','PARTIALLY_RECEIVED')";
    private long count(String sql,Object... args){return jdbc.queryForObject(sql,Long.class,args);}
    private BigDecimal amount(String sql,Object... args){return jdbc.queryForObject(sql,BigDecimal.class,args);}
    private List<StatusCount> statuses(String where,Object... args){
        return jdbc.query("select status,count(*) from purchase_order "+where+" group by status order by status",
            (rs,n)->new StatusCount(rs.getString(1),rs.getLong(2)),args);
    }
    private long statusCount(List<StatusCount> rows,String status){
        return rows.stream().filter(r->r.status().equals(status)).mapToLong(StatusCount::count).sum();
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Dashboard dashboard(boolean admin){
        var statuses=statuses("");
        long approved=statusCount(statuses,"APPROVED"),partial=statusCount(statuses,"PARTIALLY_RECEIVED");
        var activity=jdbc.query("""
            select type,order_id,supplier_name,occurred_at,employee_id from (
                select 'SUBMITTED' as type,o.id as order_id,s.name as supplier_name,o.submitted_at as occurred_at,o.submitted_by as employee_id
                from purchase_order o join supplier s on s.id=o.supplier_id where o.submitted_at is not null
                union all
                select case when o.rejection_reason is not null then 'REJECTED' else 'APPROVED' end,o.id,s.name,o.decided_at,o.decided_by
                from purchase_order o join supplier s on s.id=o.supplier_id where o.decided_at is not null
                union all
                select 'RECEIVED',o.id,s.name,r.recorded_at,r.recorded_by
                from receipt r join purchase_order o on o.id=r.purchase_order_id join supplier s on s.id=o.supplier_id
            ) events order by occurred_at desc,order_id desc,type limit 10
            """,(rs,n)->new Activity(rs.getString(1),rs.getLong(2),rs.getString(3),rs.getTimestamp(4).toInstant(),rs.getObject(5,Long.class)));
        // Every balance belongs to exactly one product (PK/FK on inventory_balance.sku).
        // Total units include inactive products; active products without a balance are out of stock.
        var inventory = jdbc.queryForObject("""
            select count(*) filter (where p.active),
                   coalesce(sum(b.quantity_on_hand),0),
                   count(*) filter (where p.active and coalesce(b.quantity_on_hand,0)=0)
            from product p left join inventory_balance b on b.sku=p.sku
            """, (rs,n)->new InventoryTotals(rs.getLong(1),rs.getLong(2),rs.getLong(3)));
        return new Dashboard(statuses.stream().mapToLong(StatusCount::count).sum(),statusCount(statuses,"DRAFT"),statusCount(statuses,"PENDING_APPROVAL"),approved,statusCount(statuses,"REJECTED"),
            approved+partial,partial,statusCount(statuses,"RECEIVED"),
            inventory.activeProducts(), inventory.unitsOnHand(), inventory.outOfStock(),
            count("select count(*) from receipt"),admin?count("select count(*) from app_user"):null,
            amount("select coalesce(sum(l.unit_price*l.ordered_quantity),0) from purchase_order_line l join purchase_order o on o.id=l.purchase_order_id where o.status in "+COMMITTED),
            statuses,activity);
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Procurement procurement(LocalDate from,LocalDate to){
        LocalDate today=LocalDate.now(BUSINESS_ZONE);
        if(to==null)to=today;
        if(from==null)from=to.minusDays(29);
        if(from.isBefore(LocalDate.of(2000,1,1))||to.isAfter(LocalDate.of(2100,12,31))||from.isAfter(to)||java.time.temporal.ChronoUnit.DAYS.between(from,to)>365)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Choose an inclusive date range of at most 366 days between 2000 and 2100");
        var start=from.atStartOfDay(BUSINESS_ZONE).toOffsetDateTime();
        var end=to.plusDays(1).atStartOfDay(BUSINESS_ZONE).toOffsetDateTime();
        var statuses=statuses("where created_at>=? and created_at<?",start,end);
        // Cohort by creation date, using current order status and cumulative receipts.
        var suppliers=jdbc.query("""
            select s.id,s.name,count(distinct o.id),
              coalesce(sum(case when o.status in ('APPROVED','PARTIALLY_RECEIVED','RECEIVED') then l.unit_price*l.ordered_quantity else 0 end),0),
              coalesce(sum(case when o.status in ('APPROVED','PARTIALLY_RECEIVED','RECEIVED') then l.unit_price*l.received_quantity else 0 end),0),
              coalesce(sum(case when o.status in ('APPROVED','PARTIALLY_RECEIVED') then l.unit_price*(l.ordered_quantity-l.received_quantity) else 0 end),0)
            from purchase_order o join supplier s on s.id=o.supplier_id left join purchase_order_line l on l.purchase_order_id=o.id
            where o.created_at>=? and o.created_at<? group by s.id,s.name order by 4 desc,s.id
            """,(rs,n)->new SupplierTotal(rs.getLong(1),rs.getString(2),rs.getLong(3),rs.getBigDecimal(4),rs.getBigDecimal(5),rs.getBigDecimal(6)),start,end);
        return new Procurement(from,to,statuses.stream().mapToLong(StatusCount::count).sum(),
            statusCount(statuses,"APPROVED")+statusCount(statuses,"PARTIALLY_RECEIVED"),
            count("select coalesce(sum(l.ordered_quantity-l.received_quantity),0) from purchase_order o join purchase_order_line l on l.purchase_order_id=o.id where o.status in "+OPEN+" and o.created_at>=? and o.created_at<?",start,end),
            suppliers.stream().map(SupplierTotal::committedValue).reduce(BigDecimal.ZERO,BigDecimal::add),
            suppliers.stream().map(SupplierTotal::receivedValue).reduce(BigDecimal.ZERO,BigDecimal::add),
            suppliers.stream().map(SupplierTotal::outstandingValue).reduce(BigDecimal.ZERO,BigDecimal::add),
            count("select count(*) from receipt where recorded_at>=? and recorded_at<?",start,end),statuses,suppliers);
    }
}

package com.stockpurchaseorder.backend.demo;
import org.springframework.jdbc.core.JdbcTemplate;
import java.math.BigDecimal;

/** Transactional fixture, never used by the employee application. */
final class DemoDataset {
    private final JdbcTemplate jdbc;
    DemoDataset(JdbcTemplate jdbc){this.jdbc=jdbc;}
    void initialize(){
        Boolean seeded=jdbc.queryForObject("select seeded from stockflow_demo_guard.environment where name='recruiter-demo-v1' for update",Boolean.class);
        if(Boolean.TRUE.equals(seeded)){
            if(count("select count(*) from app_user where enabled or email not like '%@stockflow-demo.example'")!=0)
                throw new IllegalStateException("Unexpected demo accounts");
            return;
        }
        for(String table:new String[]{"app_user","auth_session","refresh_token","account_token","supplier","product","supplier_product","purchase_order","purchase_order_line","receipt","receipt_line","inventory_balance","stock_movement"})
            if(count("select count(*) from "+table)!=0)throw new IllegalStateException("Demo requires an empty business database");
        long buyer=actor("buyer","PURCHASING_OFFICER"),approver=actor("reviewer","APPROVER"),warehouse=actor("warehouse","WAREHOUSE_OFFICER");
        long timber=supplier("Demo Timber & Hardware"),electrical=supplier("Demo Electrical Supplies"),plumbing=supplier("Demo Plumbing Supplies");
        product(timber,"DEMO-NAILS","Galvanised nails 1kg","65.00");
        product(timber,"DEMO-HAMMER","Claw hammer","149.00");
        product(electrical,"DEMO-CABLE","Electrical cable 10m","185.00");
        product(electrical,"DEMO-PLUG","Three-pin plug","28.50");
        product(plumbing,"DEMO-VALVE","Brass ball valve 15mm","89.99");
        product(plumbing,"DEMO-PIPE","PVC pipe 2m","49.00");
        order(timber,"DRAFT","DEMO-HAMMER",4,0,buyer,approver);
        order(plumbing,"PENDING_APPROVAL","DEMO-VALVE",5,0,buyer,approver);
        order(electrical,"APPROVED","DEMO-CABLE",8,0,buyer,approver);
        long partial=order(plumbing,"PARTIALLY_RECEIVED","DEMO-PIPE",20,12,buyer,approver);
        receipt(partial,"DEMO-PIPE",12,8,warehouse,"PARTIALLY_RECEIVED");
        long received=order(timber,"RECEIVED","DEMO-NAILS",10,10,buyer,approver);
        receipt(received,"DEMO-NAILS",10,0,warehouse,"RECEIVED");
        order(electrical,"REJECTED","DEMO-PLUG",10,0,buyer,approver);
        jdbc.update("update stockflow_demo_guard.environment set seeded=true where name='recruiter-demo-v1'");
    }
    private long count(String sql){return jdbc.queryForObject(sql,Long.class);}
    private long actor(String name,String role){return jdbc.queryForObject("insert into app_user(email,role,enabled) values (?,?,false) returning id",Long.class,name+"@stockflow-demo.example",role);}
    private long supplier(String name){return jdbc.queryForObject("insert into supplier(name) values (?) returning id",Long.class,name);}
    private void product(long supplier,String sku,String name,String price){
        BigDecimal value=new BigDecimal(price);
        jdbc.update("insert into product(sku,name,unit_price) values (?,?,?)",sku,name,value);
        jdbc.update("insert into supplier_product(supplier_id,sku,unit_price) values (?,?,?)",supplier,sku,value);
    }
    private long order(long supplier,String status,String sku,int ordered,int received,long buyer,long approver){
        boolean submitted=!status.equals("DRAFT"),decided=submitted&&!status.equals("PENDING_APPROVAL");
        long id=jdbc.queryForObject("""
            insert into purchase_order(supplier_id,status,created_at,submitted_by,submitted_at,decided_by,decided_at,rejection_reason)
            values (?,?,now()-interval '3 days',?,case when ? then now()-interval '2 days' end,
            ?,case when ? then now()-interval '1 day' end,?) returning id
            """,Long.class,supplier,status,submitted?buyer:null,submitted,decided?approver:null,decided,status.equals("REJECTED")?"Demo: budget review required":null);
        jdbc.update("""
            insert into purchase_order_line(purchase_order_id,sku,ordered_quantity,received_quantity,unit_price,product_name)
            select ?,p.sku,?,?,sp.unit_price,p.name from product p join supplier_product sp on sp.sku=p.sku
            where p.sku=? and sp.supplier_id=?
            """,id,ordered,received,sku,supplier);
        return id;
    }
    private void receipt(long order,String sku,int quantity,int outstanding,long actor,String status){
        long id=jdbc.queryForObject("""
            insert into receipt(purchase_order_id,idempotency_key,request_fingerprint,order_status_after,recorded_by,recorded_at)
            values (?,?,?,?,?,now()-interval '12 hours') returning id
            """,Long.class,order,"demo-"+order,"demo-seed-"+order,status,actor);
        jdbc.update("insert into receipt_line(receipt_id,purchase_order_id,sku,quantity,outstanding_quantity_after) values (?,?,?,?,?)",id,order,sku,quantity,outstanding);
        jdbc.update("insert into inventory_balance(sku,quantity_on_hand) values (?,?)",sku,quantity);
        jdbc.update("insert into stock_movement(receipt_id,sku,quantity_change,recorded_at) values (?,?,?,now()-interval '12 hours')",id,sku,quantity);
    }
}

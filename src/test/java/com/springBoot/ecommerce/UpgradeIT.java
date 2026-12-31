package com.springBoot.ecommerce;

import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import static org.junit.jupiter.api.Assertions.*;

class UpgradeIT {
    @ParameterizedTest
    @ValueSource(booleans={false,true})
    void upgradePopulatedVersionOne(boolean pauseAtSix) throws Exception {
        String port = System.getenv("SHOP_TEST_PORT");
        assertTrue(java.util.Set.of("13394","13395").contains(port),"Use the isolated Phase 3 verification project");
        String url = "jdbc:mysql://127.0.0.1:"+port+(pauseAtSix?"/shop_v6":"/shop_upgrade")+"?sslMode=REQUIRED";
        var ds = new DriverManagerDataSource(url,"shop_it",System.getenv("SHOP_TEST_PASSWORD"));
        var db = new JdbcTemplate(ds);
        assertEquals(0, db.queryForObject("select count(*) from information_schema.tables where table_schema=database()",Integer.class),
                "Upgrade rehearsal requires a fresh isolated volume");
        // Model a Phase 1 database with no Flyway history. Verify the reviewed DDL before explicit baseline.
        var schema = new ClassPathResource("db/migration/V1__phase_one.sql");
        assertEquals(java.nio.file.Files.readString(java.nio.file.Path.of("scripts/phase1-schema.sql")).replace("\r",""),
                schema.getContentAsString(java.nio.charset.StandardCharsets.UTF_8).replace("\r",""));
        new ResourceDatabasePopulator(schema).execute(ds);
        assertEquals(11,db.queryForObject("select count(*) from information_schema.tables where table_schema=database()",Integer.class));
        db.update("insert into users(user_name,email,password) values('legacy','legacy@example.org',?)",
                java.util.UUID.randomUUID().toString());
        db.update("insert into roles(role_name) values('ROLE_USER')");
        db.update("insert into user_role values(1,1)");
        db.update("insert into addresses(user_id,street,building,city,state,country,pincode) values(1,'Street','Block','City','State','India','620001')");
        db.update("insert into category(category_name) values('Legacy')");
        db.update("insert into products(category_id,seller_id,product_name,description,price,special_price,discount,quantity) values(1,1,'Notebook','Pages',199.99,179.99,10,3)");
        db.update("insert into carts(user_id,total_price) values(1,179.99)");
        db.update("insert into cart_items(cart_id,product_id,quantity,discount,product_price) values(1,1,1,10,179.99)");
        db.update("insert into payments(payment_method,pg_status) values('COD','DUE')");
        db.update("insert into orders(request_key,email,delivery_address,original_address_id,payment_id,total_amount,order_status) values('legacy','legacy@example.org','Block',1,1,359.98,'CONFIRMED')");
        db.update("insert into order_items(order_id,product_id,quantity,product_name,discount,ordered_product_price) values(1,1,2,'Notebook',10,179.99)");
        // Historical provider rows include a missing reference and an already refunded payment.
        db.update("insert into payments(payment_method,pg_status,reference_id) values('RAZORPAY','PAID',null),('RAZORPAY','REFUNDED','old-ref'),('RAZORPAY','PAID','paid-ref')");
        db.update("""
                insert into orders(request_key,email,payment_id,total_amount,order_status) values
                ('without-ref','legacy@example.org',2,12.34,'CONFIRMED'),
                ('refunded','legacy@example.org',3,56.78,'CANCELLED'),
                ('paid','legacy@example.org',4,90.12,'CONFIRMED')
                """);
        var flyway = Flyway.configure().dataSource(ds).baselineVersion("1").baselineOnMigrate(false).cleanDisabled(true).load();
        flyway.baseline();
        if (pauseAtSix) {
            var old = Flyway.configure().dataSource(ds).target("6").cleanDisabled(true).load();
            assertEquals(5,old.migrate().migrationsExecuted);
            old.validate();
            db.update("insert into users(user_name,email,password) values('successor','new@example.org',?)",
                    java.util.UUID.randomUUID().toString());
            db.update("update products set seller_id=2 where product_id=1");
            db.update("""
                    insert into refund_request(order_id,receipt,amount,state,due,attempts) values
                    (2,?,12.34,'REQUESTED',0,0),(3,?,56.78,'COMPLETED',0,1),(4,?,90.12,'CHECKING',0,1)
                    """,java.util.UUID.randomUUID().toString(),java.util.UUID.randomUUID().toString(),
                    java.util.UUID.randomUUID().toString());
        }
        var v7 = Flyway.configure().dataSource(ds).target("7").cleanDisabled(true).load();
        assertEquals(pauseAtSix ? 1 : 6,v7.migrate().migrationsExecuted);
        var v11=Flyway.configure().dataSource(ds).target("11").cleanDisabled(true).load();
        var totals=db.queryForList("select order_id,total_amount,payment_id from orders order by order_id");
        assertEquals(4,v11.migrate().migrationsExecuted);
        v11.validate();
        assertEquals(totals,db.queryForList("select order_id,total_amount,payment_id from orders order by order_id"));
        assertEquals(0,db.queryForObject("select count(*) from orders where coupon_code is not null or coupon_discount<>0",Integer.class));
        assertEquals(0,db.queryForObject("select count(*) from users where email_verified=true",Integer.class));
        assertEquals(7,db.queryForObject("""
                select count(distinct index_name) from information_schema.statistics where table_schema=database()
                and index_name in ('review_listing','coupon_usage','return_jobs','order_summary','product_stock','action_jobs','action_user')
                """,Integer.class));
        assertEquals(1,flyway.migrate().migrationsExecuted);
        flyway.validate();
        assertEquals(0,flyway.migrate().migrationsExecuted);
        assertEquals(1,db.queryForObject("""
                select count(*) from users u join user_role ur using(user_id) join roles r using(role_id)
                join addresses a using(user_id) join carts c using(user_id) join cart_items ci using(cart_id)
                join products p using(product_id) join category g using(category_id)
                join orders o on o.email=u.email and o.original_address_id=a.address_id
                join payments pay on pay.payment_id=o.payment_id
                join order_items i on i.order_id=o.order_id and i.product_id=p.product_id
                where u.user_name='legacy' and r.role_name='ROLE_USER' and g.category_name='Legacy'
                and p.quantity=3 and p.special_price=179.99 and p.price=199.99 and ci.quantity=1
                and i.seller_snapshot=1 and i.seller_verified=false and i.quantity=2 and i.product_name='Notebook'
                and i.ordered_product_price*i.quantity=o.total_amount and o.total_amount=359.98
                and pay.payment_method='COD' and pay.pg_status='DUE' and o.order_status='CONFIRMED'
                """,Integer.class));
        assertEquals(pauseAtSix ? 2 : 1, db.queryForObject("select seller_id from products where product_id=1",Integer.class));
        assertEquals(0,db.queryForObject("select count(*) from capture_evidence",Integer.class));
        assertEquals(0,db.queryForObject("select count(*) from payment_intent where order_id=2 or provider_payment is not null",Integer.class));
        assertEquals(2,db.queryForObject("select count(*) from payment_intent where reference_id in ('old-ref','paid-ref') and state='CLOSED'",Integer.class));
        assertEquals(1,db.queryForObject("select count(*) from payments where payment_id=2 and reference_id is null and pg_status='PAID'",Integer.class));
        assertEquals(1,db.queryForObject("select count(*) from payments where payment_id=3 and pg_status='REFUNDED'",Integer.class));
        if (pauseAtSix) {
            assertEquals(2,db.queryForObject("select count(*) from refund_request where state='MANUAL'",Integer.class));
            assertEquals(2,db.queryForObject("select count(*) from reconciliation_audit where action_code='LEGACY_REFUND_REVIEW'",Integer.class));
            assertEquals(1,db.queryForObject("select count(*) from refund_request where order_id=3 and state='COMPLETED' and amount=56.78",Integer.class));
        }
        var factory = new LocalContainerEntityManagerFactoryBean();
        factory.setDataSource(ds);
        factory.setPackagesToScan("com.springBoot.ecommerce.model");
        factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        factory.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto","validate",
                "hibernate.physical_naming_strategy","org.hibernate.boot.model.naming.PhysicalNamingStrategySnakeCaseImpl"));
        factory.afterPropertiesSet();
        factory.destroy();
    }
}

package com.springBoot.ecommerce;

import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import static org.junit.jupiter.api.Assertions.*;

class UpgradeIT {
    @Test void upgradePopulatedVersionOne() throws Exception {
        String port = System.getenv("SHOP_TEST_PORT");
        assertTrue(java.util.Set.of("13394","13395").contains(port),"Use the isolated Phase 3 verification project");
        String url = "jdbc:mysql://127.0.0.1:"+port+"/shop_upgrade?sslMode=REQUIRED";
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
        var flyway = Flyway.configure().dataSource(ds).baselineVersion("1").baselineOnMigrate(false).cleanDisabled(true).load();
        flyway.baseline();
        assertEquals(5,flyway.migrate().migrationsExecuted);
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
                and i.seller_snapshot=p.seller_id and i.quantity=2 and i.product_name='Notebook'
                and i.ordered_product_price*i.quantity=o.total_amount and o.total_amount=359.98
                and pay.payment_method='COD' and pay.pg_status='DUE' and o.order_status='CONFIRMED'
                """,Integer.class));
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

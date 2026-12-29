package com.springBoot.ecommerce;

import java.sql.DriverManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class UpgradeIT {
    @Test void upgradePopulatedVersionOne() throws Exception {
        String port = System.getenv("SHOP_TEST_PORT");
        assertTrue(java.util.Set.of("13391","13393").contains(port));
        String url = "jdbc:mysql://127.0.0.1:"+port+"/shop_upgrade?sslMode=REQUIRED";
        String password = System.getenv("SHOP_TEST_PASSWORD");
        var config = Flyway.configure().dataSource(url, "shop_it", password);
        config.target("1").load().migrate();
        try (var c = DriverManager.getConnection(url,"shop_it",password);
             var sql = c.createStatement()) {
            sql.executeUpdate("insert into category(category_name) values ('Legacy')");
            sql.executeUpdate("insert into products(category_id,product_name,description,price,special_price,discount,quantity) "
                    + "values (1,'Notebook','Pages',199.99,179.99,10,3)");
            var latest = Flyway.configure().dataSource(url,"shop_it",password).load();
            assertTrue(latest.migrate().migrationsExecuted > 0);
            latest.validate();
            assertEquals(0,latest.migrate().migrationsExecuted);
            try (var result = sql.executeQuery("select quantity,special_price from products where product_id=1")) {
                assertTrue(result.next());
                assertEquals(3,result.getInt(1));
                assertEquals("179.99",result.getBigDecimal(2).toPlainString());
            }
        }
    }
}

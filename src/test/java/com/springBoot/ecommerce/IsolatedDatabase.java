package com.springBoot.ecommerce;

import java.util.Base64;
import java.security.SecureRandom;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

abstract class IsolatedDatabase {
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        String port = System.getenv("SHOP_TEST_PORT");
        String password = System.getenv("SHOP_TEST_PASSWORD");
        boolean mysql = port != null;
        if (mysql && (!port.matches("[0-9]{4,5}") || Integer.parseInt(port) < 1024 || Integer.parseInt(port) == 3306
                || Integer.parseInt(port) > 65535 || password == null || !password.matches("[a-f0-9]{32}"))) {
            throw new IllegalStateException("Use the disposable MySQL runner");
        }
        String url = mysql ? "jdbc:mysql://127.0.0.1:" + port + "/shop_test?sslMode=REQUIRED"
                : "jdbc:h2:mem:shop" + java.util.UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=0";
        properties.add("spring.datasource.url", () -> url);
        properties.add("spring.datasource.hikari.jdbc-url", () -> url);
        properties.add("spring.datasource.username", () -> mysql ? "shop_it" : "sa");
        String testPassword = mysql ? password : java.util.UUID.randomUUID().toString();
        properties.add("spring.datasource.password", () -> testPassword);
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        properties.add("spring.app.jwtSecret", () -> Base64.getEncoder().encodeToString(key));
    }
}

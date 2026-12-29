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
        if (mysql && (!port.matches("[0-9]{4,5}") || Integer.parseInt(port) < 1024 || port.equals("3306")
                || Integer.parseInt(port) > 65535 || password == null || !password.matches("[a-f0-9]{32}"))) {
            throw new IllegalStateException("Use the disposable MySQL runner");
        }
        String url = mysql ? "jdbc:mysql://127.0.0.1:" + port + "/shop_test?sslMode=REQUIRED"
                : "jdbc:h2:mem:shop;MODE=MySQL;DB_CLOSE_DELAY=-1";
        properties.add("spring.datasource.url", () -> url);
        properties.add("spring.datasource.hikari.jdbc-url", () -> url);
        properties.add("spring.datasource.username", () -> mysql ? "shop_it" : "sa");
        properties.add("spring.datasource.password", () -> mysql ? password : "");
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        properties.add("spring.app.jwtSecret", () -> Base64.getEncoder().encodeToString(key));
    }
}

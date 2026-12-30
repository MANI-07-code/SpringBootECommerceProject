package com.springBoot.ecommerce;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

@SpringBootApplication
public class ECommerceApplication {

    // Check before Hibernate or the pool can contact a database.
    @Bean
    static BeanFactoryPostProcessor requireDatabaseSettings(Environment env) {
        return factory -> {
            for (String field : new String[]{"url", "username", "password"}) {
                if (env.getProperty("spring.datasource." + field, "").isBlank()) {
                    throw new IllegalStateException("Missing database setting: " + field);
                }
            }
        };
    }

    public static void main(String[] args) {
        SpringApplication.run(ECommerceApplication.class, args);
    }

}

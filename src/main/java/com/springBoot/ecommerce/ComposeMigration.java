package com.springBoot.ecommerce;

import org.flywaydb.core.Flyway;

/** One-shot Compose job, never used by the Windows development launcher. */
public final class ComposeMigration {
    private ComposeMigration() {}

    public static void main(String[] args) {
        Flyway flyway = Flyway.configure()
                .dataSource("jdbc:mysql://mysql:3306/shop_app?sslMode=REQUIRED",
                        "shop_it", System.getenv("SHOP_TEST_PASSWORD"))
                .baselineOnMigrate(false).cleanDisabled(true).load();
        flyway.migrate();
        flyway.validate();
    }
}

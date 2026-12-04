package com.salman.saga.order;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/** Demo catalog. The same SKUs are stocked by the inventory service (HD-03 starts sold out). */
@Component
class CatalogSeeder implements CommandLineRunner {

    private final CatalogRepository catalog;

    CatalogSeeder(CatalogRepository catalog) {
        this.catalog = catalog;
    }

    @Override
    public void run(String... args) {
        if (catalog.count() > 0) {
            return;
        }
        catalog.saveAll(List.of(
                new CatalogItem("KB-01", "Mechanical Keyboard", new BigDecimal("129.99")),
                new CatalogItem("MS-02", "Wireless Mouse", new BigDecimal("49.99")),
                new CatalogItem("MN-27", "27\" 4K Monitor", new BigDecimal("399.00")),
                new CatalogItem("HD-03", "USB-C Hub", new BigDecimal("59.00"))));
    }
}

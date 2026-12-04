package com.salman.saga.inventory;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.List;

/** Demo stock. HD-03 starts at zero so you can watch the saga compensate with a refund. */
@Component
class StockSeeder implements CommandLineRunner {

    private final ProductRepository products;

    StockSeeder(ProductRepository products) {
        this.products = products;
    }

    @Override
    public void run(String... args) {
        if (products.count() > 0) {
            return;
        }
        products.saveAll(List.of(
                new Product("KB-01", "Mechanical Keyboard", 25),
                new Product("MS-02", "Wireless Mouse", 50),
                new Product("MN-27", "27\" 4K Monitor", 3),
                new Product("HD-03", "USB-C Hub", 0)));
    }
}

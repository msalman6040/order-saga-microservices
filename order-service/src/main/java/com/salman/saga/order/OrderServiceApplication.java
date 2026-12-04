package com.salman.saga.order;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/** Scans {@code com.salman.saga} so the shared outbox, inbox and Kafka configuration are picked up. */
@SpringBootApplication(scanBasePackages = "com.salman.saga")
@EntityScan("com.salman.saga")
@EnableJpaRepositories("com.salman.saga")
public class OrderServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(OrderServiceApplication.class, args);
    }
}

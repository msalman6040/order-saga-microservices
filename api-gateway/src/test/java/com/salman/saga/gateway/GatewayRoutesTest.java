package com.salman.saga.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayRoutesTest {

    @Autowired
    private RouteLocator routes;

    @Autowired
    private WebTestClient web;

    @Test
    void routesEveryServiceAndServesTheDemoPage() {
        List<String> ids = routes.getRoutes().map(Route::getId).collectList().block();
        assertThat(ids).containsExactlyInAnyOrder("order-service", "payment-service", "inventory-service");

        web.get().uri("/").exchange()
                .expectStatus().isOk()
                .expectHeader().exists(CorrelationIdFilter.HEADER);
    }

    @Test
    void keepsAValidClientCorrelationId() {
        web.get().uri("/actuator/health").header(CorrelationIdFilter.HEADER, "trace-12345678").exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(CorrelationIdFilter.HEADER, "trace-12345678");
    }
}

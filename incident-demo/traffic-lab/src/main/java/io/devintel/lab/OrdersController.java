package io.devintel.lab;

import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Profile("orders")
@RestController
class OrdersController {
    private final DownstreamLookup downstream;

    OrdersController(DownstreamLookup downstream) {
        this.downstream = downstream;
    }

    @GetMapping("/orders")
    ResponseEntity<Lookup> orders() {
        return downstream.call("orders", "/stock");
    }
}

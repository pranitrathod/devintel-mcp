package io.devintel.lab;

import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Profile("checkout")
@RestController
class CheckoutController {
    private final DownstreamLookup downstream;

    CheckoutController(DownstreamLookup downstream) {
        this.downstream = downstream;
    }

    @GetMapping("/checkout")
    ResponseEntity<Lookup> checkout() {
        return downstream.call("checkout", "/orders");
    }
}

package com.example.tokenvault;

import jakarta.validation.Valid;
import java.security.Principal;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@RestController
public class PaymentController {
    private final PaymentService service;

    public PaymentController(PaymentService service) { this.service = service; }

    @PostMapping("/mandates/{id}/payments")
    public String pay(Principal caller, @PathVariable UUID id,
                      @Valid @RequestBody MandateController.SignedRequest body) {
        return service.pay(caller.getName(), id, body);
    }
}
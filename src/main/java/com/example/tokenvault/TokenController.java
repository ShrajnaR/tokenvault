package com.example.tokenvault;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/tokens")
public class TokenController {
    public record CreateToken(@NotNull @Pattern(regexp = "\\d{13,19}") String pan) {
        @Override
        public String toString() { return "CreateToken[pan=hidden]"; } // keep card numbers out of logs
    }

    private final TokenService service;

    public TokenController(TokenService service) { this.service = service; }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TokenService.TokenView create(
            @RequestHeader("X-Requestor-Id") String requestorId, // temporary until step 4
            @RequestHeader("Idempotency-Key") String idemKey,
            @Valid @RequestBody CreateToken body) {
        return service.create(requestorId, idemKey, body.pan());
    }
}
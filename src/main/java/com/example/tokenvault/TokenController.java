package com.example.tokenvault;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.security.Principal;
import org.hibernate.validator.constraints.LuhnCheck;

@RestController
@RequestMapping("/tokens")
public class TokenController {
    public record CreateToken(@NotNull @Pattern(regexp = "\\d{13,19}") @LuhnCheck String pan) {
        @Override
        public String toString() { return "CreateToken[pan=hidden]"; } // keep card numbers out of logs
    }

    private final TokenService service;

    public TokenController(TokenService service) { this.service = service; }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TokenService.TokenView create(
            Principal caller,
            @RequestHeader("Idempotency-Key") @Pattern(regexp = "[A-Za-z0-9_-]{1,64}") String idemKey,
            @Valid @RequestBody CreateToken body) {
        return service.create(caller.getName(), idemKey, body.pan());
    }
}
package com.example.tokenvault;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.security.Principal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@RestController
public class MandateController {
    private static final String SAFE = "[A-Za-z0-9_-]{1,64}";

    public record NewMandate(@NotNull @Pattern(regexp = SAFE) String merchantId,
                             @Positive long totalBudget,
                             @NotNull @Future Instant expiresAt,
                             @NotBlank @Size(max = 200) String publicKey) {}

    public record SignedRequest(@NotNull @Pattern(regexp = SAFE) String merchantId,
                                @Positive long amount,
                                @NotNull @Pattern(regexp = SAFE) String requestId,
                                @NotBlank @Size(max = 200) String signature) {}

    private final MandateService service;

    public MandateController(MandateService service) { this.service = service; }

    @PostMapping("/tokens/{tokenId}/mandates")
    public UUID create(Principal caller, @PathVariable UUID tokenId,
                       @Valid @RequestBody NewMandate b) {
        return service.create(caller.getName(), tokenId, b.merchantId(),
            b.totalBudget(), b.expiresAt(), b.publicKey());
    }

    @PostMapping("/mandates/{id}/revoke")
    public void revoke(Principal caller, @PathVariable UUID id) {
        service.revoke(caller.getName(), id);
    }

    @PostMapping("/mandates/{id}/verify")
    public String verify(Principal caller, @PathVariable UUID id,
                         @Valid @RequestBody SignedRequest b) {
        return service.verify(caller.getName(), id, b.merchantId(),
            b.amount(), b.requestId(), b.signature());
    }
}
package com.example.tokenvault;

import java.util.UUID;
import org.springframework.web.bind.annotation.*;
import java.security.Principal;

@RestController
public class LifecycleController {
    private final LifecycleService service;

    public LifecycleController(LifecycleService service) { this.service = service; }

    @PutMapping("/tokens/{id}/status/{target}")
    public LifecycleService.Status change(
            Principal caller,
            @PathVariable UUID id,
            @PathVariable LifecycleService.Status target) {
        return service.change(caller.getName(), id, target);
    }
}
package com.queueforge.api.bootstrap;

import com.queueforge.api.apikey.ApiKeyResponse;
import com.queueforge.api.apikey.ApiKeyService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/bootstrap")
public class BootstrapController {
    private final ApiKeyService apiKeyService;
    private final String bootstrapToken;

    public BootstrapController(ApiKeyService apiKeyService,
                               @Value("${queueforge.bootstrap.token:}") String bootstrapToken) {
        this.apiKeyService = apiKeyService;
        this.bootstrapToken = bootstrapToken;
    }

    @PostMapping
    public ResponseEntity<BootstrapResponse> bootstrap(@RequestHeader(value = "X-Bootstrap-Token", required = false) String token,
                                                       @Valid @RequestBody BootstrapRequest request) {
        ApiKeyService.BootstrapResult result = apiKeyService.bootstrap(request.tenantName(), token, bootstrapToken);
        return ResponseEntity.status(HttpStatus.CREATED).body(new BootstrapResponse(result.tenantId(), result.tenantName(), result.apiKey()));
    }

    public record BootstrapResponse(UUID tenantId, String tenantName, ApiKeyResponse apiKey) {}
}

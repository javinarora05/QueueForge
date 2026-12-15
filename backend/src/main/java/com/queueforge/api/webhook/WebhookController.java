package com.queueforge.api.webhook;

import com.queueforge.api.security.TenantContext;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/webhooks")
public class WebhookController {
    private final WebhookService webhookService;

    public WebhookController(WebhookService webhookService) { this.webhookService = webhookService; }

    @PostMapping
    public ResponseEntity<WebhookEndpointResponse> create(@Valid @RequestBody WebhookEndpointRequest request) {
        WebhookEndpointResponse response = webhookService.create(TenantContext.requireTenantId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).location(URI.create("/api/v1/webhooks/" + response.id())).body(response);
    }

    @GetMapping
    public List<WebhookEndpointResponse> list() { return webhookService.list(TenantContext.requireTenantId()); }

    @GetMapping("/{endpointId}")
    public WebhookEndpointResponse get(@PathVariable UUID endpointId) { return webhookService.get(TenantContext.requireTenantId(), endpointId); }

    @PutMapping("/{endpointId}")
    public WebhookEndpointResponse update(@PathVariable UUID endpointId, @Valid @RequestBody WebhookEndpointUpdateRequest request) {
        return webhookService.update(TenantContext.requireTenantId(), endpointId, request);
    }

    @DeleteMapping("/{endpointId}")
    public ResponseEntity<Void> disable(@PathVariable UUID endpointId) {
        webhookService.disable(TenantContext.requireTenantId(), endpointId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{endpointId}/test")
    public ResponseEntity<WebhookDeliveryResponse> test(@PathVariable UUID endpointId) {
        return ResponseEntity.accepted().body(webhookService.test(TenantContext.requireTenantId(), endpointId));
    }

    @GetMapping("/{endpointId}/deliveries")
    public List<WebhookDeliveryResponse> deliveries(@PathVariable UUID endpointId,
                                                    @RequestParam(defaultValue = "0") int page,
                                                    @RequestParam(defaultValue = "20") int size) {
        return webhookService.deliveries(TenantContext.requireTenantId(), endpointId, page, size);
    }

    @GetMapping("/{endpointId}/deliveries/{deliveryId}/attempts")
    public List<WebhookDeliveryAttemptResponse> attempts(@PathVariable UUID endpointId, @PathVariable UUID deliveryId) {
        return webhookService.attempts(TenantContext.requireTenantId(), endpointId, deliveryId);
    }

    @PostMapping("/{endpointId}/deliveries/{deliveryId}/replay")
    public ResponseEntity<WebhookDeliveryResponse> replay(@PathVariable UUID endpointId, @PathVariable UUID deliveryId) {
        var principal = TenantContext.requirePrincipal();
        return ResponseEntity.accepted().body(webhookService.replay(principal.tenantId(), endpointId, deliveryId, principal.apiKeyId()));
    }
}

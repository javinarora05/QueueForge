package com.queueforge.api.webhook;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.Set;

public record WebhookEndpointUpdateRequest(@NotBlank @Size(max = 150) String name,
                                           @NotBlank @Size(max = 2048) String targetUrl,
                                           String secret,
                                           @NotEmpty Set<@NotBlank String> subscribedEvents,
                                           Boolean active) {}

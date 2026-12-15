package com.queueforge.api.apikey;

import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

public record ApiKeyRequest(@NotBlank(message = "name is required") String name, Instant expiresAt) {
}

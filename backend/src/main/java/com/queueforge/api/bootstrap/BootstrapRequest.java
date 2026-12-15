package com.queueforge.api.bootstrap;

import jakarta.validation.constraints.NotBlank;

public record BootstrapRequest(@NotBlank String tenantName) {
}

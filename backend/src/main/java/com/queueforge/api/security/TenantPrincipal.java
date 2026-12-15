package com.queueforge.api.security;

import java.util.UUID;

public record TenantPrincipal(UUID tenantId, UUID apiKeyId) {
}

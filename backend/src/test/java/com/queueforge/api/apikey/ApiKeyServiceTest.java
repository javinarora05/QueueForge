package com.queueforge.api.apikey;

import com.queueforge.api.tenant.Tenant;
import com.queueforge.api.tenant.TenantRepository;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ApiKeyServiceTest {
    @Test
    void generatedKeyIsReturnedOnceButOnlyHashIsPersisted() {
        ApiKeyRepository keys = mock(ApiKeyRepository.class);
        TenantRepository tenants = mock(TenantRepository.class);
        UUID tenantId = UUID.randomUUID();
        when(tenants.existsById(tenantId)).thenReturn(true);
        when(keys.save(any(ApiKey.class))).thenAnswer(invocation -> invocation.getArgument(0));
        ApiKeyService service = new ApiKeyService(keys, tenants);

        ApiKeyResponse response = service.create(tenantId, new ApiKeyRequest("local", null));

        assertThat(response.rawKey()).startsWith("qf_live_");
        assertThat(response.rawKey()).isNotEqualTo(response.keyPrefix());
        verify(keys).save(argThat(key -> !key.getKeyHash().equals(response.rawKey()) && key.getKeyHash().length() == 64));
    }
}

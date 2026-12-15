package com.queueforge.api.apikey;

import com.queueforge.api.tenant.Tenant;
import com.queueforge.api.tenant.TenantRepository;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;

@Service
public class ApiKeyService {
    private static final String KEY_PREFIX = "qf_live_";
    private final SecureRandom secureRandom = new SecureRandom();
    private final ApiKeyRepository apiKeyRepository;
    private final TenantRepository tenantRepository;
    private final ReentrantLock bootstrapLock = new ReentrantLock();

    public ApiKeyService(ApiKeyRepository apiKeyRepository, TenantRepository tenantRepository) {
        this.apiKeyRepository = apiKeyRepository;
        this.tenantRepository = tenantRepository;
    }

    @Transactional
    public ApiKeyResponse create(UUID tenantId, ApiKeyRequest request) {
        ensureTenant(tenantId);
        String rawKey = generateRawKey();
        ApiKey key = new ApiKey(UUID.randomUUID(), tenantId, request.name().trim(), hash(rawKey),
                rawKey.substring(0, Math.min(rawKey.length(), 16)), request.expiresAt());
        return ApiKeyResponse.created(apiKeyRepository.save(key), rawKey);
    }

    @Transactional(readOnly = true)
    public List<ApiKeyResponse> list(UUID tenantId) {
        return apiKeyRepository.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(ApiKeyResponse::safe).toList();
    }

    @Transactional
    public boolean revoke(UUID tenantId, UUID keyId) {
        return apiKeyRepository.revoke(keyId, tenantId, Instant.now()) == 1;
    }

    @Transactional
    public TenantPrincipalData authenticate(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            throw new BadCredentialsException("Invalid API key");
        }
        ApiKey key = apiKeyRepository.findByKeyHash(hash(rawKey))
                .orElseThrow(() -> new BadCredentialsException("Invalid API key"));
        Instant now = Instant.now();
        if (key.getStatus() != ApiKey.Status.ACTIVE || (key.getExpiresAt() != null && !key.getExpiresAt().isAfter(now))) {
            throw new BadCredentialsException("API key is inactive or expired");
        }
        apiKeyRepository.touchLastUsed(key.getId(), now);
        return new TenantPrincipalData(key.getTenantId(), key.getId());
    }

    @Transactional
    public BootstrapResult bootstrap(String tenantName, String bootstrapToken, String expectedToken) {
        if (expectedToken == null || expectedToken.isBlank() || !MessageDigest.isEqual(
                expectedToken.getBytes(StandardCharsets.UTF_8), bootstrapToken == null ? new byte[0] : bootstrapToken.getBytes(StandardCharsets.UTF_8))) {
            throw new BadCredentialsException("Invalid bootstrap token");
        }
        bootstrapLock.lock();
        try {
            if (apiKeyRepository.count() > 0) {
                throw new IllegalStateException("Bootstrap is disabled after the first API key is created");
            }
            Tenant tenant = tenantRepository.save(new Tenant(UUID.randomUUID(), tenantName.trim()));
            ApiKeyResponse key = create(tenant.getId(), new ApiKeyRequest("initial", null));
            return new BootstrapResult(tenant.getId(), tenant.getName(), key);
        } finally {
            bootstrapLock.unlock();
        }
    }

    private void ensureTenant(UUID tenantId) {
        if (!tenantRepository.existsById(tenantId)) {
            throw new IllegalStateException("Tenant does not exist");
        }
    }

    private String generateRawKey() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return KEY_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String hash(String rawKey) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawKey.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(64);
            for (byte value : digest) {
                result.append(String.format("%02x", value));
            }
            return result.toString();
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    public record TenantPrincipalData(UUID tenantId, UUID apiKeyId) {}
    public record BootstrapResult(UUID tenantId, String tenantName, ApiKeyResponse apiKey) {}
}

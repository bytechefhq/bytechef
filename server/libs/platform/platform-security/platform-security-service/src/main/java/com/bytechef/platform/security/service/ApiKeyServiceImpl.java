/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.security.service;

import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.audit.ApiKeyAuditEvents;
import com.bytechef.platform.security.audit.ApiKeyAuditMapper;
import com.bytechef.platform.security.domain.ApiKey;
import com.bytechef.platform.security.repository.ApiKeyRepository;
import com.bytechef.tenant.domain.TenantKey;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.apache.commons.lang3.Validate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional
public class ApiKeyServiceImpl implements ApiKeyService {

    private static final Duration LAST_USED_DATE_UPDATE_INTERVAL = Duration.ofMinutes(1);

    private final ApiKeyRepository apiKeyRepository;

    @SuppressFBWarnings("EI")
    public ApiKeyServiceImpl(ApiKeyRepository apiKeyRepository) {
        this.apiKeyRepository = apiKeyRepository;
    }

    @Override
    @Audited(event = ApiKeyAuditEvents.API_KEY_CREATED, mapper = ApiKeyAuditMapper.class)
    public ApiKey create(ApiKey apiKey) {
        Assert.notNull(apiKey, "'apiKey' must not be null");
        Assert.isTrue(apiKey.getId() == null, "'id' must be null");
        Assert.notNull(apiKey.getName(), "'name' must not be null");
        Assert.isTrue(
            (apiKey.getType() == null) == (apiKey.getEnvironment() == null),
            "An admin API key must have no environment and a typed API key must have one");

        apiKey.setSecretKey(String.valueOf(TenantKey.of()));

        return apiKeyRepository.save(apiKey);
    }

    @Override
    @Audited(event = ApiKeyAuditEvents.API_KEY_DELETED, mapper = ApiKeyAuditMapper.class)
    public void delete(long id) {
        apiKeyRepository.deleteById(id);
    }

    @Override
    public boolean exists(String secretKey, long environmentId, PlatformType type) {
        Validate.notNull(type, "'type' must not be null");

        return apiKeyRepository.existsBySecretKeyAndEnvironmentAndType(secretKey, (int) environmentId, type.ordinal());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ApiKey> fetchApiKey(String secretKey) {
        return apiKeyRepository.findBySecretKey(secretKey);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ApiKey> fetchApiKey(String secretKey, long environmentId) {
        return apiKeyRepository.findBySecretKeyAndEnvironment(secretKey, (int) environmentId);
    }

    @Override
    @Transactional(readOnly = true)
    public ApiKey getApiKey(String secretKey) {
        return apiKeyRepository.findBySecretKey(secretKey)
            .orElseThrow(() -> new IllegalArgumentException("Api key not found."));
    }

    @Override
    @Transactional(readOnly = true)
    public ApiKey getApiKey(String secretKey, long environmentId) {
        return apiKeyRepository.findBySecretKeyAndEnvironment(secretKey, (int) environmentId)
            .orElseThrow(() -> new IllegalArgumentException("Api key not found for the specified environment."));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ApiKey> fetchApiKey(long id) {
        return apiKeyRepository.findById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public ApiKey getApiKey(long id) {
        return apiKeyRepository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("Api key not found for id: " + id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ApiKey> getAdminApiKeys() {
        return apiKeyRepository.findAllByTypeIsNull();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ApiKey> getUserApiKeys(long userId) {
        return apiKeyRepository.findAllByUserId(userId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ApiKey> getApiKeys(long environmentId, PlatformType type) {
        Assert.notNull(type, "'type' must not be null");

        return apiKeyRepository.findAllByEnvironmentAndType((int) environmentId, type.ordinal());
    }

    @Override
    @Transactional(readOnly = true)
    public List<ApiKey> getUserApiKeys(long userId) {
        return apiKeyRepository.findAllByUserId(userId);
    }

    @Override
    @Audited(event = ApiKeyAuditEvents.API_KEY_UPDATED, mapper = ApiKeyAuditMapper.class)
    public ApiKey update(ApiKey apiKey) {
        Assert.notNull(apiKey, "'apiKey' must not be null");

        ApiKey curApiKey = getApiKey(Validate.notNull(apiKey.getId(), "id"));

        curApiKey.setName(Validate.notNull(apiKey.getName(), "name"));

        return apiKeyRepository.save(curApiKey);
    }

    @Override
    public void updateLastUsedDate(long id) {
        Instant now = Instant.now();

        apiKeyRepository.updateLastUsedDate(id, now, now.minus(LAST_USED_DATE_UPDATE_INTERVAL));
    }
}

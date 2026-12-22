/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.credential.store.aws.secretsmanager;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.credential.store.CredentialPathResolver;
import com.bytechef.platform.credential.store.CredentialSecret;
import com.bytechef.platform.credential.store.CredentialStore;
import com.bytechef.platform.credential.store.CredentialStoreType;
import com.bytechef.platform.credential.store.exception.CredentialNotFoundException;
import com.bytechef.platform.credential.store.exception.CredentialStoreErrorType;
import com.bytechef.platform.credential.store.exception.ReadOnlyCredentialStoreException;
import com.bytechef.tenant.TenantContext;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerClient;
import software.amazon.awssdk.services.secretsmanager.model.CreateSecretRequest;
import software.amazon.awssdk.services.secretsmanager.model.DeleteSecretRequest;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueRequest;
import software.amazon.awssdk.services.secretsmanager.model.GetSecretValueResponse;
import software.amazon.awssdk.services.secretsmanager.model.PutSecretValueRequest;
import software.amazon.awssdk.services.secretsmanager.model.ResourceNotFoundException;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AwsSecretsManagerCredentialStore implements CredentialStore {

    private static final Logger log = LoggerFactory.getLogger(AwsSecretsManagerCredentialStore.class);

    private static final String DEFAULT_PATH_TEMPLATE = "bytechef/{tenant}/{env}/{ref}";
    private static final String GLOBAL_ENVIRONMENT = "global";

    private final @Nullable Cache<String, Map<String, Object>> cache;
    private final ObjectMapper objectMapper;
    private final String pathTemplate;
    private final boolean readOnly;
    private final SecretsManagerClient secretsManagerClient;

    @SuppressFBWarnings("EI2")
    public AwsSecretsManagerCredentialStore(
        ApplicationProperties applicationProperties, ObjectMapper objectMapper,
        SecretsManagerClient secretsManagerClient) {

        ApplicationProperties.CredentialStore credentialStore = applicationProperties.getCredentialStore();

        String configuredTemplate = credentialStore.getPathTemplate();

        this.pathTemplate = configuredTemplate != null ? configuredTemplate : DEFAULT_PATH_TEMPLATE;
        this.readOnly = credentialStore.getAwsSecretsManager()
            .isReadOnly();
        this.objectMapper = objectMapper;
        this.secretsManagerClient = secretsManagerClient;
        this.cache = readOnly ? Caffeine.newBuilder()
            .expireAfterWrite(credentialStore.getCache()
                .getTtl())
            .build() : null;
    }

    @Override
    public CredentialStoreType getType() {
        return CredentialStoreType.AWS_SECRETS_MANAGER;
    }

    @Override
    public boolean isReadOnly() {
        return readOnly;
    }

    @Override
    public Map<String, ?> getSecret(CredentialSecret secret) {
        String ref = secret.getCredentialRef();

        if (ref == null) {
            return Map.of();
        }

        Map<String, Object> payload = lookupSecret(resolvePath(secret, ref));

        if (payload == null) {
            throw new CredentialNotFoundException(getType(), ref);
        }

        return payload;
    }

    @Override
    public boolean hasSecret(CredentialSecret secret) {
        String ref = secret.getCredentialRef();

        if (ref == null) {
            return false;
        }

        return lookupSecret(resolvePath(secret, ref)) != null;
    }

    @Override
    public void storeSecret(CredentialSecret secret, Map<String, ?> payload) {
        if (readOnly) {
            throw new ReadOnlyCredentialStoreException(getType());
        }

        String ref = secret.getCredentialRef();
        boolean isNewSecret = ref == null;

        if (isNewSecret) {
            ref = UUID.randomUUID()
                .toString();

            secret.setCredentialRef(ref);
        }

        String secretName = resolvePath(secret, ref);
        String secretJson = serialize(payload);

        if (isNewSecret) {
            createSecret(secretName, secretJson);
        } else {
            try {
                secretsManagerClient.putSecretValue(
                    PutSecretValueRequest.builder()
                        .secretId(secretName)
                        .secretString(secretJson)
                        .build());
            } catch (ResourceNotFoundException resourceNotFoundException) {
                log.warn("Secret missing from AWS Secrets Manager, creating it again: {}", secretName);

                createSecret(secretName, secretJson);
            }
        }

        secret.setPayload(Map.of());
    }

    private void createSecret(String secretName, String secretJson) {
        secretsManagerClient.createSecret(
            CreateSecretRequest.builder()
                .name(secretName)
                .secretString(secretJson)
                .build());
    }

    @Override
    public void deleteSecret(CredentialSecret secret) {
        if (readOnly) {
            throw new ReadOnlyCredentialStoreException(getType());
        }

        String ref = secret.getCredentialRef();

        if (ref == null) {
            return;
        }

        String secretName = resolvePath(secret, ref);

        try {
            secretsManagerClient.deleteSecret(
                DeleteSecretRequest.builder()
                    .secretId(secretName)
                    .forceDeleteWithoutRecovery(true)
                    .build());
        } catch (ResourceNotFoundException resourceNotFoundException) {
            log.debug("Secret already deleted from AWS Secrets Manager: {}", secretName);
        }
    }

    @Override
    public void evictSecret(CredentialSecret secret) {
        String ref = secret.getCredentialRef();

        if (cache != null && ref != null) {
            cache.invalidate(resolvePath(secret, ref));
        }
    }

    private @Nullable Map<String, Object> lookupSecret(String secretName) {
        if (cache == null) {
            return fetchSecret(secretName);
        }

        return cache.get(secretName, this::fetchSecret);
    }

    private @Nullable Map<String, Object> fetchSecret(String secretName) {
        GetSecretValueResponse response;

        try {
            response = secretsManagerClient.getSecretValue(
                GetSecretValueRequest.builder()
                    .secretId(secretName)
                    .build());
        } catch (ResourceNotFoundException resourceNotFoundException) {
            log.warn("Secret not found in AWS Secrets Manager: {}", secretName);

            return null;
        } catch (Exception e) {
            throw new IllegalStateException(
                "Failed to fetch secret from AWS Secrets Manager: " + secretName, e);
        }

        return deserialize(secretName, response.secretString());
    }

    private Map<String, Object> deserialize(String secretName, @Nullable String secretString) {
        Map<String, Object> payload = null;

        if (secretString != null) {
            try {
                payload = objectMapper.readValue(secretString, new TypeReference<>() {});
            } catch (JacksonException jacksonException) {
                log.warn(
                    "Secret {} could not be parsed: {}", secretName, jacksonException.getClass()
                        .getSimpleName());
            }
        }

        if (payload == null) {
            throw new ConfigurationException(
                "Secret %s in AWS Secrets Manager is not a JSON object".formatted(secretName),
                CredentialStoreErrorType.INVALID_CREDENTIAL);
        }

        return payload;
    }

    private String serialize(Map<String, ?> parameters) {
        try {
            return objectMapper.writeValueAsString(parameters);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize parameters to JSON", e);
        }
    }

    private String resolvePath(CredentialSecret secret, String ref) {
        return CredentialPathResolver.resolve(
            pathTemplate, TenantContext.getCurrentTenantId(), getEnvironmentName(secret), ref);
    }

    private static String getEnvironmentName(CredentialSecret secret) {
        Integer environmentId = secret.getSecretEnvironmentId();

        if (environmentId == null) {
            return GLOBAL_ENVIRONMENT;
        }

        Environment environment = Environment.values()[environmentId];

        return StringUtils.lowerCase(environment.name(), Locale.ROOT);
    }
}

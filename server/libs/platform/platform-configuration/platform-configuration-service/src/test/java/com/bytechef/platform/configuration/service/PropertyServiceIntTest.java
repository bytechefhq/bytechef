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

package com.bytechef.platform.configuration.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

import com.bytechef.encryption.EncryptionKey;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.configuration.config.PlatformConfigurationIntTestConfiguration.PlatformConfigurationIntTestJdbcConfiguration;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.domain.Property.Scope;
import com.bytechef.platform.configuration.repository.PropertyRepository;
import com.bytechef.platform.credential.store.CredentialSecret;
import com.bytechef.platform.credential.store.CredentialStore;
import com.bytechef.platform.credential.store.CredentialStoreType;
import com.bytechef.platform.credential.store.service.DatabaseCredentialStore;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = PropertyServiceIntTest.PropertyServiceIntTestConfiguration.class)
class PropertyServiceIntTest {

    private static final long ENVIRONMENT = 0;
    private static final String KEY = "ai.provider.ollama";
    private static final String SECRET_KEY = "mcp.server";
    private static final int THREAD_COUNT = 8;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    @Autowired
    private PropertyRepository propertyRepository;

    @Autowired
    private PropertyService propertyService;

    @AfterEach
    void afterEach() {
        propertyRepository.deleteAll();
    }

    @Test
    void testSaveEmptyValueCreatesEnabledProperty() {
        propertyService.save(KEY, Map.of(), Scope.PLATFORM, null, ENVIRONMENT);

        Optional<Property> property = propertyService.fetchProperty(KEY, Scope.PLATFORM, null, ENVIRONMENT);

        assertThat(property).hasValueSatisfying(curProperty -> {
            assertThat(curProperty.isEnabled()).isTrue();
            assertThat(curProperty.getValue()).isEmpty();
        });
    }

    @Test
    void testUpdateEnabledOnPropertyCreatedWithEmptyValue() {
        propertyService.save(KEY, Map.of(), Scope.PLATFORM, null, ENVIRONMENT);

        propertyService.update(KEY, false, Scope.PLATFORM, null, ENVIRONMENT);

        Optional<Property> property = propertyService.fetchProperty(KEY, Scope.PLATFORM, null, ENVIRONMENT);

        assertThat(property).hasValueSatisfying(curProperty -> assertThat(curProperty.isEnabled()).isFalse());
    }

    @Test
    void testUpdateEnabledCreatesMissingProperty() {
        propertyService.update(KEY, true, Scope.PLATFORM, null, ENVIRONMENT);

        Optional<Property> property = propertyService.fetchProperty(KEY, Scope.PLATFORM, null, ENVIRONMENT);

        assertThat(property).hasValueSatisfying(curProperty -> {
            assertThat(curProperty.isEnabled()).isTrue();
            assertThat(curProperty.getValue()).isEmpty();
        });
    }

    @Test
    void testSaveEmptyValueKeepsExistingValues() {
        propertyService.save(KEY, Map.of("url", "http://ollama:11434"), Scope.PLATFORM, null, ENVIRONMENT);

        propertyService.save(KEY, Map.of(), Scope.PLATFORM, null, ENVIRONMENT);

        Optional<Property> property = propertyService.fetchProperty(KEY, Scope.PLATFORM, null, ENVIRONMENT);

        assertThat(property).hasValueSatisfying(
            curProperty -> assertThat(curProperty.get("url")).isEqualTo("http://ollama:11434"));
    }

    @Test
    void testConcurrentFirstCallsShareOneProperty() throws Exception {
        CyclicBarrier cyclicBarrier = new CyclicBarrier(THREAD_COUNT);
        List<Future<Object>> futures = new ArrayList<>();

        try (ExecutorService executorService = Executors.newFixedThreadPool(THREAD_COUNT)) {
            for (int i = 0; i < THREAD_COUNT; i++) {
                String secretKey = "secret" + i;

                futures.add(executorService.submit(() -> {
                    cyclicBarrier.await(10, TimeUnit.SECONDS);

                    Property property = propertyService.createPropertyIfAbsent(
                        SECRET_KEY, Map.of("secretKey", secretKey), Scope.PLATFORM, null);

                    return property.get("secretKey");
                }));
            }
        }

        Property storedProperty = propertyService.getProperty(SECRET_KEY, Scope.PLATFORM, null);

        assertThat(propertyRepository.count()).isEqualTo(1);

        for (Future<Object> future : futures) {
            assertThat(future.get()).isEqualTo(storedProperty.get("secretKey"));
        }
    }

    @Test
    void testCreatePropertyIfAbsentKeepsTheStoredValue() {
        propertyService.save(SECRET_KEY, Map.of("secretKey", "stored"), Scope.PLATFORM, null);

        Property property = propertyService.createPropertyIfAbsent(
            SECRET_KEY, Map.of("secretKey", "new"), Scope.PLATFORM, null);

        assertThat(property.get("secretKey")).isEqualTo("stored");
        assertThat(propertyRepository.count()).isEqualTo(1);
    }

    @Test
    void testALostCreateRaceKeepsTheSurroundingTransactionUsable() {
        propertyService.save(SECRET_KEY, Map.of("secretKey", "stored"), Scope.PLATFORM, null);

        PropertyService racingPropertyService = createPropertyServiceThatMissesTheStoredPropertyOnce();

        new TransactionTemplate(platformTransactionManager).executeWithoutResult(status -> {
            Property property = racingPropertyService.createPropertyIfAbsent(
                SECRET_KEY, Map.of("secretKey", "new"), Scope.PLATFORM, null);

            assertThat(property.get("secretKey")).isEqualTo("stored");

            propertyService.save(KEY, Map.of(), Scope.PLATFORM, null, ENVIRONMENT);
        });

        assertThat(propertyService.fetchProperty(KEY, Scope.PLATFORM, null, ENVIRONMENT)).isPresent();
    }

    @Test
    void testALostSaveRaceUpdatesTheStoredProperty() {
        propertyService.save(SECRET_KEY, Map.of("secretKey", "stored"), Scope.PLATFORM, null);

        PropertyService racingPropertyService = createPropertyServiceThatMissesTheStoredPropertyOnce();

        racingPropertyService.save(SECRET_KEY, Map.of("secretKey", "new"), Scope.PLATFORM, null);

        Property property = propertyService.getProperty(SECRET_KEY, Scope.PLATFORM, null);

        assertThat(property.get("secretKey")).isEqualTo("new");
        assertThat(propertyRepository.count()).isEqualTo(1);
    }

    @Test
    void testConcurrentValueUpdatesKeepEveryChange() throws Exception {
        assertConcurrentValueUpdatesKeepEveryChange(propertyService);
    }

    @Test
    void testConcurrentValueUpdatesKeepEveryChangeInAnExternalStore() throws Exception {
        TestExternalCredentialStore externalCredentialStore = new TestExternalCredentialStore();

        assertConcurrentValueUpdatesKeepEveryChange(
            new PropertyServiceImpl(
                List.of(new DatabaseCredentialStore(), externalCredentialStore), platformTransactionManager,
                propertyRepository));

        assertThat(externalCredentialStore.secrets).hasSize(1);
    }

    private static void assertConcurrentValueUpdatesKeepEveryChange(PropertyService propertyService)
        throws Exception {

        CyclicBarrier cyclicBarrier = new CyclicBarrier(THREAD_COUNT);
        List<Future<?>> futures = new ArrayList<>();
        List<String> names = new ArrayList<>();

        try (ExecutorService executorService = Executors.newFixedThreadPool(THREAD_COUNT)) {
            for (int i = 0; i < THREAD_COUNT; i++) {
                String name = "name" + i;

                names.add(name);

                futures.add(executorService.submit(() -> {
                    cyclicBarrier.await(10, TimeUnit.SECONDS);

                    propertyService.updateValue(KEY, value -> addName(value, name), Scope.PLATFORM, null);

                    return null;
                }));
            }
        }

        for (Future<?> future : futures) {
            future.get();
        }

        Property property = propertyService.getProperty(KEY, Scope.PLATFORM, null);

        assertThat(property.get("names")).asInstanceOf(InstanceOfAssertFactories.LIST)
            .containsExactlyInAnyOrderElementsOf(names);
    }

    private static Map<String, ?> addName(Map<String, ?> value, String name) {
        List<Object> names = new ArrayList<>();

        if (value.get("names") instanceof List<?> storedNames) {
            names.addAll(storedNames);
        }

        names.add(name);

        return Map.of("names", names);
    }

    private PropertyService createPropertyServiceThatMissesTheStoredPropertyOnce() {
        PropertyRepository racingPropertyRepository = mock(
            PropertyRepository.class, delegatesTo(propertyRepository));

        doReturn(Optional.empty())
            .doAnswer(invocation -> propertyRepository.findByKeyAndScope(
                invocation.getArgument(0), invocation.getArgument(1)))
            .when(racingPropertyRepository)
            .findByKeyAndScope(anyString(), anyInt());

        return new PropertyServiceImpl(
            List.of(new DatabaseCredentialStore()), platformTransactionManager, racingPropertyRepository);
    }

    @ComponentScan(basePackages = "com.bytechef.encryption")
    @Configuration
    @EnableAutoConfiguration
    @Import({
        DatabaseCredentialStore.class, JacksonConfiguration.class, LiquibaseConfiguration.class,
        PlatformConfigurationIntTestJdbcConfiguration.class, PostgreSQLContainerConfiguration.class,
        PropertyServiceImpl.class
    })
    static class PropertyServiceIntTestConfiguration {

        @Bean
        EncryptionKey encryptionKey() {
            return () -> "tTB1/UBIbYLuCXVi4PPfzA==";
        }
    }

    private static class TestExternalCredentialStore implements CredentialStore {

        private final Map<String, Map<String, ?>> secrets = new ConcurrentHashMap<>();

        @Override
        public void deleteSecret(CredentialSecret secret) {
            secrets.remove(getRequiredCredentialRef(secret));
        }

        @Override
        public Map<String, ?> getSecret(CredentialSecret secret) {
            return secrets.getOrDefault(getRequiredCredentialRef(secret), Map.of());
        }

        @Override
        public CredentialStoreType getType() {
            return CredentialStoreType.HASHICORP_VAULT;
        }

        @Override
        public boolean isReadOnly() {
            return false;
        }

        @Override
        public void storeSecret(CredentialSecret secret, Map<String, ?> payload) {
            if (secret.getCredentialRef() == null) {
                secret.setCredentialRef(String.valueOf(UUID.randomUUID()));
            }

            secrets.put(getRequiredCredentialRef(secret), payload);

            secret.setPayload(Map.of());
        }

        private static String getRequiredCredentialRef(CredentialSecret secret) {
            return Objects.requireNonNull(secret.getCredentialRef(), "credentialRef");
        }
    }
}

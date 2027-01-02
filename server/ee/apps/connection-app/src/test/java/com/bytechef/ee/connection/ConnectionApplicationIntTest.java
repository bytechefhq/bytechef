/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.connection;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.credential.store.CredentialStore;
import com.bytechef.platform.credential.store.CredentialStoreType;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.config.testcontainers.RedisContainerConfiguration;
import io.grpc.BindableService;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.test.context.TestPropertySource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest
@Import({
    PostgreSQLContainerConfiguration.class, RedisContainerConfiguration.class
})
public class ConnectionApplicationIntTest {

    @Autowired
    private List<CredentialStore> credentialStores;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private Environment environment;

    @Test
    void testContextLoads() {
        assertThat(credentialStores).extracting(CredentialStore::getType)
            .containsExactly(CredentialStoreType.DATABASE);
    }

    @Nested
    @TestPropertySource(
        properties = {
            "bytechef.credential-store.cache.ttl=5m",
            "bytechef.credential-store.external.provider=aws-secrets-manager",
            "spring.cloud.aws.region.static=us-east-1"
        })
    class AwsSecretsManager {

        @Autowired
        private List<CredentialStore> awsSecretsManagerCredentialStores;

        @Test
        void testStoreIsRegistered() {
            assertThat(awsSecretsManagerCredentialStores).extracting(CredentialStore::getType)
                .containsExactlyInAnyOrder(CredentialStoreType.AWS_SECRETS_MANAGER, CredentialStoreType.DATABASE);
        }
    }

    @Nested
    @TestPropertySource(
        properties = {
            "bytechef.credential-store.cache.ttl=5m",
            "bytechef.credential-store.external.provider=hashicorp-vault",
            "bytechef.credential-store.hashicorp-vault.token=test-token",
            "bytechef.credential-store.hashicorp-vault.uri=http://localhost:8200"
        })
    class HashiCorpVault {

        @Autowired
        private List<CredentialStore> hashiCorpVaultCredentialStores;

        @Test
        void testStoreIsRegistered() {
            assertThat(hashiCorpVaultCredentialStores).extracting(CredentialStore::getType)
                .containsExactlyInAnyOrder(CredentialStoreType.DATABASE, CredentialStoreType.HASHICORP_VAULT);
        }
    }

    @Test
    void testSharedAndAppConfigurationLoad() {
        assertThat(environment.getProperty("spring.task.execution.thread-name-prefix"))
            .isEqualTo("connection-app-task-");
        assertThat(environment.getProperty("docs.documentation-url")).isEqualTo("https://docs.bytechef.io");
    }

    @Test
    void testConnectionGrpcServicesAreServed() {
        List<String> serviceNames = applicationContext.getBeansOfType(BindableService.class)
            .values()
            .stream()
            .map(bindableService -> bindableService.bindService()
                .getServiceDescriptor()
                .getName())
            .toList();

        assertThat(serviceNames).contains(
            "bytechef.platform.connection.remote.v1.ConnectionRemoteService",
            "bytechef.platform.connection.remote.v1.ConnectionFacadeRemoteService");
        assertThat(serviceNames).doesNotContain(
            "bytechef.platform.configuration.remote.v1.WorkflowRemoteService",
            "bytechef.automation.configuration.remote.v1.ProjectRemoteService",
            "bytechef.atlas.execution.remote.v1.JobRemoteService",
            "bytechef.platform.component.remote.v1.ComponentDefinitionRemoteService",
            "bytechef.platform.scheduler.remote.v1.TriggerSchedulerRemoteService");
    }

    @Test
    void testJobPrincipalAccessorsResolveForEveryPlatformType() {
        JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry = applicationContext.getBean(
            JobPrincipalAccessorRegistry.class);

        assertThat(jobPrincipalAccessorRegistry.getJobPrincipalAccessor(PlatformType.AUTOMATION)).isNotNull();
        assertThat(jobPrincipalAccessorRegistry.getJobPrincipalAccessor(PlatformType.EMBEDDED)).isNotNull();
    }
}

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

package com.bytechef.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.config.ApplicationProperties.Ai.Memory.Redis;
import com.bytechef.config.ApplicationProperties.App;
import com.bytechef.config.ApplicationProperties.Oauth2;
import com.bytechef.config.ApplicationProperties.Oauth2.ResourceServer;
import com.bytechef.platform.ai.llm.Provider;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.boot.context.properties.bind.BindException;
import org.springframework.boot.context.properties.bind.BindHandler;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.bind.handler.NoUnboundElementsBindHandler;
import org.springframework.boot.context.properties.source.ConfigurationPropertySource;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.boot.context.properties.source.UnboundElementsSourceFilter;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.util.ReflectionUtils;

/**
 * @author Ivica Cardic
 */
class ApplicationPropertiesTest {

    @Test
    void testAutomationAndEmbeddedAreEnabledByDefault() {
        ApplicationProperties applicationProperties = bindPlatformTypes(Map.of());

        assertThat(applicationProperties.getAutomation()
            .isEnabled()).isTrue();
        assertThat(applicationProperties.getEmbedded()
            .isEnabled()).isTrue();
        assertThatCode(applicationProperties::afterPropertiesSet).doesNotThrowAnyException();
    }

    @Test
    void testAutomationCanBeDisabledInEnterpriseEdition() {
        ApplicationProperties applicationProperties = bindPlatformTypes(
            Map.of("bytechef.edition", "ee", "bytechef.automation.enabled", "false"));

        assertThat(applicationProperties.getAutomation()
            .isEnabled()).isFalse();
        assertThatCode(applicationProperties::afterPropertiesSet).doesNotThrowAnyException();
    }

    @Test
    void testAutomationCannotBeDisabledInCommunityEdition() {
        ApplicationProperties applicationProperties = bindPlatformTypes(
            Map.of("bytechef.edition", "ce", "bytechef.automation.enabled", "false"));

        assertThatThrownBy(applicationProperties::afterPropertiesSet).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void testAutomationCannotBeDisabledWithoutEdition() {
        ApplicationProperties applicationProperties = bindPlatformTypes(Map.of("bytechef.automation.enabled", "false"));

        assertThatThrownBy(applicationProperties::afterPropertiesSet).isInstanceOf(IllegalStateException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "ce", "ee"
    })
    void testEmbeddedCanBeDisabled(String edition) {
        ApplicationProperties applicationProperties = bindPlatformTypes(
            Map.of("bytechef.edition", edition, "bytechef.embedded.enabled", "false"));

        assertThat(applicationProperties.getAutomation()
            .isEnabled()).isTrue();
        assertThat(applicationProperties.getEmbedded()
            .isEnabled()).isFalse();
        assertThatCode(applicationProperties::afterPropertiesSet).doesNotThrowAnyException();
    }

    @Test
    void testAutomationAndEmbeddedCannotBothBeDisabled() {
        ApplicationProperties applicationProperties = bindPlatformTypes(
            Map.of(
                "bytechef.edition", "ee", "bytechef.automation.enabled", "false", "bytechef.embedded.enabled",
                "false"));

        assertThatThrownBy(applicationProperties::afterPropertiesSet).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void testChatReasoningEffortBinds() {
        ApplicationProperties.Ai.Provider.Chat chat = bindChat(
            Map.of(
                "bytechef.ai.provider.chat.anthropic.options.reasoning-effort", "HIGH",
                "bytechef.ai.provider.chat.vertex-gemini.options.reasoning-effort", "LOW"));

        assertThat(chat.getReasoningEffort("anthropic")).isEqualTo("HIGH");
        assertThat(chat.getReasoningEffort("vertexGemini")).isEqualTo("LOW");
        assertThat(chat.getReasoningEffort("groq")).isNull();
        assertThat(chat.getReasoningEffort("deepseek")).isNull();
    }

    @Test
    void testShippedVertexGeminiDefaultModelIsNotRetired() {
        for (String path : new String[] {
            "../../../apps/server-app/src/main/resources/config/application-bytechef.yml",
            "../../../ee/libs/config/microservice-config/src/main/resources/config/microservice.yml"
        }) {
            YamlPropertiesFactoryBean yamlPropertiesFactoryBean = new YamlPropertiesFactoryBean();

            yamlPropertiesFactoryBean.setResources(new FileSystemResource(path));

            Properties properties = yamlPropertiesFactoryBean.getObject();

            assertThat(properties).isNotNull();
            assertThat(properties.getProperty("bytechef.ai.provider.chat.vertex-gemini.options.model"))
                .as(path)
                .isEqualTo("gemini-3.8-flash");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "24", "24h"
    })
    void testAppEventIdempotencyKeyRetentionIsInHoursWithoutAUnit(String value) {
        Binder binder = new Binder(
            new MapConfigurationPropertySource(
                Map.of("bytechef.embedded.app-event.idempotency-key-retention", value)));

        ApplicationProperties applicationProperties = binder.bind("bytechef", ApplicationProperties.class)
            .get();

        ApplicationProperties.Embedded embedded = applicationProperties.getEmbedded();

        assertThat(embedded.getAppEvent()
            .getIdempotencyKeyRetention()).isEqualTo(Duration.ofHours(24));
    }

    @Test
    void testOpenAiReasoningEffectStillBinds() {
        ApplicationProperties.Ai.Provider.Chat chat = bindChat(
            Map.of("bytechef.ai.provider.chat.openai.options.reasoning-effect", "LOW"));

        assertThat(chat.getReasoningEffort("openAi")).isEqualTo("LOW");
    }

    @Test
    void testOpenAiReasoningEffectNoneMeansOff() {
        ApplicationProperties.Ai.Provider.Chat chat = bindChat(
            Map.of("bytechef.ai.provider.chat.openai.options.reasoning-effect", "NONE"));

        assertThat(chat.getReasoningEffort("openAi")).isEqualTo("OFF");
    }

    @Test
    void testOpenAiReasoningEffortWinsOverReasoningEffect() {
        ApplicationProperties.Ai.Provider.Chat chat = bindChat(
            Map.of(
                "bytechef.ai.provider.chat.openai.options.reasoning-effect", "LOW",
                "bytechef.ai.provider.chat.openai.options.reasoning-effort", "EXTRA"));

        assertThat(chat.getReasoningEffort("openAi")).isEqualTo("EXTRA");
    }

    @Test
    void testOpenAiEnvironmentVariablesBind() {
        SystemEnvironmentPropertySource systemEnvironmentPropertySource = new SystemEnvironmentPropertySource(
            StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, Map.of(
                "BYTECHEF_AI_PROVIDER_CHAT_OPEN_AI_OPTIONS_MODEL", "gpt-5.6-sol",
                "BYTECHEF_AI_PROVIDER_CHAT_OPEN_AI_OPTIONS_REASONING_EFFORT", "EXTRA"));

        Binder binder = new Binder(ConfigurationPropertySources.from(systemEnvironmentPropertySource));

        ApplicationProperties applicationProperties = binder.bind("bytechef", Bindable.of(ApplicationProperties.class))
            .get();

        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ApplicationProperties.Ai.Provider provider = ai.getProvider();

        ApplicationProperties.Ai.Provider.Chat chat = provider.getChat();

        assertThat(chat.getModel("openAi")).isEqualTo("gpt-5.6-sol");
        assertThat(chat.getReasoningEffort("openAi")).isEqualTo("EXTRA");
    }

    @Test
    void testChatTemperatureByProviderName() {
        ApplicationProperties.Ai.Provider.Chat chat = bindChat(
            Map.of("bytechef.ai.provider.chat.anthropic.options.temperature", "0.5"));

        assertThat(chat.getTemperature("anthropic")).isEqualTo(0.5);
        assertThat(chat.getTemperature("openAi")).isNull();
        assertThat(chat.getTemperature("groq")).isNull();
    }

    @Test
    void testBindsTheAiProviderGrokSettingsAndResolvesThemByProviderName() {
        MapConfigurationPropertySource mapConfigurationPropertySource = new MapConfigurationPropertySource(
            Map.of(
                "bytechef.ai.provider.grok.api-key", "grok-api-key",
                "bytechef.ai.provider.chat.grok.options.model", "grok-4.7"));

        Binder binder = new Binder(mapConfigurationPropertySource);

        ApplicationProperties applicationProperties = binder.bind(
            "bytechef", Bindable.of(ApplicationProperties.class), new NoUnboundElementsBindHandler(BindHandler.DEFAULT))
            .get();

        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ApplicationProperties.Ai.Provider provider = ai.getProvider();

        ApplicationProperties.Ai.Provider.Chat chat = provider.getChat();

        assertThat(provider.getApiKey(Provider.GROK.getName())).isEqualTo("grok-api-key");
        assertThat(chat.getModel("grok")).isEqualTo("grok-4.7");
    }

    @Test
    void testResolvesTheAzureOpenAiAndStabilityApiKeysByProviderName() {
        ApplicationProperties.Ai.Provider provider = new ApplicationProperties.Ai.Provider();

        ApplicationProperties.Ai.Provider.AzureOpenAi azureOpenAi = provider.getAzureOpenAi();

        azureOpenAi.setApiKey("azure-open-ai-api-key");

        ApplicationProperties.Ai.Provider.Stability stability = provider.getStability();

        stability.setApiKey("stability-api-key");

        assertThat(provider.getApiKey(Provider.AZURE_OPEN_AI.getName())).isEqualTo("azure-open-ai-api-key");
        assertThat(provider.getApiKey(Provider.STABILITY.getName())).isEqualTo("stability-api-key");
    }

    @Test
    void testResolvesABlankOrUnknownApiKeyAsNull() {
        ApplicationProperties.Ai.Provider provider = new ApplicationProperties.Ai.Provider();

        ApplicationProperties.Ai.Provider.OpenAi openAi = provider.getOpenAi();

        openAi.setApiKey("  ");

        assertThat(provider.getApiKey(Provider.OPEN_AI.getName())).isNull();
        assertThat(provider.getApiKey("unknown")).isNull();
    }

    @Test
    void testBindsTheAiMemoryRedisSettingsWithoutUnknownProperties() {
        MapConfigurationPropertySource mapConfigurationPropertySource = new MapConfigurationPropertySource(
            Map.of(
                "bytechef.ai.memory.provider", "redis",
                "bytechef.ai.memory.redis.host", "redis.internal",
                "bytechef.ai.memory.redis.port", "6380",
                "bytechef.ai.memory.redis.username", "bytechef",
                "bytechef.ai.memory.redis.password", "secret",
                "bytechef.ai.memory.redis.session-key-prefix", "session:",
                "bytechef.ai.memory.session-max-archived-events", "250"));

        Binder binder = new Binder(mapConfigurationPropertySource);

        ApplicationProperties applicationProperties = binder.bind(
            "bytechef", Bindable.of(ApplicationProperties.class), new NoUnboundElementsBindHandler(BindHandler.DEFAULT))
            .get();

        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ApplicationProperties.Ai.Memory memory = ai.getMemory();

        Redis redis = memory.getRedis();

        assertThat(memory.getProvider()).isEqualTo(ApplicationProperties.Ai.Memory.Provider.REDIS);
        assertThat(redis.getHost()).isEqualTo("redis.internal");
        assertThat(redis.getPort()).isEqualTo(6380);
        assertThat(redis.getUsername()).isEqualTo("bytechef");
        assertThat(redis.getPassword()).isEqualTo("secret");
        assertThat(redis.getSessionKeyPrefix()).isEqualTo("session:");
        assertThat(memory.getSessionMaxArchivedEvents()).isEqualTo(250);
    }

    @Test
    void testBindsTheCliMinimumVersionWithoutUnknownProperties() {
        Binder binder = new Binder(
            new MapConfigurationPropertySource(Map.of("bytechef.cli.minimum-version", "1.2.0")));

        ApplicationProperties applicationProperties = binder.bind(
            "bytechef", Bindable.of(ApplicationProperties.class), new NoUnboundElementsBindHandler(BindHandler.DEFAULT))
            .get();

        ApplicationProperties.Cli cli = applicationProperties.getCli();

        assertThat(cli.getMinimumVersion()).isEqualTo("1.2.0");
    }

    @Test
    void testBindsTheAssetFileSettingsWithoutUnknownProperties() {
        Map<String, String> properties = new HashMap<>();

        properties.put("bytechef.asset-file.enabled", "false");
        properties.put("bytechef.asset-file.max-file-size-bytes", "26214400");
        properties.put("bytechef.asset-file.max-text-edit-bytes", "1048576");
        properties.put("bytechef.asset-file.max-versions-per-file", "-1");
        properties.put("bytechef.asset-file.per-workspace-total-bytes", "1073741824");
        properties.put("bytechef.asset-file.sharing.public-link-enabled", "true");

        Binder binder = new Binder(new MapConfigurationPropertySource(properties));

        ApplicationProperties applicationProperties = binder.bind(
            "bytechef", Bindable.of(ApplicationProperties.class), new NoUnboundElementsBindHandler(BindHandler.DEFAULT))
            .get();

        ApplicationProperties.AssetFile assetFile = applicationProperties.getAssetFile();

        assertThat(assetFile.isEnabled()).isFalse();
        assertThat(assetFile.getMaxFileSizeBytes()).isEqualTo(26_214_400L);
        assertThat(assetFile.getMaxTextEditBytes()).isEqualTo(1_048_576L);
        assertThat(assetFile.getMaxVersionsPerFile()).isEqualTo(-1);
        assertThat(assetFile.getPerWorkspaceTotalBytes()).isEqualTo(1_073_741_824L);

        ApplicationProperties.AssetFile.Sharing sharing = assetFile.getSharing();

        assertThat(sharing.isPublicLinkEnabled()).isTrue();
    }

    @Test
    void testBindsTheApprovalAndExecutionMonitorSettingsWithoutUnknownProperties() {
        Map<String, String> properties = new HashMap<>();

        properties.put("bytechef.approval.signed-token.secret", "active-secret");
        properties.put("bytechef.approval.signed-token.required", "true");
        properties.put("bytechef.approval.signed-token.default-ttl", "P7D");
        properties.put("bytechef.approval.signed-token.clock-skew", "PT30S");
        properties.put("bytechef.approval.signed-token.previous-secrets[0]", "previous-secret-1");
        properties.put("bytechef.approval.signed-token.previous-secrets[1]", "previous-secret-2");
        properties.put("bytechef.automation.approval-task.reconciliation.enabled", "false");
        properties.put("bytechef.webhook.discord.public-key", "discord-public-key");
        properties.put("bytechef.webhook.whatsapp.verify-token", "whatsapp-verify-token");
        properties.put("bytechef.workflow.execution.approval-expiry.enabled", "false");

        Binder binder = new Binder(new MapConfigurationPropertySource(properties));

        ApplicationProperties applicationProperties = binder.bind(
            "bytechef", Bindable.of(ApplicationProperties.class), new NoUnboundElementsBindHandler(BindHandler.DEFAULT))
            .get();

        ApplicationProperties.Approval approval = applicationProperties.getApproval();

        ApplicationProperties.Approval.SignedToken signedToken = approval.getSignedToken();

        assertThat(signedToken.getSecret()).isEqualTo("active-secret");
        assertThat(signedToken.isRequired()).isTrue();
        assertThat(signedToken.getDefaultTtl()).isEqualTo(Duration.ofDays(7));
        assertThat(signedToken.getClockSkew()).isEqualTo(Duration.ofSeconds(30));
        assertThat(signedToken.getPreviousSecrets()).containsExactly("previous-secret-1", "previous-secret-2");

        ApplicationProperties.Automation automation = applicationProperties.getAutomation();

        ApplicationProperties.Automation.ApprovalTask approvalTask = automation.getApprovalTask();

        assertThat(approvalTask.getReconciliation()
            .isEnabled()).isFalse();

        ApplicationProperties.Webhook webhook = applicationProperties.getWebhook();

        assertThat(webhook.getDiscord()
            .getPublicKey()).isEqualTo("discord-public-key");
        assertThat(webhook.getWhatsapp()
            .getVerifyToken()).isEqualTo("whatsapp-verify-token");

        ApplicationProperties.Workflow workflow = applicationProperties.getWorkflow();

        ApplicationProperties.Workflow.Execution execution = workflow.getExecution();

        assertThat(execution.getApprovalExpiry()
            .isEnabled()).isFalse();
    }

    @Test
    void testLeavesTheOptionalApprovalAndExecutionMonitorSettingsNullUntilBound() {
        ApplicationProperties applicationProperties = bind(
            new MapPropertySource("test", Map.of("bytechef.workflow.execution.approval-expiry.enabled", "true")));

        ApplicationProperties.Workflow workflow = applicationProperties.getWorkflow();

        ApplicationProperties.Workflow.Execution execution = workflow.getExecution();

        assertThat(execution.getApprovalExpiry()
            .isEnabled()).isTrue();

        ApplicationProperties.Approval approval = applicationProperties.getApproval();

        assertThat(approval.getSignedToken()
            .getPreviousSecrets()).isEmpty();
    }

    @Test
    void testLeavesTheAiMemoryRedisPortNullUntilBound() {
        MapConfigurationPropertySource mapConfigurationPropertySource = new MapConfigurationPropertySource(
            Map.of("bytechef.ai.memory.provider", "redis"));

        Binder binder = new Binder(mapConfigurationPropertySource);

        ApplicationProperties applicationProperties = binder.bind(
            "bytechef", Bindable.of(ApplicationProperties.class))
            .get();

        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ApplicationProperties.Ai.Memory memory = ai.getMemory();

        Redis redis = memory.getRedis();

        assertThat(redis.getPort()).isNull();
    }

    @Test
    void testAuthorizationServerDisabledByDefault() {
        Oauth2 oauth2 = new Oauth2();

        assertThat(oauth2.getAuthorizationServer()
            .isEnabled()).isFalse();
    }

    @Test
    void testAuthorizationServerEnabledBinds() {
        MapConfigurationPropertySource source = new MapConfigurationPropertySource(
            Map.of("bytechef.oauth2.authorization-server.enabled", "true"));

        Oauth2 oauth2 = new Binder(source)
            .bind("bytechef.oauth2", Oauth2.class)
            .get();

        assertThat(oauth2.getAuthorizationServer()
            .isEnabled()).isTrue();
    }

    @Test
    void testResourceServerEmptyByDefault() {
        Oauth2 oauth2 = new Oauth2();

        assertThat(oauth2.getResourceServer()
            .getIssuers()).isEmpty();
    }

    @Test
    void testResourceServerIssuerBinds() {
        MapConfigurationPropertySource source = new MapConfigurationPropertySource(
            Map.of(
                "bytechef.oauth2.resource-server.issuers[0].uri", "https://as.example.com",
                "bytechef.oauth2.resource-server.issuers[0].tenant-claim", "tenant_id",
                "bytechef.oauth2.resource-server.issuers[1].uri", "https://idp.customer.com",
                "bytechef.oauth2.resource-server.issuers[1].tenant-claim", "org",
                "bytechef.oauth2.resource-server.issuers[1].authorities-claim", "groups",
                "bytechef.oauth2.resource-server.issuers[1].authorities[0]", "ROLE_USER"));

        Oauth2 oauth2 = new Binder(source)
            .bind("bytechef.oauth2", Oauth2.class)
            .get();

        ResourceServer resourceServer = oauth2.getResourceServer();

        assertThat(resourceServer.getIssuers()).hasSize(2);

        ResourceServer.Issuer embeddedIssuer = resourceServer.getIssuers()
            .get(0);

        assertThat(embeddedIssuer.getUri()).isEqualTo("https://as.example.com");
        assertThat(embeddedIssuer.getTenantClaim()).isEqualTo("tenant_id");
        assertThat(embeddedIssuer.getAuthoritiesClaim()).isNull();
        assertThat(embeddedIssuer.getAuthorities()).isEmpty();

        ResourceServer.Issuer externalIssuer = resourceServer.getIssuers()
            .get(1);

        assertThat(externalIssuer.getUri()).isEqualTo("https://idp.customer.com");
        assertThat(externalIssuer.getTenantClaim()).isEqualTo("org");
        assertThat(externalIssuer.getAuthoritiesClaim()).isEqualTo("groups");
        assertThat(externalIssuer.getAuthorities()).isEqualTo(List.of("ROLE_USER"));
    }

    @Test
    void testAllowedParentOriginsDefaultsToEmpty() {
        ApplicationProperties applicationProperties = bind(new MapPropertySource("test", Map.of()));

        ApplicationProperties.Embedded embedded = applicationProperties.getEmbedded();

        assertThat(embedded.getAllowedParentOrigins()).isEmpty();
    }

    @Test
    void testAllowedParentOriginsBindsFromProperty() {
        ApplicationProperties applicationProperties = bind(
            new MapPropertySource(
                "test",
                Map.of("bytechef.embedded.allowed-parent-origins", "https://a.example,https://b.example")));

        ApplicationProperties.Embedded embedded = applicationProperties.getEmbedded();

        assertThat(embedded.getAllowedParentOrigins()).containsExactly("https://a.example", "https://b.example");
    }

    @Test
    void testAllowedParentOriginsBindsFromEnvironmentVariable() {
        ApplicationProperties applicationProperties = bind(
            new SystemEnvironmentPropertySource(
                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                Map.of("BYTECHEF_EMBEDDED_ALLOWED_PARENT_ORIGINS", "https://a.example,https://b.example")));

        ApplicationProperties.Embedded embedded = applicationProperties.getEmbedded();

        assertThat(embedded.getAllowedParentOrigins()).containsExactly("https://a.example", "https://b.example");
    }

    @Test
    void testBindsWebhookEnabled() {
        MapConfigurationPropertySource mapConfigurationPropertySource = new MapConfigurationPropertySource(
            Map.of("bytechef.webhook.enabled", "false"));

        Binder binder = new Binder(mapConfigurationPropertySource);

        ApplicationProperties applicationProperties = binder.bind(
            "bytechef", Bindable.of(ApplicationProperties.class), new NoUnboundElementsBindHandler(BindHandler.DEFAULT))
            .get();

        assertThat(applicationProperties.getWebhook()
            .isEnabled()).isFalse();
    }

    @Test
    void testBindsSchedulerQuartzClustering() {
        MapConfigurationPropertySource mapConfigurationPropertySource = new MapConfigurationPropertySource(
            Map.of(
                "bytechef.scheduler.quartz.clustered", "true",
                "bytechef.scheduler.quartz.cluster-checkin-interval", "20000"));

        Binder binder = new Binder(mapConfigurationPropertySource);

        ApplicationProperties applicationProperties = binder.bind(
            "bytechef", Bindable.of(ApplicationProperties.class), new NoUnboundElementsBindHandler(BindHandler.DEFAULT))
            .get();

        ApplicationProperties.Scheduler.Quartz quartz = applicationProperties.getScheduler()
            .getQuartz();

        assertThat(quartz.isClustered()).isTrue();
        assertThat(quartz.getClusterCheckinInterval()).isEqualTo(20000L);
    }

    @Test
    void testBindsSessionStore() {
        MapConfigurationPropertySource mapConfigurationPropertySource = new MapConfigurationPropertySource(
            Map.of("bytechef.session.store", "jdbc"));

        Binder binder = new Binder(mapConfigurationPropertySource);

        ApplicationProperties applicationProperties = binder.bind(
            "bytechef", Bindable.of(ApplicationProperties.class), new NoUnboundElementsBindHandler(BindHandler.DEFAULT))
            .get();

        assertThat(applicationProperties.getSession()
            .getStore()).isEqualTo(ApplicationProperties.Session.Store.JDBC);
    }

    @Test
    void testRejectsUnknownSessionStore() {
        MapConfigurationPropertySource mapConfigurationPropertySource = new MapConfigurationPropertySource(
            Map.of("bytechef.session.store", "postgres"));

        Binder binder = new Binder(mapConfigurationPropertySource);

        assertThatThrownBy(() -> binder.bind(
            "bytechef", Bindable.of(ApplicationProperties.class), new NoUnboundElementsBindHandler(BindHandler.DEFAULT))
            .get())
                .isInstanceOf(BindException.class)
                .hasMessageContaining("bytechef.session.store");
    }

    @Test
    void testFieldsDeclareNoDefaultValues() {
        List<String> fieldsWithDefaultValues = new ArrayList<>();

        collectFieldsWithDefaultValues(new ApplicationProperties(), "bytechef", fieldsWithDefaultValues);

        assertThat(fieldsWithDefaultValues)
            .as(
                "Defaults of bytechef.* properties belong in application-bytechef.yml (and the EE app configs), " +
                    "not in ApplicationProperties field initializers")
            .isEmpty();
    }

    @Test
    void testAppWorkflowBinds() {
        MapConfigurationPropertySource source = new MapConfigurationPropertySource(
            Map.of(
                "bytechef.app.workflow.default-wait", "30s",
                "bytechef.app.workflow.max-wait", "60s",
                "bytechef.app.workflow.run-retention-days", "30",
                "bytechef.app.workflow.run-retention-cron", "0 15 3 * * *"));

        App app = new Binder(source)
            .bind("bytechef.app", App.class)
            .get();

        App.WorkflowRun workflow = app.getWorkflow();

        assertThat(workflow.getDefaultWait()).isEqualTo(Duration.ofSeconds(30));
        assertThat(workflow.getMaxWait()).isEqualTo(Duration.ofSeconds(60));
        assertThat(workflow.getRunRetentionDays()).isEqualTo(30L);
        assertThat(workflow.getRunRetentionCron()).isEqualTo("0 15 3 * * *");
    }

    @Test
    void testAppWorkflowKeysBindWithoutUnboundElements() {
        ConfigurationPropertySource source = new MapConfigurationPropertySource(
            Map.of(
                "bytechef.app.workflow.default-wait", "30s",
                "bytechef.app.workflow.max-wait", "60s",
                "bytechef.app.workflow.run-retention-days", "90",
                "bytechef.app.workflow.run-retention-cron", "0 40 2 * * *"));

        Binder binder = new Binder(source);

        assertThatCode(
            () -> binder.bind(
                "bytechef", Bindable.of(ApplicationProperties.class),
                new NoUnboundElementsBindHandler(BindHandler.DEFAULT)))
                    .doesNotThrowAnyException();
    }

    @Test
    void testAppBytechefHostingBindsWithoutUnboundElements() {
        ConfigurationPropertySource source = new MapConfigurationPropertySource(
            Map.of(
                "bytechef.app.bytechef-hosting.calls-per-minute", "600",
                "bytechef.app.bytechef-hosting.max-request-bytes", "1048576"));

        ApplicationProperties applicationProperties = new Binder(source)
            .bind(
                "bytechef", Bindable.of(ApplicationProperties.class),
                new NoUnboundElementsBindHandler(BindHandler.DEFAULT))
            .get();

        App app = applicationProperties.getApp();

        App.BytechefHosting bytechefHosting = app.getBytechefHosting();

        assertThat(bytechefHosting.getCallsPerMinute()).isEqualTo(600);
        assertThat(bytechefHosting.getMaxRequestBytes()).isEqualTo(1048576);
    }

    @Test
    void testAppExecutionBindsWithoutUnboundElements() {
        ConfigurationPropertySource source = new MapConfigurationPropertySource(
            Map.of(
                "bytechef.app.execution.concurrency-limit", "10",
                "bytechef.app.execution.timeout", "60s"));

        ApplicationProperties applicationProperties = new Binder(source)
            .bind(
                "bytechef", Bindable.of(ApplicationProperties.class),
                new NoUnboundElementsBindHandler(BindHandler.DEFAULT))
            .get();

        App.Execution execution = applicationProperties.getApp()
            .getExecution();

        assertThat(execution.getConcurrencyLimit()).isEqualTo(10);
        assertThat(execution.getTimeout()).isEqualTo(Duration.ofSeconds(60));
    }

    @Test
    void testAppChatBindsWithoutUnboundElements() {
        ApplicationProperties applicationProperties = bind(
            new MapPropertySource(
                "test",
                Map.ofEntries(
                    Map.entry("bytechef.app.chat.answer-time-limit", "10m"),
                    Map.entry("bytechef.app.chat.event-concurrency-limit", "8"),
                    Map.entry("bytechef.app.chat.max-answer-length", "200000"),
                    Map.entry("bytechef.app.chat.max-message-length", "8000"),
                    Map.entry("bytechef.app.chat.max-open-streams", "5"),
                    Map.entry("bytechef.app.chat.max-running-answers", "3"),
                    Map.entry("bytechef.app.chat.messages-per-day", "200"),
                    Map.entry("bytechef.app.chat.messages-per-day-of-app", "2000"),
                    Map.entry("bytechef.app.chat.messages-per-minute", "10"),
                    Map.entry("bytechef.app.chat.retention-cron", "0 45 2 * * *"),
                    Map.entry("bytechef.app.chat.retention-days", "90"),
                    Map.entry("bytechef.app.chat.save-interval", "2s"),
                    Map.entry("bytechef.app.chat.sweep-cron", "20 * * * * *"))));

        App app = applicationProperties.getApp();

        App.Chat chat = app.getChat();

        assertThat(chat.getAnswerTimeLimit()).isEqualTo(Duration.ofMinutes(10));
        assertThat(chat.getEventConcurrencyLimit()).isEqualTo(8);
        assertThat(chat.getMaxAnswerLength()).isEqualTo(200000);
        assertThat(chat.getMaxMessageLength()).isEqualTo(8000);
        assertThat(chat.getMaxOpenStreams()).isEqualTo(5);
        assertThat(chat.getMaxRunningAnswers()).isEqualTo(3);
        assertThat(chat.getMessagesPerDay()).isEqualTo(200);
        assertThat(chat.getMessagesPerDayOfApp()).isEqualTo(2000);
        assertThat(chat.getMessagesPerMinute()).isEqualTo(10);
        assertThat(chat.getRetentionCron()).isEqualTo("0 45 2 * * *");
        assertThat(chat.getRetentionDays()).isEqualTo(90);
        assertThat(chat.getSaveInterval()).isEqualTo(Duration.ofSeconds(2));
        assertThat(chat.getSweepCron()).isEqualTo("20 * * * * *");
    }

    @Test
    void testAppChatDefaults() {
        YamlPropertiesFactoryBean yamlPropertiesFactoryBean = new YamlPropertiesFactoryBean();

        yamlPropertiesFactoryBean.setResources(
            new FileSystemResource("../../../apps/server-app/src/main/resources/config/application-bytechef.yml"));

        Properties properties = yamlPropertiesFactoryBean.getObject();

        assertThat(properties).isNotNull();
        assertThat(properties)
            .containsEntry("bytechef.app.chat.answer-time-limit", "10m")
            .containsEntry("bytechef.app.chat.event-concurrency-limit", 8)
            .containsEntry("bytechef.app.chat.max-answer-length", 200000)
            .containsEntry("bytechef.app.chat.max-message-length", 8000)
            .containsEntry("bytechef.app.chat.max-open-streams", 5)
            .containsEntry("bytechef.app.chat.max-running-answers", 3)
            .containsEntry("bytechef.app.chat.messages-per-day", 200)
            .containsEntry("bytechef.app.chat.messages-per-day-of-app", 2000)
            .containsEntry("bytechef.app.chat.messages-per-minute", 10)
            .containsEntry("bytechef.app.chat.retention-cron", "0 45 2 * * *")
            .containsEntry("bytechef.app.chat.retention-days", 90)
            .containsEntry("bytechef.app.chat.save-interval", "2s")
            .containsEntry("bytechef.app.chat.sweep-cron", "20 * * * * *");
    }

    @Test
    void testAppDataTableBindsWithoutUnboundElements() {
        ApplicationProperties applicationProperties = bind(
            new MapPropertySource("test", Map.of("bytechef.app.data-table.summary-timeout", "3s")));

        App app = applicationProperties.getApp();

        App.DataTable dataTable = app.getDataTable();

        assertThat(dataTable.getSummaryTimeout()).isEqualTo(Duration.ofSeconds(3));
    }

    @Test
    void testShippedAppDataTableSummaryTimeout() {
        YamlPropertiesFactoryBean yamlPropertiesFactoryBean = new YamlPropertiesFactoryBean();

        yamlPropertiesFactoryBean.setResources(
            new FileSystemResource("../../../apps/server-app/src/main/resources/config/application-bytechef.yml"));

        Properties properties = yamlPropertiesFactoryBean.getObject();

        assertThat(properties).isNotNull();
        assertThat(properties.getProperty("bytechef.app.data-table.summary-timeout")).isEqualTo("10s");
    }

    @Test
    void testDataTableFilePropertiesBind() {
        ApplicationProperties applicationProperties = bind(
            new MapPropertySource(
                "test",
                Map.of(
                    "bytechef.data-table.file.cleanup-cron", "0 15 3 * * *",
                    "bytechef.data-table.file.max-size-bytes", "5",
                    "bytechef.data-table.file.max-total-size-bytes", "50",
                    "bytechef.data-table.file.removal-concurrency-limit", "2")));

        ApplicationProperties.DataTable dataTable = applicationProperties.getDataTable();

        ApplicationProperties.DataTable.File file = dataTable.getFile();

        assertThat(file.getCleanupCron()).isEqualTo("0 15 3 * * *");
        assertThat(file.getMaxSizeBytes()).isEqualTo(5L);
        assertThat(file.getMaxTotalSizeBytes()).isEqualTo(50L);
        assertThat(file.getRemovalConcurrencyLimit()).isEqualTo(2);
    }

    @Test
    void testShippedDataTableFileProperties() {
        YamlPropertiesFactoryBean yamlPropertiesFactoryBean = new YamlPropertiesFactoryBean();

        yamlPropertiesFactoryBean.setResources(
            new FileSystemResource("../../../apps/server-app/src/main/resources/config/application-bytechef.yml"));

        Properties properties = yamlPropertiesFactoryBean.getObject();

        assertThat(properties).isNotNull();
        assertThat(properties)
            .containsEntry("bytechef.data-table.file.cleanup-cron", "0 50 2 * * *")
            .containsEntry("bytechef.data-table.file.max-size-bytes", 10485760)
            .containsEntry("bytechef.data-table.file.max-total-size-bytes", 1073741824)
            .containsEntry("bytechef.data-table.file.removal-concurrency-limit", 4);
    }

    @Test
    void testAppDeploymentBindsWithoutUnboundElements() {
        ConfigurationPropertySource source = new MapConfigurationPropertySource(
            Map.of(
                "bytechef.app.deployment.poll-cron", "*/30 * * * * *",
                "bytechef.app.deployment.timeout", "30m"));

        ApplicationProperties applicationProperties = new Binder(source)
            .bind(
                "bytechef", Bindable.of(ApplicationProperties.class),
                new NoUnboundElementsBindHandler(BindHandler.DEFAULT))
            .get();

        App.Deployment deployment = applicationProperties.getApp()
            .getDeployment();

        assertThat(deployment.getPollCron()).isEqualTo("*/30 * * * * *");
        assertThat(deployment.getTimeout()).isEqualTo(Duration.ofMinutes(30));
    }

    @Test
    void testAppProxyAndExecutionTimeoutBind() {
        ConfigurationPropertySource source = new MapConfigurationPropertySource(
            Map.of(
                "bytechef.app.execution.timeout", "45s",
                "bytechef.app.proxy.max-request-bytes", "1024",
                "bytechef.app.proxy.max-response-bytes", "2048",
                "bytechef.app.proxy.timeout", "15s"));

        App app = new Binder(source)
            .bind("bytechef.app", App.class)
            .get();

        assertThat(app.getExecution()
            .getTimeout()).isEqualTo(Duration.ofSeconds(45));
        assertThat(app.getProxy()
            .getMaxRequestBytes()).isEqualTo(1024L);
        assertThat(app.getProxy()
            .getMaxResponseBytes()).isEqualTo(2048L);
        assertThat(app.getProxy()
            .getTimeout()).isEqualTo(Duration.ofSeconds(15));
    }

    private static ApplicationProperties bind(PropertySource<?> propertySource) {
        MutablePropertySources propertySources = new MutablePropertySources();

        propertySources.addFirst(propertySource);

        Binder binder = new Binder(ConfigurationPropertySources.from(propertySources));

        return binder
            .bindOrCreate(
                "bytechef", Bindable.of(ApplicationProperties.class),
                new NoUnboundElementsBindHandler(BindHandler.DEFAULT, new UnboundElementsSourceFilter()));
    }

    private static ApplicationProperties.Ai.Provider.Chat bindChat(Map<String, String> properties) {
        Binder binder = new Binder(new MapConfigurationPropertySource(properties));

        ApplicationProperties applicationProperties = binder.bind(
            "bytechef", Bindable.of(ApplicationProperties.class), new NoUnboundElementsBindHandler(BindHandler.DEFAULT))
            .get();

        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ApplicationProperties.Ai.Provider provider = ai.getProvider();

        return provider.getChat();
    }

    private static void collectFieldsWithDefaultValues(
        Object propertyHolder, String path, List<String> fieldsWithDefaultValues) {

        for (Field field : propertyHolder.getClass()
            .getDeclaredFields()) {

            int modifiers = field.getModifiers();

            if (Modifier.isStatic(modifiers) || Modifier.isFinal(modifiers) || field.isSynthetic()) {
                continue;
            }

            ReflectionUtils.makeAccessible(field);

            Object value = ReflectionUtils.getField(field, propertyHolder);
            String fieldPath = path + "." + field.getName();
            Class<?> fieldType = field.getType();

            if (isPropertyHolder(fieldType)) {
                if (value != null) {
                    collectFieldsWithDefaultValues(value, fieldPath, fieldsWithDefaultValues);
                }

                continue;
            }

            if (!isUnsetValue(fieldType, value)) {
                fieldsWithDefaultValues.add(fieldPath + " = " + value);
            }
        }
    }

    private static boolean isPropertyHolder(Class<?> type) {
        return !type.isEnum() && type.getNestHost() == ApplicationProperties.class;
    }

    private static boolean isUnsetValue(Class<?> fieldType, Object value) {
        if (value == null) {
            return true;
        }

        if (fieldType.isPrimitive()) {
            return value.equals(Array.get(Array.newInstance(fieldType, 1), 0));
        }

        if (value instanceof Collection<?> collection) {
            return collection.isEmpty();
        }

        return value instanceof Map<?, ?> map && map.isEmpty();
    }

    private static ApplicationProperties bindPlatformTypes(Map<String, String> properties) {
        Binder binder = new Binder(new MapConfigurationPropertySource(properties));

        return binder.bindOrCreate("bytechef", ApplicationProperties.class);
    }
}

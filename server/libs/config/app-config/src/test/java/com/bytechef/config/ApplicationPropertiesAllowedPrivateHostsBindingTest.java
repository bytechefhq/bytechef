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

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

/**
 * @author Ivica Cardic
 */
@SuppressWarnings("PMD.AvoidUsingHardCodedIP")
public class ApplicationPropertiesAllowedPrivateHostsBindingTest {

    private final ApplicationContextRunner applicationContextRunner = new ApplicationContextRunner()
        .withUserConfiguration(TestConfiguration.class)
        .withPropertyValues(
            "bytechef.oauth2.discovery.allowed-private-hosts=", "bytechef.webhook-delivery.allowed-private-hosts=");

    @Test
    public void testListsAreEmptyByDefault() {
        assertAllowedPrivateHosts(applicationContextRunner, List.of(), List.of());
    }

    @Test
    public void testCurrentNamesBind() {
        assertAllowedPrivateHosts(
            applicationContextRunner.withPropertyValues(
                "bytechef.oauth2.discovery.allowed-private-hosts=login.internal",
                "bytechef.webhook-delivery.allowed-private-hosts=alerts.internal,10.0.0.5"),
            List.of("login.internal"), List.of("alerts.internal", "10.0.0.5"));
    }

    @Test
    public void testFormerNamesBind() {
        assertAllowedPrivateHosts(
            applicationContextRunner.withPropertyValues(
                "bytechef.oauth2.discovery.allowed-hosts[0]=login.internal",
                "bytechef.webhook-delivery.allowed-hosts=alerts.internal,10.0.0.5"),
            List.of("login.internal"), List.of("alerts.internal", "10.0.0.5"));
    }

    @Test
    public void testFormerNamesBindFromEnvironmentVariables() {
        assertAllowedPrivateHosts(
            withEnvironmentVariables(
                Map.of(
                    "BYTECHEF_OAUTH2_DISCOVERY_ALLOWED_HOSTS", "login.internal",
                    "BYTECHEF_WEBHOOK_DELIVERY_ALLOWED_HOSTS", "alerts.internal,10.0.0.5")),
            List.of("login.internal"), List.of("alerts.internal", "10.0.0.5"));
    }

    @Test
    public void testCurrentAndFormerNamesAreMerged() {
        assertAllowedPrivateHosts(
            withEnvironmentVariables(
                Map.of(
                    "BYTECHEF_WEBHOOK_DELIVERY_ALLOWED_HOSTS", "alerts.internal,10.0.0.5",
                    "BYTECHEF_WEBHOOK_DELIVERY_ALLOWED_PRIVATE_HOSTS", "alerts.internal,chat.internal")),
            List.of(), List.of("alerts.internal", "chat.internal", "10.0.0.5"));
    }

    @Test
    public void testComponentHttpListBinds() {
        assertComponentHttpHosts(applicationContextRunner, List.of());
        assertComponentHttpHosts(
            applicationContextRunner.withPropertyValues("bytechef.component.http.allowed-private-hosts="), List.of());
        assertComponentHttpHosts(
            withEnvironmentVariables(
                Map.of("BYTECHEF_COMPONENT_HTTP_ALLOWED_PRIVATE_HOSTS", "jira.internal,*.corp.local,10.0.0.0/8")),
            List.of("jira.internal", "*.corp.local", "10.0.0.0/8"));
    }

    @Test
    public void testAnInvalidEntryStopsTheStartup() {
        for (String prefix : List.of(
            "bytechef.ai.agent-utils", "bytechef.component.http", "bytechef.oauth2.discovery",
            "bytechef.webhook-delivery")) {

            applicationContextRunner
                .withPropertyValues(prefix + ".allowed-private-hosts=https://jira.internal")
                .run(context -> {
                    assertThat(context).hasFailed();

                    assertThat(context.getStartupFailure()).rootCause()
                        .hasMessageContaining("https:");
                    assertThat(context.getStartupFailure()).hasStackTraceContaining(
                        prefix + ".allowed-private-hosts is not valid");
                });
        }
    }

    private static void assertComponentHttpHosts(
        ApplicationContextRunner applicationContextRunner, List<String> hosts) {

        applicationContextRunner.run(context -> {
            assertThat(context).hasNotFailed();

            ApplicationProperties applicationProperties = context.getBean(ApplicationProperties.class);

            ApplicationProperties.Component component = applicationProperties.getComponent();

            ApplicationProperties.Component.Http http = component.getHttp();

            assertThat(http.getAllowedPrivateHosts()).isEqualTo(hosts);
        });
    }

    private ApplicationContextRunner withEnvironmentVariables(Map<String, Object> environmentVariables) {
        return applicationContextRunner.withInitializer(
            applicationContext -> applicationContext.getEnvironment()
                .getPropertySources()
                .addFirst(
                    new SystemEnvironmentPropertySource(
                        StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, environmentVariables)));
    }

    private static void assertAllowedPrivateHosts(
        ApplicationContextRunner applicationContextRunner, List<String> discoveryHosts,
        List<String> webhookDeliveryHosts) {

        applicationContextRunner.run(context -> {
            assertThat(context).hasNotFailed();

            ApplicationProperties applicationProperties = context.getBean(ApplicationProperties.class);

            ApplicationProperties.Oauth2 oauth2 = applicationProperties.getOauth2();

            ApplicationProperties.Oauth2.Discovery discovery = oauth2.getDiscovery();

            assertThat(discovery.getAllowedPrivateHosts()).isEqualTo(discoveryHosts);

            ApplicationProperties.WebhookDelivery webhookDelivery = applicationProperties.getWebhookDelivery();

            assertThat(webhookDelivery.getAllowedPrivateHosts()).isEqualTo(webhookDeliveryHosts);
        });
    }

    @EnableConfigurationProperties(ApplicationProperties.class)
    static class TestConfiguration {
    }
}

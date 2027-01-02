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

package com.bytechef.server.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.config.ApplicationProperties;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.util.unit.DataSize;

/**
 * @author Ivica Cardic
 */
class BytechefProfileSecurityLimitsTest {

    @Test
    void testTheBytechefProfileLimitsImportedProjectArchives() throws IOException {
        ApplicationProperties.Automation.ProjectImport projectImport = bind(
            "bytechef.automation.project-import", ApplicationProperties.Automation.ProjectImport.class);

        assertThat(projectImport.getMaxEntryCount()).isPositive();
        assertThat(projectImport.getMaxEntrySize()).isGreaterThan(DataSize.ofBytes(0));
        assertThat(projectImport.getMaxTotalSize()).isGreaterThan(DataSize.ofBytes(0));
    }

    @Test
    void testTheBytechefProfileLocksPasswordSignIn() throws IOException {
        ApplicationProperties.Security.Login login = bind(
            "bytechef.security.login", ApplicationProperties.Security.Login.class);

        assertThat(login.getMaxFailedAttempts()).isEqualTo(10);
        assertThat(login.getLockoutDuration()).isEqualTo(Duration.ofMinutes(15));
    }

    @Test
    void testTheBytechefProfileLocksTwoFactorVerification() throws IOException {
        ApplicationProperties.Security.TwoFactorAuthentication twoFactorAuthentication = bind(
            "bytechef.security.two-factor-authentication",
            ApplicationProperties.Security.TwoFactorAuthentication.class);

        assertThat(twoFactorAuthentication.getMaxFailedAttempts()).isPositive();
        assertThat(twoFactorAuthentication.getLockoutDuration()).isGreaterThan(Duration.ZERO);
    }

    @Test
    void testTheBytechefProfileAllowsNoConfigPrefix() throws IOException {
        StandardEnvironment standardEnvironment = loadEnvironment();

        assertThat(standardEnvironment.getProperty("bytechef.workflow.config.allowed-prefixes")).isBlank();
    }

    @Test
    void testTheBytechefProfileAllowsNoPrivateHost() throws IOException {
        StandardEnvironment standardEnvironment = loadEnvironment();

        for (String name : List.of(
            "bytechef.ai.agent-utils", "bytechef.component.http", "bytechef.oauth2.discovery",
            "bytechef.webhook-delivery")) {

            Binder binder = Binder.get(standardEnvironment);

            List<String> allowedPrivateHosts = binder
                .bind(name + ".allowed-private-hosts", Bindable.listOf(String.class))
                .orElse(List.of());

            assertThat(allowedPrivateHosts)
                .as(name)
                .isEmpty();
        }
    }

    private static <T> T bind(String name, Class<T> type) throws IOException {
        return Binder.get(loadEnvironment())
            .bind(name, type)
            .orElseThrow(() -> new AssertionError(name + " is not set"));
    }

    private static StandardEnvironment loadEnvironment() throws IOException {
        List<PropertySource<?>> propertySources = new YamlPropertySourceLoader().load(
            "application-bytechef", new ClassPathResource("config/application-bytechef.yml"));

        StandardEnvironment standardEnvironment = new StandardEnvironment();

        MutablePropertySources mutablePropertySources = standardEnvironment.getPropertySources();

        propertySources.forEach(mutablePropertySources::addLast);

        return standardEnvironment;
    }
}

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

package com.bytechef.eval.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.evaluator.Evaluator;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.SystemEnvironmentPropertySource;

/**
 * @author Ivica Cardic
 */
class EvaluatorConfigurationTest {

    private final ApplicationContextRunner applicationContextRunner = new ApplicationContextRunner()
        .withUserConfiguration(EvaluatorConfiguration.class)
        .withPropertyValues("app.setting=value", "spring.datasource.password=secret");

    @Test
    void testConfigReadsAnAllowedProperty() {
        applicationContextRunner.withPropertyValues("bytechef.workflow.config.allowed-prefixes=app.")
            .run(context -> assertThat(evaluate(context.getBean(Evaluator.class), "app.setting")).isEqualTo("value"));
    }

    @Test
    void testConfigReadsAPropertyAllowedByTheEnvironmentVariable() {
        applicationContextRunner.withInitializer(applicationContext -> {
            ConfigurableEnvironment environment = applicationContext.getEnvironment();

            MutablePropertySources propertySources = environment.getPropertySources();

            propertySources.addFirst(
                new SystemEnvironmentPropertySource(
                    "test-systemEnvironment", Map.of("BYTECHEF_WORKFLOW_CONFIG_ALLOWED_PREFIXES", "app.")));

            ConfigurationPropertySources.attach(environment);
        })
            .run(context -> assertThat(evaluate(context.getBean(Evaluator.class), "app.setting")).isEqualTo("value"));
    }

    @Test
    void testConfigRefusesAPropertyOutsideTheAllowedPrefixes() {
        applicationContextRunner.withPropertyValues("bytechef.workflow.config.allowed-prefixes=app.")
            .run(context -> assertRefused(context.getBean(Evaluator.class), "spring.datasource.password"));
    }

    @Test
    void testConfigRefusesEveryPropertyByDefault() {
        applicationContextRunner.run(context -> assertRefused(context.getBean(Evaluator.class), "app.setting"));
    }

    private static void assertRefused(Evaluator evaluator, String propertyName) {
        assertThatThrownBy(() -> evaluate(evaluator, propertyName))
            .hasMessageContaining("is not allowed");
    }

    private static Object evaluate(Evaluator evaluator, String propertyName) {
        Map<String, Object> result = evaluator.evaluate(
            Map.of("setting", "=config('" + propertyName + "')"), Map.of());

        return result.get("setting");
    }
}

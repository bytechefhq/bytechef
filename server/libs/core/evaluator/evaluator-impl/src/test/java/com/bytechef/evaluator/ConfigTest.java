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

package com.bytechef.evaluator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.mock.env.MockEnvironment;

/**
 * @author Ivica Cardic
 */
class ConfigTest {

    @Test
    void testReturnsValueForAllowedPrefix() throws Exception {
        MockEnvironment environment = new MockEnvironment();

        environment.setProperty("bytechef.workflow.config.allowed-prefixes", "app.");
        environment.setProperty("app.setting", "value");

        Config config = new Config(environment);

        assertThat(config.execute(null, null, "app.setting")
            .getValue()).isEqualTo("value");
    }

    @Test
    void testDeniesPropertyOutsideAllowlist() {
        MockEnvironment environment = new MockEnvironment();

        environment.setProperty("bytechef.workflow.config.allowed-prefixes", "app.");
        environment.setProperty("spring.datasource.password", "secret");

        Config config = new Config(environment);

        assertThatThrownBy(() -> config.execute(null, null, "spring.datasource.password"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testReturnsValueForAllowedPrefixBoundAsIndexedList() throws Exception {
        MockEnvironment environment = new MockEnvironment();

        environment.setProperty("bytechef.workflow.config.allowed-prefixes[0]", "other.");
        environment.setProperty("bytechef.workflow.config.allowed-prefixes[1]", "app.");
        environment.setProperty("app.setting", "value");

        Config config = new Config(environment);

        assertThat(config.execute(null, null, "app.setting")
            .getValue()).isEqualTo("value");
    }

    @Test
    void testEmptyAllowlistDeniesEverything() {
        MockEnvironment environment = new MockEnvironment();

        environment.setProperty("app.setting", "value");

        Config config = new Config(environment);

        assertThatThrownBy(() -> config.execute(null, null, "app.setting"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", " ", ",", "app.,", ",app.", " , app."
    })
    void testBlankPrefixAllowsNothing(String allowedPrefixes) {
        MockEnvironment environment = new MockEnvironment();

        environment.setProperty("bytechef.workflow.config.allowed-prefixes", allowedPrefixes);
        environment.setProperty("spring.datasource.password", "secret");

        Config config = new Config(environment);

        assertThatThrownBy(() -> config.execute(null, null, "spring.datasource.password"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testDeniesPropertyWithSimilarName() {
        MockEnvironment environment = new MockEnvironment();

        environment.setProperty("bytechef.workflow.config.allowed-prefixes", "other., app.");
        environment.setProperty("application.secret", "secret");

        Config config = new Config(environment);

        assertThatThrownBy(() -> config.execute(null, null, "application.secret"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testPropertySourceWithHigherPrecedenceReplacesTheAllowlist() {
        MockEnvironment environment = new MockEnvironment();

        MutablePropertySources propertySources = environment.getPropertySources();

        propertySources.addFirst(
            new MapPropertySource("override", Map.of("bytechef.workflow.config.allowed-prefixes", "app.")));

        environment.setProperty("bytechef.workflow.config.allowed-prefixes[0]", "app.");
        environment.setProperty("bytechef.workflow.config.allowed-prefixes[1]", "spring.");
        environment.setProperty("spring.datasource.password", "secret");

        Config config = new Config(environment);

        assertThatThrownBy(() -> config.execute(null, null, "spring.datasource.password"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("is not allowed");
    }

    @Test
    void testEvaluatorReportsAllowedPropertyThatIsNotSet() {
        MockEnvironment environment = new MockEnvironment();

        environment.setProperty("bytechef.workflow.config.allowed-prefixes", "app.");

        Evaluator evaluator = SpelEvaluator.builder()
            .environment(environment)
            .build();

        assertThatThrownBy(() -> evaluator.evaluate(Map.of("url", "=config('app.missing')"), Map.of()))
            .isInstanceOf(ExpressionEvaluationException.class)
            .hasMessageContaining("config('app.missing') is not set");
    }

    @Test
    void testEvaluatorReportsDeniedProperty() {
        MockEnvironment environment = new MockEnvironment();

        environment.setProperty("app.setting", "value");

        Evaluator evaluator = SpelEvaluator.builder()
            .environment(environment)
            .build();

        assertThatThrownBy(() -> evaluator.evaluate(Map.of("url", "=config('app.setting')"), Map.of()))
            .isInstanceOf(ExpressionEvaluationException.class)
            .hasMessageContaining("config('app.setting') is not allowed");
    }

    @Test
    void testEvaluatorReturnsAllowedProperty() {
        MockEnvironment environment = new MockEnvironment();

        environment.setProperty("bytechef.workflow.config.allowed-prefixes", "app.");
        environment.setProperty("app.setting", "value");

        Evaluator evaluator = SpelEvaluator.builder()
            .environment(environment)
            .build();

        assertThat(evaluator.evaluate(Map.of("url", "=config('app.setting')"), Map.of()))
            .containsEntry("url", "value");
    }
}

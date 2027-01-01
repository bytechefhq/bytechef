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

import jakarta.annotation.PostConstruct;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.LazyInitializationBeanFactoryPostProcessor;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/**
 * @author Ivica Cardic
 */
class LazyInitializationConfigurationTest {

    private static final List<String> CREATED_BEANS = new CopyOnWriteArrayList<>();

    private final ApplicationContextRunner applicationContextRunner = new ApplicationContextRunner()
        .withInitializer(applicationContext -> applicationContext.addBeanFactoryPostProcessor(
            new LazyInitializationBeanFactoryPostProcessor()))
        .withUserConfiguration(
            LazyInitializationConfiguration.class, InitializingConfiguration.class, PlainConfiguration.class,
            PostConstructConfiguration.class);

    @BeforeEach
    void beforeEach() {
        CREATED_BEANS.clear();
    }

    @Test
    void testStartupWorkBeansAreCreatedWithLazyInitialization() {
        applicationContextRunner.run(applicationContext -> assertThat(CREATED_BEANS)
            .containsExactlyInAnyOrder("initializingBean", "postConstruct"));
    }

    @Configuration
    static class InitializingConfiguration implements InitializingBean {

        @Override
        public void afterPropertiesSet() {
            CREATED_BEANS.add("initializingBean");
        }
    }

    @Configuration
    static class PlainConfiguration {

        PlainConfiguration() {
            CREATED_BEANS.add("plain");
        }
    }

    @Configuration
    static class PostConstructConfiguration {

        @PostConstruct
        void onPostConstruct() {
            CREATED_BEANS.add("postConstruct");
        }
    }
}

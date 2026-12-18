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

package com.bytechef.platform.component.handler.loader;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.component.petstore.PetstoreComponentHandler;
import com.bytechef.component.postgresql.PostgreSQLJdbcComponentHandler;
import com.bytechef.component.slack.SlackComponentHandler;
import com.bytechef.platform.component.jdbc.handler.loader.JdbcComponentHandlerLoader;
import com.bytechef.platform.component.oas.handler.loader.OpenApiComponentHandlerLoader;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * @author Ivica Cardic
 */
class ComponentHandlerLoaderContextClassLoaderTest {

    private ClassLoader contextClassLoader;

    @BeforeEach
    void beforeEach() {
        Thread thread = Thread.currentThread();

        contextClassLoader = thread.getContextClassLoader();

        thread.setContextClassLoader(ClassLoader.getPlatformClassLoader());
    }

    @AfterEach
    void afterEach() {
        Thread thread = Thread.currentThread();

        thread.setContextClassLoader(contextClassLoader);
    }

    @ParameterizedTest
    @MethodSource("componentHandlerLoaders")
    void testLoadComponentHandlerWhenContextClassLoaderCannotSeeComponents(
        ComponentHandlerLoader componentHandlerLoader, Class<?> providerClass) {

        assertThat(componentHandlerLoader.loadComponentHandler(providerClass.getName())).isPresent();
    }

    @ParameterizedTest
    @MethodSource("componentHandlerLoaders")
    void testLoadProviderEntriesWhenContextClassLoaderCannotSeeComponents(
        ComponentHandlerLoader componentHandlerLoader, Class<?> providerClass) {

        assertThat(componentHandlerLoader.loadProviderEntries())
            .extracting(ComponentHandlerLoader.ProviderEntry::providerClassName)
            .contains(providerClass.getName());
    }

    @ParameterizedTest
    @MethodSource("componentHandlerLoaders")
    void testLoadComponentHandlersWhenContextClassLoaderCannotSeeComponents(
        ComponentHandlerLoader componentHandlerLoader) {

        assertThat(componentHandlerLoader.loadComponentHandlers()).isNotEmpty();
    }

    private static Stream<Arguments> componentHandlerLoaders() {
        return Stream.of(
            Arguments.of(new DefaultComponentHandlerLoader(), SlackComponentHandler.class),
            Arguments.of(new JdbcComponentHandlerLoader(), PostgreSQLJdbcComponentHandler.class),
            Arguments.of(new OpenApiComponentHandlerLoader(), PetstoreComponentHandler.class));
    }
}

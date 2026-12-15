/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.customcomponent.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.component.definition.Authorization;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.definition.ConnectionDefinition;
import com.bytechef.component.definition.Property;
import com.bytechef.ee.platform.customcomponent.configuration.domain.CustomComponent.Language;
import com.bytechef.ee.platform.customcomponent.loader.ComponentHandlerLoader;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class CustomComponentStarterTemplateTest {

    @TempDir
    private Path tempDir;

    @Test
    void testUncommentedConnectionDeclaresTokenReadByBearerAuthorization() throws IOException {
        ComponentDefinition componentDefinition = loadUncommentedTemplate();

        ConnectionDefinition connectionDefinition = componentDefinition.getConnection()
            .orElseThrow();

        List<? extends Authorization> authorizations = connectionDefinition.getAuthorizations();

        assertThat(authorizations).hasSize(1);

        Authorization authorization = authorizations.getFirst();

        assertThat(authorization.getType()).isEqualTo(AuthorizationType.BEARER_TOKEN);

        List<? extends Property> properties = authorization.getProperties();

        assertThat(properties)
            .extracting(Property::getName)
            .containsExactly(Authorization.TOKEN);
    }

    @Test
    void testHttpExampleRequestsResponseBody() throws IOException {
        assertThat(readUncommentedTemplate())
            .contains("context.http({")
            .contains("configuration: {responseType: \"JSON\"}")
            .doesNotContain("\"Authorization\"");
    }

    private ComponentDefinition loadUncommentedTemplate() throws IOException {
        Path path = Files.writeString(tempDir.resolve("starter.js"), readUncommentedTemplate());

        URI uri = path.toUri();

        return ComponentHandlerLoader.loadComponentDefinition(uri.toURL(), Language.JAVASCRIPT);
    }

    private static String readUncommentedTemplate() throws IOException {
        ClassLoader classLoader = CustomComponentFacadeImpl.class.getClassLoader();

        try (InputStream inputStream = Objects.requireNonNull(
            classLoader.getResourceAsStream("custom-component-templates/starter.js"))) {

            String template = new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);

            return template.replace("__NAME__", "acme")
                .replaceAll("(?m)^(\\s*)//", "$1");
        }
    }
}

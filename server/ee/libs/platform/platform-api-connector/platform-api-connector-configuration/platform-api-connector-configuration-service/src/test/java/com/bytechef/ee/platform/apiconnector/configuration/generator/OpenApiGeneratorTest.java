/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.configuration.generator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class OpenApiGeneratorTest {

    private static final String SPECIFICATION = """
        openapi: 3.0.0
        info:
          title: Pet Store
          version: 1.0.0
        servers:
          - url: https://api.example.com
        paths:
          /pets:
            get:
              operationId: listPets
              summary: List pets
              responses:
                '200':
                  description: The pets.
        """;

    @TempDir
    private Path tempDir;

    @Test
    void testGenerateReturnsTheDefinitionAndDeletesTheTemporaryDirectories() throws Exception {
        Path specificationPath = tempDir.resolve("specification.yaml");

        Files.writeString(specificationPath, SPECIFICATION);

        Set<Path> temporaryDirectories = getTemporaryDirectories();

        String definition = OpenApiGenerator.generate("connector", specificationPath);

        assertThat(definition).contains("listPets");
        assertThat(getTemporaryDirectories()).isSubsetOf(temporaryDirectories);
    }

    @Test
    void testGenerateOffersEveryServerOfTheDocument() throws Exception {
        String definition = generate(
            SPECIFICATION.replace(
                "  - url: https://api.example.com\n",
                "  - url: https://api.example.com\n  - url: https://sandbox.example.com\n"));

        assertThat(definition).contains("baseUri", "https://api.example.com", "https://sandbox.example.com");
    }

    @Test
    void testGenerateSupportsEveryOAuth2Flow() throws Exception {
        String definition = generate(SPECIFICATION + """
            components:
              securitySchemes:
                login:
                  type: oauth2
                  flows:
                    authorizationCode:
                      authorizationUrl: https://login.example.com/authorize
                      tokenUrl: https://login.example.com/token
                      refreshUrl: https://login.example.com/refresh
                      scopes: {'pets:read': Read pets}
                    clientCredentials:
                      tokenUrl: https://login.example.com/token
                      scopes: {'pets:read': Read pets, 'pets:write': Change pets}
                    implicit:
                      authorizationUrl: https://login.example.com/authorize
                      scopes: {'pets:read': Read pets}
                    password:
                      tokenUrl: https://login.example.com/token
                      scopes: {'pets:read': Read pets}
            """);

        assertThat(definition).contains(
            "OAUTH2_AUTHORIZATION_CODE", "OAUTH2_CLIENT_CREDENTIALS", "OAUTH2_IMPLICIT_CODE",
            "OAUTH2_RESOURCE_OWNER_PASSWORD", "https://login.example.com/token", "pets:read,pets:write");
    }

    @Test
    void testGenerateSupportsOAuth2FlowsWithoutScopes() throws Exception {
        String definition = generate(SPECIFICATION + """
            components:
              securitySchemes:
                login:
                  type: oauth2
                  flows:
                    clientCredentials:
                      tokenUrl: https://login.example.com/token
                      scopes: {}
                    password:
                      tokenUrl: https://login.example.com/token
                      scopes: {}
            """);

        assertThat(definition).contains("OAUTH2_CLIENT_CREDENTIALS", "OAUTH2_RESOURCE_OWNER_PASSWORD");
    }

    @Test
    void testGenerateDeletesTheTemporaryDirectoriesWhenTheGenerationFails() throws IOException {
        Set<Path> temporaryDirectories = getTemporaryDirectories();

        assertThatThrownBy(() -> OpenApiGenerator.generate("connector", tempDir.resolve("missing.yaml")))
            .isInstanceOf(Exception.class);

        assertThat(getTemporaryDirectories()).isSubsetOf(temporaryDirectories);
    }

    private String generate(String specification) throws Exception {
        Path specificationPath = tempDir.resolve("specification.yaml");

        Files.writeString(specificationPath, specification);

        return OpenApiGenerator.generate("connector", specificationPath);
    }

    private static Set<Path> getTemporaryDirectories() throws IOException {
        Set<Path> temporaryDirectories = new HashSet<>();

        Path temporaryDirectory = Path.of(System.getProperty("java.io.tmpdir"));

        for (String glob : new String[] {
            "open_api_output*", "jars*"
        }) {
            try (DirectoryStream<Path> directoryStream = Files.newDirectoryStream(temporaryDirectory, glob)) {
                for (Path path : directoryStream) {
                    temporaryDirectories.add(path);
                }
            }
        }

        return temporaryDirectories;
    }
}

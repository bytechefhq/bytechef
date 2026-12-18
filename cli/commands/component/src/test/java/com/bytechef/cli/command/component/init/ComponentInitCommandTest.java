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

package com.bytechef.cli.command.component.init;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bytechef.cli.CliApplication;
import com.bytechef.cli.command.component.init.openapi.ComponentInitOpenApiGenerator;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.PrintStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledInNativeImage;
import org.junit.jupiter.api.condition.EnabledInNativeImage;
import org.junit.jupiter.api.io.TempDir;

/**
 * @author Ivica Cardic
 */
class ComponentInitCommandTest {

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() throws IOException {
        Path outputPath = tempDir.resolve("petstore");

        if (Files.exists(outputPath)) {
            Files.walk(outputPath)
                .sorted(Comparator.reverseOrder())
                .map(Path::toFile)
                .forEach(File::delete);
        }
    }

    @DisabledInNativeImage
    @Test
    void testComponentInitGeneratesExpectedFiles() {
        URL url = ComponentInitCommandTest.class.getResource("/dependencies/petstore.yaml");
        String outputPath = tempDir.toAbsolutePath()
            .toString();

        CliApplication.execute(
            "component", "init", "--open-api-path", url.getFile(), "--output-path", outputPath, "--name", "petstore");

        Path componentDir = tempDir.resolve("petstore");

        assertTrue(Files.exists(componentDir), "Component directory should be created");

        Path mainJavaDir = componentDir.resolve("src/main/java/com/bytechef/component/petstore");

        assertTrue(
            Files.exists(mainJavaDir.resolve("PetstoreComponentHandler.java")),
            "ComponentHandler should be generated");
        assertTrue(
            Files.exists(mainJavaDir.resolve("AbstractPetstoreComponentHandler.java")),
            "AbstractComponentHandler should be generated");
        assertTrue(
            Files.exists(mainJavaDir.resolve("connection/PetstoreConnection.java")),
            "Connection class should be generated");

        Path actionDir = mainJavaDir.resolve("action");

        assertTrue(Files.exists(actionDir), "Action directory should be created");
        assertTrue(
            Files.exists(actionDir.resolve("PetstoreListPetsAction.java")),
            "ListPets action should be generated");
    }

    @DisabledInNativeImage
    @Test
    void testInternalComponentDefinitionOmitsUndeclaredFields() throws Exception {
        URL url = ComponentInitCommandTest.class.getResource("/dependencies/petstore.yaml");
        String outputPath = tempDir.toAbsolutePath()
            .toString();

        ComponentInitOpenApiGenerator componentInitOpenApiGenerator = new ComponentInitOpenApiGenerator(
            "com.bytechef.component", "petstore", 1, true, url.getFile(), outputPath, "../../cli-app/libs");

        componentInitOpenApiGenerator.generate();

        String definition = Files.readString(
            tempDir.resolve("petstore/src/test/resources/definition/petstore_v1.json"));

        assertTrue(definition.contains("\"actions\""), definition);
        assertFalse(definition.contains("\"agentChannels\""), definition);
        assertFalse(definition.contains("\"agentReplyDefinition\""), definition);
        assertFalse(definition.contains("\"riskLevel\""), definition);
    }

    @DisabledInNativeImage
    @Test
    void testComponentInitWithDifferentOpenApiSpec() {
        URL url = ComponentInitCommandTest.class.getResource("/dependencies/petstore2.yaml");
        String outputPath = tempDir.toAbsolutePath()
            .toString();

        CliApplication.execute(
            "component", "init", "--open-api-path", url.getFile(), "--output-path", outputPath, "--name", "petstore");

        Path componentDir = tempDir.resolve("petstore");

        assertTrue(Files.exists(componentDir), "Component directory should be created");

        Path mainJavaDir = componentDir.resolve("src/main/java/com/bytechef/component/petstore");

        assertTrue(
            Files.exists(mainJavaDir.resolve("PetstoreComponentHandler.java")),
            "ComponentHandler should be generated");
    }

    @EnabledInNativeImage
    @Test
    void testComponentInitIsRefusedInTheNativeBuild() {
        String outputPath = tempDir.toAbsolutePath()
            .toString();

        ByteArrayOutputStream errorStream = new ByteArrayOutputStream();
        PrintStream originalErrorStream = System.err;

        System.setErr(new PrintStream(errorStream, true, StandardCharsets.UTF_8));

        int exitCode;

        try {
            exitCode = CliApplication.execute(
                "component", "init", "--open-api-path", tempDir.resolve("openapi.yaml")
                    .toString(),
                "--output-path", outputPath, "--name", "petstore");
        } finally {
            System.setErr(originalErrorStream);
        }

        String errorOutput = errorStream.toString(StandardCharsets.UTF_8);

        assertEquals(1, exitCode);
        assertTrue(
            errorOutput.contains("from an OpenAPI specification is not available in the native build"),
            "The refusal should name the OpenAPI generation: " + errorOutput);
        assertTrue(
            errorOutput.contains("./gradlew :cli:cli-app:installDist"), "The refusal should name the JVM build");
    }
}

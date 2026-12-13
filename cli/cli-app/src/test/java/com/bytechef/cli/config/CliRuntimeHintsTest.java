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

package com.bytechef.cli.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bytechef.cli.command.automation.AppLink;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.TypeReference;
import org.springframework.aot.hint.predicate.RuntimeHintsPredicates;

/**
 * @author Ivica Cardic
 */
class CliRuntimeHintsTest {

    private static final Pattern MODEL_PACKAGE_PATTERN = Pattern.compile("modelPackage\\.set\\(\"([^\"]+)\"\\)");

    private static final Map<String, String> SAMPLE_MODEL_CLASS_NAMES = Map.of(
        "com.bytechef.cli.client.automation.model",
        "com.bytechef.cli.client.automation.model.ApplyProjectWorkflowDefinitionRequestModel",
        "com.bytechef.cli.client.automationapiplatform.model",
        "com.bytechef.cli.client.automationapiplatform.model.ApiCollectionEnabledInputModel",
        "com.bytechef.cli.client.automationapp.model",
        "com.bytechef.cli.client.automationapp.model.AppInstanceSecretKeyModel",
        "com.bytechef.cli.client.automationdatatable.model",
        "com.bytechef.cli.client.automationdatatable.model.BatchRowModel",
        "com.bytechef.cli.client.embeddedconfiguration.model",
        "com.bytechef.cli.client.embeddedconfiguration.model.AuthorizationTypeModel",
        "com.bytechef.cli.client.embeddedexecution.model",
        "com.bytechef.cli.client.embeddedexecution.model.EnvironmentModel",
        "com.bytechef.cli.client.platformcustomcomponent.model",
        "com.bytechef.cli.client.platformcustomcomponent.model.AbstractOpenApiSchema");

    private final RuntimeHints runtimeHints = new RuntimeHints();

    @BeforeEach
    void beforeEach() {
        CliRuntimeHints cliRuntimeHints = new CliRuntimeHints();

        cliRuntimeHints.registerHints(runtimeHints, CliRuntimeHintsTest.class.getClassLoader());
    }

    @Test
    void testRegistersTheSkeletonTemplates() {
        assertTrue(
            RuntimeHintsPredicates.resource()
                .forResource("skeleton/component/starter.js")
                .test(runtimeHints));
        assertTrue(
            RuntimeHintsPredicates.resource()
                .forResource("skeleton/libs/component-api.jar")
                .test(runtimeHints));
    }

    @Test
    void testClientModelPackagesMatchTheClientModules() throws IOException {
        assertEquals(clientModuleModelPackages(), new TreeSet<>(CliRuntimeHints.CLIENT_MODEL_PACKAGES));
    }

    @Test
    void testRegistersEveryClientModelPackage() {
        for (String clientModelPackage : CliRuntimeHints.CLIENT_MODEL_PACKAGES) {
            String sampleClassName = SAMPLE_MODEL_CLASS_NAMES.get(clientModelPackage);

            assertNotNull(sampleClassName, "No sample model class for " + clientModelPackage);
            assertTrue(
                RuntimeHintsPredicates.reflection()
                    .onType(TypeReference.of(sampleClassName))
                    .test(runtimeHints),
                sampleClassName);
        }
    }

    @Test
    void testRegistersTheAccessorsJacksonCallsOnAResponseModel() throws ClassNotFoundException {
        assertTrue(
            RuntimeHintsPredicates.reflection()
                .onMethodInvocation(
                    "com.bytechef.cli.client.automationapp.model.AppInstanceSecretKeyModel", "getSecretKey")
                .test(runtimeHints));
        assertTrue(
            RuntimeHintsPredicates.reflection()
                .onMethodInvocation(
                    "com.bytechef.cli.client.automationapp.model.AppInstanceSecretKeyModel", "setSecretKey")
                .test(runtimeHints));
    }

    @Test
    void testRegistersTheCommandRecords() {
        assertTrue(
            RuntimeHintsPredicates.reflection()
                .onType(AppLink.class)
                .test(runtimeHints));
        assertTrue(
            RuntimeHintsPredicates.reflection()
                .onMethodInvocation(AppLink.class, "instanceId")
                .test(runtimeHints));
    }

    private static Set<String> clientModuleModelPackages() throws IOException {
        Set<String> modelPackages = new TreeSet<>();
        List<Path> buildFiles;

        try (Stream<Path> paths = Files.list(repositoryRoot().resolve("cli/clients"))) {
            buildFiles = paths.map(path -> path.resolve("build.gradle.kts"))
                .filter(Files::exists)
                .toList();
        }

        for (Path buildFile : buildFiles) {
            Matcher matcher = MODEL_PACKAGE_PATTERN.matcher(Files.readString(buildFile));

            assertTrue(matcher.find(), "No modelPackage in " + buildFile);

            modelPackages.add(matcher.group(1));
        }

        return modelPackages;
    }

    private static Path repositoryRoot() {
        Path directory = Path.of("")
            .toAbsolutePath();

        while (directory != null && !Files.exists(directory.resolve("cli/clients"))) {
            directory = directory.getParent();
        }

        assertNotNull(directory, "No cli/clients directory above the working directory");

        return directory;
    }
}

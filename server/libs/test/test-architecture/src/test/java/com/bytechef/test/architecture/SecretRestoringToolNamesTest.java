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

package com.bytechef.test.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class SecretRestoringToolNamesTest {

    private static final String PROVIDER_CLASS_NAME =
        "com.bytechef.ee.platform.ai.guardrails.engine.WorkspaceGuardrailsProviderImpl";

    @Test
    void testEveryToolThatGetsSecretsBackExists() throws IOException, ReflectiveOperationException {
        Set<String> missingToolNames = new TreeSet<>(getSecretRestoringToolNames());

        for (Path sourcePath : getSourcePaths()) {
            String source = Files.readString(sourcePath);

            if (source.contains("ToolCallback") || source.contains("@Tool(")) {
                missingToolNames.removeIf(
                    toolName -> source.contains("\"" + toolName + "\"") || source.contains(" " + toolName + "("));
            }
        }

        assertThat(missingToolNames)
            .as("A renamed tool must be renamed in the list of tools that get hidden secrets back.")
            .isEmpty();
    }

    @SuppressWarnings("unchecked")
    private static Set<String> getSecretRestoringToolNames() throws ReflectiveOperationException {
        Class<?> providerClass = Class.forName(PROVIDER_CLASS_NAME);

        Field field = providerClass.getDeclaredField("DEFINITION_WRITING_TOOL_NAMES");

        field.setAccessible(true);

        return (Set<String>) field.get(null);
    }

    private static List<Path> getSourcePaths() throws IOException {
        Path serverPath = Path.of("")
            .toAbsolutePath();

        while (!Files.exists(serverPath.resolve("settings.gradle.kts"))) {
            serverPath = Objects.requireNonNull(serverPath.getParent());
        }

        try (Stream<Path> stream = Files.walk(serverPath.resolve("server"))) {
            return stream
                .filter(path -> {
                    String pathString = path.toString();

                    return pathString.endsWith(".java") && pathString.contains("/src/main/java/") &&
                        !pathString.contains("/build/") && !pathString.endsWith("WorkspaceGuardrailsProviderImpl.java");
                })
                .toList();
        }
    }
}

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

package com.bytechef.cli.core.skeleton;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bytechef.cli.core.error.CliException;
import com.bytechef.cli.core.skeleton.Skeleton.Language;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class SkeletonTest {

    @TempDir
    Path tempDir;

    @ParameterizedTest
    @CsvSource({
        "false, false, false", "true, true, false", "true, false, true", "false, true, true", "true, true, true"
    })
    void testLanguageRequiresExactlyOneFlag(boolean java, boolean javascript, boolean python) {
        CliException cliException = assertThrows(
            CliException.class, () -> Skeleton.language(java, javascript, python));

        assertEquals(1, cliException.exitCode());
        assertEquals("Pass exactly one of --java, --js or --python.", cliException.getMessage());
    }

    @Test
    void testLanguagePicksTheOneFlag() {
        assertEquals(Language.JAVA, Skeleton.language(true, false, false));
        assertEquals(Language.JAVASCRIPT, Skeleton.language(false, true, false));
        assertEquals(Language.PYTHON, Skeleton.language(false, false, true));
    }

    @Test
    void testToCamelCaseJoinsTheDashedParts() {
        assertEquals("myComponent", Skeleton.toCamelCase("my-component"));
        assertEquals("myComponent", Skeleton.toCamelCase("MyComponent"));
        assertEquals("a1B2", Skeleton.toCamelCase("a1-b2"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "1component", "my_component", "my component", "-component", "component-", "my--component"
    })
    void testToCamelCaseRejectsANameThatIsNoComponentName(String name) {
        CliException cliException = assertThrows(CliException.class, () -> Skeleton.toCamelCase(name));

        assertEquals(1, cliException.exitCode());
    }

    @Test
    void testToCamelCaseRejectsANameOverTheLimit() {
        assertThrows(CliException.class, () -> Skeleton.toCamelCase("a".repeat(129)));
    }

    @Test
    void testToPackageNameDefaultsOutsideByteChef() {
        assertEquals("com.example.mycomponent", Skeleton.toPackageName(null, "myComponent"));
        assertEquals("org.acme.tasks", Skeleton.toPackageName("org.acme.tasks", "myComponent"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "com.bytechef", "com.bytechef.component", "com.example.class", "com..example"
    })
    void testToPackageNameRejectsByteChefAndInvalidPackages(String basePackageName) {
        CliException cliException = assertThrows(
            CliException.class, () -> Skeleton.toPackageName(basePackageName, "myComponent"));

        assertEquals(1, cliException.exitCode());
    }

    @Test
    void testWriteRefusesAnExistingTargetAndWritesNothing() throws IOException {
        Path existingDirectory = Files.createDirectories(tempDir.resolve("my-project"));

        Files.writeString(existingDirectory.resolve("keep.txt"), "mine");

        CliException cliException = assertThrows(
            CliException.class,
            () -> Skeleton.write(
                tempDir.toString(), Map.of(Skeleton.FILE_NAME, "my-project"), Skeleton.javaProjectFiles(List.of())));

        assertEquals(1, cliException.exitCode());
        String message = cliException.getMessage();

        assertTrue(message.contains("already exists"), message);
        assertEquals(List.of(existingDirectory.resolve("keep.txt")), listFiles(tempDir));
    }

    private static List<Path> listFiles(Path directory) throws IOException {
        try (Stream<Path> paths = Files.walk(directory)) {
            return paths.filter(Files::isRegularFile)
                .toList();
        }
    }
}

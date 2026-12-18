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

package com.bytechef.cli.command.embedded;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bytechef.cli.CliApplication;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class EmbeddedInitCommandTest {

    @TempDir
    Path tempDir;

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "embedded code-workflow init | js | my-name.js | name: \"my-name\"",
        "embedded code-workflow init | python | my-name.py | name=\"my-name\"",
        "embedded code-workflow init | java | my-name/src/main/java/com/example/myname/MyNameProjectHandler.java | project(\"my-name\")",
        "embedded integration init | js | my-name.js | componentName: \"myName\"",
        "embedded integration init | python | my-name.py | componentName=\"myName\"",
        "embedded integration init | java | my-name/src/main/java/com/example/myname/MyNameIntegrationHandler.java | integration(\"myName\", 1)"
    })
    void testEachLanguageWritesItsSkeletonAndPrintsThePaths(
        String command, String language, String expectedFile, String expectedContent) throws IOException {

        CapturedRun capturedRun = init(command, "--name", "my-name", "--" + language);

        Path file = tempDir.resolve(expectedFile);
        String output = capturedRun.output();

        assertEquals(0, capturedRun.exitCode(), output);
        assertTrue(output.contains(file.toString()), output);

        String content = Files.readString(file);

        assertTrue(content.contains(expectedContent), content);
        assertFalse(content.contains("__NAME__") || content.contains("__VERSION__"), content);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "embedded code-workflow init", "embedded integration init"
    })
    void testWithoutALanguageOrWithTwoItFails(String command) {
        assertFailure(init(command, "--name", "my-name"), "Pass exactly one of --java, --js or --python.");
        assertFailure(init(command, "--name", "my-name", "--java", "--js"),
            "Pass exactly one of --java, --js or --python.");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "embedded code-workflow init", "embedded integration init"
    })
    void testAnExistingTargetIsLeftAlone(String command) throws IOException {
        Path file = Files.writeString(tempDir.resolve("my-name.py"), "mine");

        assertFailure(init(command, "--name", "my-name", "--python"), "already exists");
        assertEquals("mine", Files.readString(file));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "embedded code-workflow init", "embedded integration init"
    })
    void testANameThatIsNoComponentNameFails(String command) {
        assertFailure(init(command, "--name", "my_name", "--js"),
            "must become a letter followed by letters and digits");
    }

    private static void assertFailure(CapturedRun capturedRun, String expectedMessage) {
        String output = capturedRun.output();

        assertEquals(1, capturedRun.exitCode(), output);
        assertTrue(output.contains(expectedMessage), output);
    }

    private CapturedRun init(String command, String... options) {
        Path outputPath = tempDir.toAbsolutePath();

        List<String> arguments = new ArrayList<>(List.of(command.split(" ")));

        arguments.addAll(List.of("--output-path", outputPath.toString()));
        arguments.addAll(List.of(options));

        PrintStream originalOut = System.out;
        PrintStream originalErr = System.err;

        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();

        PrintStream capturingPrintStream = new PrintStream(byteArrayOutputStream, true, StandardCharsets.UTF_8);

        System.setOut(capturingPrintStream);
        System.setErr(capturingPrintStream);

        try {
            int exitCode = CliApplication.execute(arguments.toArray(String[]::new));

            return new CapturedRun(exitCode, byteArrayOutputStream.toString(StandardCharsets.UTF_8));
        } finally {
            System.setOut(originalOut);
            System.setErr(originalErr);
        }
    }

    private record CapturedRun(int exitCode, String output) {
    }
}

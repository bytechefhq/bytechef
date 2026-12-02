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

package com.bytechef.cli;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.shell.core.command.CommandOption;
import org.springframework.shell.core.command.CommandRegistry;
import org.springframework.shell.core.command.DefaultCommandParser;
import org.springframework.shell.core.command.ParsedInput;

/**
 * @author Ivica Cardic
 */
class CliApplicationExitCodeTest {

    private static final String SECRET = "secret-value-never-printed";

    @Test
    void testUnknownCommandReturnsNonZero() {
        int code = CliApplication.execute("definitely-not-a-command");

        assertEquals(1, code);
    }

    @Test
    void testNoArgsReturnsZero() {
        int code = CliApplication.execute();

        assertEquals(0, code);
    }

    @Test
    void testValuesWithWhitespaceSurviveTheShellParser() {
        ParsedInput parsedInput = parse(
            "app", "--name", "Airtable Dashboard", "--description=Records from a table", "--empty", "",
            "--quote", "say \"hi\" now", "--path", "C:\\My Files", "--offset", "-5 days");

        assertEquals("Airtable Dashboard", getOptionValue(parsedInput, "name"));
        assertEquals("Records from a table", getOptionValue(parsedInput, "description"));
        assertEquals("", getOptionValue(parsedInput, "empty"));
        assertEquals("say \"hi\" now", getOptionValue(parsedInput, "quote"));
        assertEquals("C:\\My Files", getOptionValue(parsedInput, "path"));
        assertEquals("-5 days", getOptionValue(parsedInput, "offset"));
    }

    @Test
    void testValuesWithoutWhitespaceAreLeftAsTheyAre() {
        assertArrayEquals(
            new String[] {
                "app", "--name", "dashboard", "--setting=key=value", "-x"
            },
            CliApplication.quoteArguments("app", "--name", "dashboard", "--setting=key=value", "-x"));
    }

    @Test
    void testVersionFlagPrintsTheProjectVersion() throws IOException {
        Properties buildInfo = PropertiesLoaderUtils.loadAllProperties("META-INF/build-info.properties");
        String projectVersion = buildInfo.getProperty("build.version");

        CapturedRun capturedRun = run("--version");

        assertEquals(0, capturedRun.exitCode());
        assertTrue(projectVersion != null && !projectVersion.isBlank(), "build-info.properties has no build.version");
        assertEquals("Version: " + projectVersion, capturedRun.output()
            .strip());
    }

    @Test
    void testUnknownOptionExitsOneWithoutEchoingToken() {
        CapturedRun capturedRun = run(
            "automation", "workflow", "apply", "some-dir", "--token", SECRET, "--no-such-option");

        assertEquals(1, capturedRun.exitCode());
        assertTrue(capturedRun.output()
            .contains("--no-such-option"), capturedRun.output());
        assertFalse(capturedRun.output()
            .contains(SECRET), capturedRun.output());
    }

    @Test
    void testUnknownOptionWithEqualsFormDoesNotEchoToken() {
        CapturedRun capturedRun = run(
            "automation", "workflow", "apply", "some-dir", "--token=" + SECRET, "--no-such-option");

        assertEquals(1, capturedRun.exitCode());
        assertFalse(capturedRun.output()
            .contains(SECRET), capturedRun.output());
    }

    @Test
    void testMissingOptionValueExitsOneWithoutEchoingToken() {
        CapturedRun capturedRun = run("automation", "workflow", "apply", "some-dir", "--token", SECRET, "--url");

        assertEquals(1, capturedRun.exitCode());
        assertFalse(capturedRun.output()
            .contains(SECRET), capturedRun.output());
    }

    @Test
    void testUnknownCommandExitsOne() {
        CapturedRun capturedRun = run("no-such-command", "--token", SECRET);

        assertEquals(1, capturedRun.exitCode());
        assertFalse(capturedRun.output()
            .contains(SECRET), capturedRun.output());
    }

    @Test
    void testParsedCommandKeepsItsExitCode() {
        CapturedRun capturedRun = run("automation", "workflow", "apply", "no-such-directory-anywhere");

        assertEquals(4, capturedRun.exitCode());
        assertFalse(capturedRun.output()
            .isBlank());
    }

    private static CapturedRun run(String... arguments) {
        PrintStream originalOut = System.out;
        PrintStream originalErr = System.err;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        PrintStream capturingStream = new PrintStream(captured, true, StandardCharsets.UTF_8);

        System.setOut(capturingStream);
        System.setErr(capturingStream);

        try {
            int exitCode = CliApplication.execute(arguments);

            capturingStream.flush();

            return new CapturedRun(exitCode, captured.toString(StandardCharsets.UTF_8));
        } finally {
            System.setOut(originalOut);
            System.setErr(originalErr);
        }
    }

    private record CapturedRun(int exitCode, String output) {
    }

    private static String getOptionValue(ParsedInput parsedInput, String longName) {
        List<CommandOption> options = parsedInput.options();

        return options.stream()
            .filter(option -> longName.equals(option.longName()))
            .map(CommandOption::value)
            .findFirst()
            .orElseThrow();
    }

    private static ParsedInput parse(String... arguments) {
        DefaultCommandParser commandParser = new DefaultCommandParser(new CommandRegistry());

        return commandParser.parse(String.join(" ", CliApplication.quoteArguments(arguments)));
    }
}

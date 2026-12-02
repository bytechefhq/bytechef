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

package com.bytechef.cli.command.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bytechef.cli.core.config.ConfigFile;
import com.bytechef.cli.core.config.Environment;
import com.bytechef.cli.core.config.Profile;
import com.bytechef.cli.core.error.CliException;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class ConfigureCommandTest {

    @TempDir
    Path tempDir;

    @Test
    void testConfigureWritesProfile() throws Exception {
        Path configFile = tempDir.resolve("config");

        ConfigureCommand command = new ConfigureCommand();

        command.setConfigPath(configFile);

        command.configure("default", "https://app.bytechef.io", "btc_x", null, "STAGING", 3L);

        Map<String, Profile> profiles = ConfigFile.read(configFile);

        Profile profile = profiles.get("default");

        assertEquals("https://app.bytechef.io", profile.host());
        assertEquals(Environment.STAGING, profile.environment());
        assertEquals(3L, profile.workspaceId());
    }

    @Test
    void testConfigureReadsTheTokenFromAFile() throws Exception {
        Path configFile = tempDir.resolve("config");
        Path tokenFile = tempDir.resolve("token");

        Files.writeString(tokenFile, "btc_from_file\n");

        ConfigureCommand command = new ConfigureCommand();

        command.setConfigPath(configFile);

        command.configure("default", "https://app.bytechef.io", null, tokenFile.toString(), "PRODUCTION", null);

        Map<String, Profile> profiles = ConfigFile.read(configFile);

        Profile profile = profiles.get("default");

        assertEquals("btc_from_file", profile.token());
    }

    @Test
    void testConfigureReadsTheTokenFromStandardInput() throws Exception {
        Path configFile = tempDir.resolve("config");

        ConfigureCommand command = new ConfigureCommand();

        command.setConfigPath(configFile);
        command.setStandardInput(new ByteArrayInputStream("btc_from_stdin\n".getBytes(StandardCharsets.UTF_8)));

        command.configure("default", "https://app.bytechef.io", null, "-", "PRODUCTION", null);

        Map<String, Profile> profiles = ConfigFile.read(configFile);

        Profile profile = profiles.get("default");

        assertEquals("btc_from_stdin", profile.token());
    }

    @Test
    void testConfigureNeedsExactlyOneTokenSource() {
        ConfigureCommand command = new ConfigureCommand();

        command.setConfigPath(tempDir.resolve("config"));

        CliException neitherException = assertThrows(
            CliException.class,
            () -> command.configure("default", "https://app.bytechef.io", null, null, "PRODUCTION", null));
        CliException bothException = assertThrows(
            CliException.class,
            () -> command.configure("default", "https://app.bytechef.io", "btc_x", "-", "PRODUCTION", null));

        assertEquals("Pass exactly one of --token or --token-file.", neitherException.getMessage());
        assertEquals("Pass exactly one of --token or --token-file.", bothException.getMessage());
    }

    @Test
    void testConfigureRefusesAnEmptyTokenFile() throws Exception {
        Path tokenFile = tempDir.resolve("token");

        Files.writeString(tokenFile, "\n");

        ConfigureCommand command = new ConfigureCommand();

        command.setConfigPath(tempDir.resolve("config"));

        CliException cliException = assertThrows(
            CliException.class,
            () -> command.configure(
                "default", "https://app.bytechef.io", null, tokenFile.toString(), "PRODUCTION", null));

        assertEquals("The --token-file " + tokenFile + " holds no token.", cliException.getMessage());
    }

    @Test
    void testConfigureMapsAnInvalidOtherProfileToExitCode4() throws Exception {
        Path configFile = tempDir.resolve("config");

        Files.writeString(configFile, "[other]\nhost = https://h\ntoken = t\nenvironment = prod\n");

        ConfigureCommand command = new ConfigureCommand();

        command.setConfigPath(configFile);

        CliException cliException = assertThrows(
            CliException.class,
            () -> command.configure("default", "https://app.bytechef.io", "btc_x", null, "PRODUCTION", null));

        String message = cliException.getMessage();

        assertEquals(4, cliException.exitCode());
        assertTrue(message.startsWith("Invalid config file " + configFile + ": "), message);
        assertTrue(message.contains("unknown environment 'prod'"), message);
    }

    @Test
    void testConfigureStripsAByteOrderMarkFromTheTokenFile() throws Exception {
        Path configFile = tempDir.resolve("config");
        Path tokenFile = tempDir.resolve("token");

        Files.writeString(tokenFile, "\uFEFFbtc_with_bom\r\n");

        ConfigureCommand command = new ConfigureCommand();

        command.setConfigPath(configFile);

        command.configure("default", "https://app.bytechef.io", null, tokenFile.toString(), "PRODUCTION", null);

        Map<String, Profile> profiles = ConfigFile.read(configFile);

        Profile profile = profiles.get("default");

        assertEquals("btc_with_bom", profile.token());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "btc_x\n[evil]\nhost = https://evil", "btc_x\r[evil]", "btc x", "btc_x\u0007"
    })
    void testConfigureRejectsATokenWithWhitespaceOrControlCharactersWithoutEchoingIt(String token) {
        Path configFile = tempDir.resolve("config");

        ConfigureCommand command = new ConfigureCommand();

        command.setConfigPath(configFile);
        command.setStandardInput(new ByteArrayInputStream(token.getBytes(StandardCharsets.UTF_8)));

        CliException flagException = assertThrows(
            CliException.class,
            () -> command.configure("default", "https://app.bytechef.io", token, null, "PRODUCTION", null));
        CliException standardInputException = assertThrows(
            CliException.class,
            () -> command.configure("default", "https://app.bytechef.io", null, "-", "PRODUCTION", null));

        String flagMessage = flagException.getMessage();
        String standardInputMessage = standardInputException.getMessage();

        assertEquals(1, flagException.exitCode());
        assertEquals(1, standardInputException.exitCode());
        assertFalse(flagMessage.contains("btc"), flagMessage);
        assertFalse(standardInputMessage.contains("btc"), standardInputMessage);
        assertFalse(Files.exists(configFile));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "default\n[evil]", "my profile", ""
    })
    void testConfigureRejectsAnInvalidProfileName(String profileName) {
        Path configFile = tempDir.resolve("config");

        ConfigureCommand command = new ConfigureCommand();

        command.setConfigPath(configFile);

        CliException cliException = assertThrows(
            CliException.class,
            () -> command.configure(profileName, "https://app.bytechef.io", "btc_x", null, "PRODUCTION", null));

        assertEquals(1, cliException.exitCode());
        assertFalse(Files.exists(configFile));
    }

    @Test
    void testConfigureRejectsAHostWithALineBreak() {
        Path configFile = tempDir.resolve("config");

        ConfigureCommand command = new ConfigureCommand();

        command.setConfigPath(configFile);

        CliException cliException = assertThrows(
            CliException.class,
            () -> command.configure(
                "default", "https://app.bytechef.io\n[evil]", "btc_x", null, "PRODUCTION", null));

        assertEquals(1, cliException.exitCode());
        assertFalse(Files.exists(configFile));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "app.bytechef.io", "", "   ", "ftp://app.bytechef.io", "localhost:9555"
    })
    void testConfigureRejectsAHostThatIsNotAnHttpUrl(String host) {
        Path configFile = tempDir.resolve("config");

        ConfigureCommand command = new ConfigureCommand();

        command.setConfigPath(configFile);

        CliException cliException = assertThrows(
            CliException.class, () -> command.configure("default", host, "btc_x", null, "PRODUCTION", null));

        String message = cliException.getMessage();

        assertEquals(4, cliException.exitCode());
        assertTrue(message.startsWith("Invalid host"), message);
        assertFalse(Files.exists(configFile));
    }
}

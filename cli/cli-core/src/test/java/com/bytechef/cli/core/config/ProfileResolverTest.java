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

package com.bytechef.cli.core.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bytechef.cli.core.error.CliException;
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
class ProfileResolverTest {

    @TempDir
    Path tempDir;

    @Test
    void testFileValuesUsedWhenNoOverrides() throws Exception {
        ProfileResolver resolver = new ProfileResolver(writeDefault(), Map.of());

        CliConfig config = resolver.resolve(new Overrides(null, null, null, null, null));

        assertEquals("https://file-host", config.host());
        assertEquals("file-token", config.token());
        assertEquals(1L, config.workspaceId());
    }

    @Test
    void testEnvOverridesFile() throws Exception {
        ProfileResolver resolver = new ProfileResolver(
            writeDefault(), Map.of("BYTECHEF_HOST", "https://env-host", "BYTECHEF_TOKEN", "env-token"));

        CliConfig config = resolver.resolve(new Overrides(null, null, null, null, null));

        assertEquals("https://env-host", config.host());
        assertEquals("env-token", config.token());
    }

    @Test
    void testFlagOverridesEnvAndFile() throws Exception {
        ProfileResolver resolver = new ProfileResolver(writeDefault(), Map.of("BYTECHEF_HOST", "https://env-host"));

        CliConfig config = resolver.resolve(new Overrides("https://flag-host", null, null, 9L, null));

        assertEquals("https://flag-host", config.host());
        assertEquals(9L, config.workspaceId());
    }

    @Test
    void testMissingTokenThrowsExitCode4() throws Exception {
        ProfileResolver resolver = new ProfileResolver(tempDir.resolve("none"), Map.of());

        CliException exception = assertThrows(
            CliException.class, () -> resolver.resolve(new Overrides("https://h", null, null, null, null)));

        assertEquals(4, exception.exitCode());
    }

    @Test
    void testUnknownProfileThrowsExitCode4InsteadOfFallingBack() throws Exception {
        ProfileResolver resolver = new ProfileResolver(
            writeDefault(), Map.of("BYTECHEF_HOST", "https://env-host", "BYTECHEF_TOKEN", "env-token"));

        CliException exception = assertThrows(
            CliException.class, () -> resolver.resolve(new Overrides(null, null, null, null, "prodution")));

        String message = exception.getMessage();

        assertEquals(4, exception.exitCode());
        assertTrue(message.contains("No profile 'prodution'"), message);
        assertTrue(message.contains("profiles: default"), message);
    }

    @Test
    void testNamedProfileIsUsed() throws Exception {
        Path file = writeDefault();

        ConfigFile.write(file, "staging", new Profile("https://staging-host", "staging-token", null, null));

        ProfileResolver resolver = new ProfileResolver(file, Map.of());

        CliConfig config = resolver.resolve(new Overrides(null, null, null, null, "staging"));

        assertEquals("https://staging-host", config.host());
        assertEquals("staging-token", config.token());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "https://flag-host/", "https://flag-host//", " https://flag-host/ "
    })
    void testTrailingSlashesAreStrippedFromTheHost(String host) throws Exception {
        ProfileResolver resolver = new ProfileResolver(writeDefault(), Map.of());

        CliConfig config = resolver.resolve(new Overrides(host, null, null, null, null));

        assertEquals("https://flag-host", config.host());
    }

    @Test
    void testSlashOnlyHostCountsAsMissing() throws Exception {
        ProfileResolver resolver = new ProfileResolver(tempDir.resolve("none"), Map.of("BYTECHEF_TOKEN", "t"));

        CliException exception = assertThrows(
            CliException.class, () -> resolver.resolve(new Overrides("/", null, null, null, null)));

        assertEquals(4, exception.exitCode());
    }

    @Test
    void testInvalidEnvironmentVariablesThrowExitCode4() throws Exception {
        ProfileResolver environmentResolver = new ProfileResolver(
            writeDefault(), Map.of("BYTECHEF_ENVIRONMENT", "PROD"));
        ProfileResolver workspaceResolver = new ProfileResolver(
            writeDefault(), Map.of("BYTECHEF_WORKSPACE_ID", "one"));

        CliException environmentException = assertThrows(
            CliException.class, () -> environmentResolver.resolve(new Overrides(null, null, null, null, null)));
        CliException workspaceException = assertThrows(
            CliException.class, () -> workspaceResolver.resolve(new Overrides(null, null, null, null, null)));

        String environmentMessage = environmentException.getMessage();

        assertEquals(4, environmentException.exitCode());
        assertTrue(environmentMessage.contains("BYTECHEF_ENVIRONMENT"), environmentMessage);
        assertEquals(4, workspaceException.exitCode());
    }

    @Test
    void testInvalidConfigFileValueThrowsExitCode4() throws Exception {
        Path file = tempDir.resolve("config");

        Files.writeString(file, "[default]\nhost = https://h\ntoken = t\nenvironment = PROD\n");

        ProfileResolver resolver = new ProfileResolver(file, Map.of());

        CliException exception = assertThrows(
            CliException.class, () -> resolver.resolve(new Overrides(null, null, null, null, null)));

        String message = exception.getMessage();

        assertEquals(4, exception.exitCode());
        assertTrue(message.contains("unknown environment 'PROD'"), message);
    }

    @Test
    void testUnknownEnvironmentFlagThrowsExitCode4() {
        CliException exception = assertThrows(CliException.class, () -> Environment.parse("prod", "--environment"));

        assertEquals(4, exception.exitCode());
    }

    @Test
    void testBlankFlagAndEnvironmentValuesCountAsUnset() throws Exception {
        ProfileResolver resolver = new ProfileResolver(
            writeDefault(),
            Map.of("BYTECHEF_HOST", " ", "BYTECHEF_TOKEN", "", "BYTECHEF_ENVIRONMENT", " ", "BYTECHEF_WORKSPACE_ID",
                ""));

        CliConfig config = resolver.resolve(new Overrides("", " ", null, null, null));

        assertEquals("https://file-host", config.host());
        assertEquals("file-token", config.token());
        assertEquals(Environment.PRODUCTION, config.environment());
        assertEquals(1L, config.workspaceId());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "app.bytechef.io", "localhost:8080", "ftp://app.bytechef.io", "https://"
    })
    void testHostThatIsNotAnHttpUrlThrowsExitCode4(String host) throws Exception {
        ProfileResolver resolver = new ProfileResolver(writeDefault(), Map.of());

        CliException exception = assertThrows(
            CliException.class, () -> resolver.resolve(new Overrides(host, null, null, null, null)));

        String message = exception.getMessage();

        assertEquals(4, exception.exitCode());
        assertTrue(message.startsWith("Invalid host"), message);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "http://localhost:9555", "https://app.bytechef.io", "HTTPS://app.bytechef.io/api"
    })
    void testHttpUrlsAreValidHosts(String host) {
        assertTrue(ProfileResolver.isHttpUrl(host), host);
    }

    private Path writeDefault() throws Exception {
        Path file = tempDir.resolve("config");

        ConfigFile.write(file, "default", new Profile("https://file-host", "file-token", Environment.PRODUCTION, 1L));

        return file;
    }
}

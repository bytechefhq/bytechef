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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * @author Ivica Cardic
 */
class ConfigFileTest {

    @TempDir
    Path tempDir;

    @Test
    void testWriteThenReadRoundTrips() throws Exception {
        Path file = tempDir.resolve("config");

        ConfigFile.write(
            file, "default", new Profile("https://app.bytechef.io", "btc_x", Environment.PRODUCTION, 1L));
        ConfigFile.write(
            file, "staging", new Profile("https://staging.bytechef.io", "btc_y", Environment.STAGING, 4L));

        Map<String, Profile> profiles = ConfigFile.read(file);

        assertEquals("https://app.bytechef.io", profiles.get("default")
            .host());
        assertEquals(Environment.STAGING, profiles.get("staging")
            .environment());
        assertEquals(4L, profiles.get("staging")
            .workspaceId());
    }

    @Test
    void testWriteSetsOwnerOnlyPermissions() throws Exception {
        Path file = tempDir.resolve("config");

        ConfigFile.write(
            file, "default", new Profile("https://app.bytechef.io", "btc_x", Environment.PRODUCTION, 1L));

        Set<PosixFilePermission> permissions = Files.getPosixFilePermissions(file);

        assertTrue(permissions.contains(PosixFilePermission.OWNER_READ));
        assertEquals(2, permissions.size(), "only owner read/write expected");
    }

    @Test
    void testWriteReplacesTheFileAndLeavesNoTemporaryFile() throws Exception {
        Path file = tempDir.resolve("config");

        ConfigFile.write(
            file, "default", new Profile("https://app.bytechef.io", "btc_x", Environment.PRODUCTION, 1L));
        ConfigFile.write(
            file, "default", new Profile("https://app.bytechef.io", "btc_z", Environment.PRODUCTION, 1L));

        Map<String, Profile> profiles = ConfigFile.read(file);

        Profile profile = profiles.get("default");

        try (Stream<Path> paths = Files.list(tempDir)) {
            assertEquals(List.of(file), paths.toList());
        }

        assertEquals("btc_z", profile.token());
    }

    @Test
    void testFailedWriteKeepsTheExistingFile() throws Exception {
        Path directory = tempDir.resolve("locked");
        Path file = directory.resolve("config");

        ConfigFile.write(
            file, "default", new Profile("https://app.bytechef.io", "btc_x", Environment.PRODUCTION, 1L));

        String content = Files.readString(file);

        Files.setPosixFilePermissions(directory, EnumSet.of(PosixFilePermission.OWNER_READ,
            PosixFilePermission.OWNER_EXECUTE));

        try {
            assertThrows(
                IOException.class,
                () -> ConfigFile.write(
                    file, "staging", new Profile("https://staging.bytechef.io", "btc_y", Environment.STAGING, 4L)));
        } finally {
            Files.setPosixFilePermissions(directory, EnumSet.allOf(PosixFilePermission.class));
        }

        assertEquals(content, Files.readString(file));
    }

    @Test
    void testReadRejectsAnInvalidWorkspaceId() throws Exception {
        Path file = tempDir.resolve("config");

        Files.writeString(file, "[default]\nhost = https://h\ntoken = t\nworkspace_id = one\n");

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class, () -> ConfigFile.read(file));

        String message = exception.getMessage();

        assertTrue(message.contains("workspace_id 'one'"), message);
    }

    @Test
    void testWriteOmitsTheHostAndTokenOfAProfileThatHasNone() throws Exception {
        Path file = tempDir.resolve("config");

        Files.writeString(file, "[partial]\nenvironment = STAGING\n");

        ConfigFile.write(
            file, "default", new Profile("https://app.bytechef.io", "btc_x", Environment.PRODUCTION, 1L));

        String content = Files.readString(file);
        Map<String, Profile> profiles = ConfigFile.read(file);

        Profile partialProfile = profiles.get("partial");

        assertFalse(content.contains("null"), content);
        assertNull(partialProfile.host());
        assertNull(partialProfile.token());
        assertEquals(Environment.STAGING, partialProfile.environment());
    }

    @Test
    void testWriteRejectsLineBreaksWithoutEchoingTheToken() throws Exception {
        Path file = tempDir.resolve("config");

        IllegalArgumentException tokenException = assertThrows(
            IllegalArgumentException.class,
            () -> ConfigFile.write(
                file, "default",
                new Profile("https://app.bytechef.io", "btc_x\n[evil]\nhost = https://evil", null, null)));
        IllegalArgumentException hostException = assertThrows(
            IllegalArgumentException.class,
            () -> ConfigFile.write(
                file, "default", new Profile("https://app.bytechef.io\r\n[evil]", "btc_x", null, null)));
        IllegalArgumentException profileNameException = assertThrows(
            IllegalArgumentException.class,
            () -> ConfigFile.write(
                file, "default]\n[evil", new Profile("https://app.bytechef.io", "btc_x", null, null)));

        String tokenMessage = tokenException.getMessage();

        assertFalse(tokenMessage.contains("btc_x"), tokenMessage);
        assertEquals("The host contains a control character.", hostException.getMessage());
        assertEquals("The profile name contains a control character.", profileNameException.getMessage());
        assertFalse(Files.exists(file));
    }

    @Test
    void testReadMissingFileReturnsEmpty() throws Exception {
        assertTrue(
            ConfigFile.read(tempDir.resolve("nope"))
                .isEmpty());
    }
}

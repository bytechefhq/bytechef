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

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads and writes the CLI configuration file, an INI-style file with one section per named profile.
 *
 * @author Ivica Cardic
 */
public final class ConfigFile {

    private static final Set<PosixFilePermission> OWNER_ONLY = EnumSet.of(
        PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE);

    private ConfigFile() {
    }

    public static Map<String, Profile> read(Path file) throws IOException {
        Map<String, Profile> profiles = new LinkedHashMap<>();

        if (!Files.exists(file)) {
            return profiles;
        }

        List<String> lines = Files.readAllLines(file);

        String section = null;
        Map<String, String> values = new LinkedHashMap<>();

        for (String rawLine : lines) {
            String line = rawLine.trim();

            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }

            if (line.startsWith("[") && line.endsWith("]")) {
                if (section != null) {
                    profiles.put(section, toProfile(section, values));
                }

                String sectionName = line.substring(1, line.length() - 1);

                section = sectionName.trim();
                values = new LinkedHashMap<>();
            } else {
                int equalsIndex = line.indexOf('=');

                if (equalsIndex > 0 && section != null) {
                    String key = line.substring(0, equalsIndex);
                    String value = line.substring(equalsIndex + 1);

                    values.put(key.trim(), value.trim());
                }
            }
        }

        if (section != null) {
            profiles.put(section, toProfile(section, values));
        }

        return profiles;
    }

    public static void write(Path file, String profileName, Profile profile) throws IOException {
        requireNoControlCharacter(profileName, "profile name");
        requireNoControlCharacter(profile.host(), "host");
        requireNoControlCharacter(profile.token(), "token");

        Path parent = file.getParent();

        if (parent != null) {
            Files.createDirectories(parent);
        }

        Map<String, Profile> profiles = read(file);

        profiles.put(profileName, profile);

        StringBuilder stringBuilder = new StringBuilder();

        for (Map.Entry<String, Profile> entry : profiles.entrySet()) {
            Profile entryProfile = entry.getValue();

            stringBuilder.append('[')
                .append(entry.getKey())
                .append("]\n");

            if (entryProfile.host() != null) {
                stringBuilder.append("host = ")
                    .append(entryProfile.host())
                    .append('\n');
            }

            if (entryProfile.token() != null) {
                stringBuilder.append("token = ")
                    .append(entryProfile.token())
                    .append('\n');
            }

            if (entryProfile.environment() != null) {
                stringBuilder.append("environment = ")
                    .append(entryProfile.environment())
                    .append('\n');
            }

            if (entryProfile.workspaceId() != null) {
                stringBuilder.append("workspace_id = ")
                    .append(entryProfile.workspaceId())
                    .append('\n');
            }

            stringBuilder.append('\n');
        }

        Path absoluteFile = file.toAbsolutePath();
        Path directory = absoluteFile.getParent();

        if (directory == null) {
            throw new IOException("The config file " + file + " has no parent directory.");
        }

        Path temporaryFile = isPosix()
            ? Files.createTempFile(directory, ".config", ".tmp", PosixFilePermissions.asFileAttribute(OWNER_ONLY))
            : Files.createTempFile(directory, ".config", ".tmp");

        try {
            Files.writeString(temporaryFile, stringBuilder.toString());

            replace(temporaryFile, absoluteFile);
        } finally {
            Files.deleteIfExists(temporaryFile);
        }
    }

    private static void requireNoControlCharacter(String value, String name) {
        if (value == null) {
            return;
        }

        for (int index = 0; index < value.length(); index++) {
            if (Character.isISOControl(value.charAt(index))) {
                throw new IllegalArgumentException("The " + name + " contains a control character.");
            }
        }
    }

    private static boolean isPosix() {
        FileSystem fileSystem = FileSystems.getDefault();

        Set<String> fileAttributeViews = fileSystem.supportedFileAttributeViews();

        return fileAttributeViews.contains("posix");
    }

    private static void replace(Path sourceFile, Path targetFile) throws IOException {
        try {
            Files.move(sourceFile, targetFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(sourceFile, targetFile, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static Profile toProfile(String section, Map<String, String> values) {
        String workspaceId = values.get("workspace_id");
        String environment = values.get("environment");

        return new Profile(
            values.get("host"),
            values.get("token"),
            environment == null ? null : toEnvironment(section, environment),
            workspaceId == null ? null : toWorkspaceId(section, workspaceId));
    }

    private static Environment toEnvironment(String section, String environment) {
        try {
            return Environment.valueOf(environment);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(
                "profile '" + section + "' has the unknown environment '" + environment
                    + "'. Use DEVELOPMENT, STAGING or PRODUCTION.",
                exception);
        }
    }

    private static Long toWorkspaceId(String section, String workspaceId) {
        try {
            return Long.valueOf(workspaceId);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(
                "profile '" + section + "' has the workspace_id '" + workspaceId + "', which is not a number.",
                exception);
        }
    }
}

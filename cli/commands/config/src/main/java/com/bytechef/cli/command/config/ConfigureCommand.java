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

import com.bytechef.cli.core.config.ConfigFile;
import com.bytechef.cli.core.config.Environment;
import com.bytechef.cli.core.config.Profile;
import com.bytechef.cli.core.config.ProfileResolver;
import com.bytechef.cli.core.error.CliException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.shell.core.command.annotation.Option;

/**
 * @author Ivica Cardic
 */
@org.springframework.stereotype.Component
public class ConfigureCommand {

    private static final String BYTE_ORDER_MARK = "\uFEFF";
    private static final String STANDARD_INPUT = "-";

    private Path configPath = Path.of(System.getProperty("user.home"), ".bytechef", "config");
    private InputStream standardInput = System.in;

    @Command(name = "configure", description = "Store host, token and environment in a named profile.")
    public void configure(
        @Option(longName = "profile", description = "profile name", defaultValue = "default") String profile,
        @Option(longName = "host", description = "ByteChef host URL", required = true) String host,
        @Option(longName = "token", description = "public API token") String token,
        @Option(
            longName = "token-file",
            description = "file holding the public API token, or - to read it from standard input") String tokenFile,
        @Option(
            longName = "environment", description = "DEVELOPMENT, STAGING or PRODUCTION",
            defaultValue = "PRODUCTION") String environment,
        @Option(longName = "workspace-id", description = "default workspace id") Long workspaceId) {

        validateProfileName(profile);

        String normalizedHost = validateHost(host);
        String resolvedToken = resolveToken(token, tokenFile);
        Environment parsedEnvironment = Environment.parse(environment, "--environment");

        readExistingProfiles();

        try {
            ConfigFile.write(
                configPath, profile, new Profile(normalizedHost, resolvedToken, parsedEnvironment, workspaceId));
        } catch (IOException ioException) {
            throw new CliException(1, "Failed to write config: " + ioException.getMessage());
        }

        System.out.println("Saved profile '" + profile + "'.");
    }

    private void readExistingProfiles() {
        try {
            ConfigFile.read(configPath);
        } catch (IOException ioException) {
            throw new CliException(4, "Cannot read config file " + configPath + ": " + ioException.getMessage());
        } catch (IllegalArgumentException illegalArgumentException) {
            throw new CliException(
                4, "Invalid config file " + configPath + ": " + illegalArgumentException.getMessage());
        }
    }

    private static void validateProfileName(String profile) {
        if (profile == null || profile.isEmpty() || containsWhitespaceOrControlCharacter(profile)) {
            throw new CliException(1, "The --profile must be a single word without whitespace or control characters.");
        }
    }

    private static String validateHost(String host) {
        String normalizedHost = ProfileResolver.normalizeHost(host);

        if (containsWhitespaceOrControlCharacter(normalizedHost)) {
            throw new CliException(1, "The --host must not contain whitespace or control characters.");
        }

        if (!ProfileResolver.isHttpUrl(normalizedHost)) {
            throw new CliException(4, ProfileResolver.invalidHostMessage(normalizedHost));
        }

        return normalizedHost;
    }

    private static String validateToken(String token, String source) {
        if (token.isEmpty()) {
            throw new CliException(1, "The " + source + " holds no token.");
        }

        if (containsWhitespaceOrControlCharacter(token)) {
            throw new CliException(1,
                "The token from " + source + " must not contain whitespace or control characters.");
        }

        return token;
    }

    private static boolean containsWhitespaceOrControlCharacter(String value) {
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);

            if (Character.isWhitespace(character) || Character.isISOControl(character)
                || Character.isSpaceChar(character)) {

                return true;
            }
        }

        return false;
    }

    @SuppressFBWarnings(
        value = "PATH_TRAVERSAL_IN", justification = "The token file path is supplied by the CLI user on purpose.")
    private String resolveToken(String token, String tokenFile) {
        if ((token == null) == (tokenFile == null)) {
            throw new CliException(1, "Pass exactly one of --token or --token-file.");
        }

        if (token != null) {
            return validateToken(token.strip(), "--token");
        }

        String fileContent;

        try {
            fileContent = STANDARD_INPUT.equals(tokenFile)
                ? new String(standardInput.readAllBytes(), StandardCharsets.UTF_8)
                : Files.readString(Path.of(tokenFile));
        } catch (IOException exception) {
            throw new CliException(1, "Could not read the --token-file " + tokenFile + ".");
        }

        String fileToken = fileContent.startsWith(BYTE_ORDER_MARK) ? fileContent.substring(1) : fileContent;

        return validateToken(fileToken.strip(), "--token-file " + tokenFile);
    }

    void setConfigPath(Path configPath) {
        this.configPath = configPath;
    }

    void setStandardInput(InputStream standardInput) {
        this.standardInput = standardInput;
    }
}

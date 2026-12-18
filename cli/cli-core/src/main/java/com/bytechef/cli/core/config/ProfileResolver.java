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

import com.bytechef.cli.core.error.CliException;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;

/**
 * Resolves the effective {@link CliConfig} from, in decreasing precedence, per-command flags, environment variables,
 * and the selected profile in the config file.
 *
 * @author Ivica Cardic
 */
public class ProfileResolver {

    private static final String DEFAULT_PROFILE = "default";

    private final Path configFile;
    private final Map<String, String> environmentVariables;

    public ProfileResolver(Path configFile, Map<String, String> environmentVariables) {
        this.configFile = configFile;
        this.environmentVariables = Map.copyOf(environmentVariables);
    }

    public CliConfig resolve(Overrides overrides) {
        Profile profile = readProfile(overrides.profileName());

        String host = normalizeHost(
            pick(
                overrides.host(), environmentVariables.get("BYTECHEF_HOST"),
                profile == null ? null : profile.host()));
        String token = pick(
            overrides.token(), environmentVariables.get("BYTECHEF_TOKEN"), profile == null ? null : profile.token());

        Environment environment = resolveEnvironment(overrides, profile);
        Long workspaceId = resolveWorkspaceId(overrides, profile);

        if (host.isEmpty()) {
            throw new CliException(4, "No host configured. Run 'bytechef configure' or pass --host.");
        }

        if (!isHttpUrl(host)) {
            throw new CliException(4, invalidHostMessage(host));
        }

        if (token == null || token.isBlank()) {
            throw new CliException(4, "No token configured. Run 'bytechef configure' or pass --token.");
        }

        return new CliConfig(host, token, environment, workspaceId);
    }

    private Environment resolveEnvironment(Overrides overrides, Profile profile) {
        if (overrides.environment() != null) {
            return overrides.environment();
        }

        Environment variableEnvironment = Environment.parse(
            environmentVariables.get("BYTECHEF_ENVIRONMENT"), "BYTECHEF_ENVIRONMENT");

        if (variableEnvironment != null) {
            return variableEnvironment;
        }

        if (profile == null || profile.environment() == null) {
            return Environment.PRODUCTION;
        }

        return profile.environment();
    }

    private Long resolveWorkspaceId(Overrides overrides, Profile profile) {
        if (overrides.workspaceId() != null) {
            return overrides.workspaceId();
        }

        String workspaceId = environmentVariables.get("BYTECHEF_WORKSPACE_ID");

        if (workspaceId != null && !workspaceId.isBlank()) {
            try {
                return Long.valueOf(workspaceId.strip());
            } catch (NumberFormatException exception) {
                throw new CliException(4, "BYTECHEF_WORKSPACE_ID '" + workspaceId + "' is not a workspace id.");
            }
        }

        return profile == null ? null : profile.workspaceId();
    }

    public static boolean isHttpUrl(String host) {
        URI uri;

        try {
            uri = new URI(host);
        } catch (URISyntaxException uriSyntaxException) {
            return false;
        }

        String scheme = uri.getScheme();

        if (scheme == null || uri.getHost() == null) {
            return false;
        }

        String lowerCaseScheme = scheme.toLowerCase(Locale.ROOT);

        return lowerCaseScheme.equals("http") || lowerCaseScheme.equals("https");
    }

    public static String invalidHostMessage(String host) {
        return "Invalid host '" + host + "'. Use an absolute http or https URL, for example https://app.bytechef.io.";
    }

    public static String normalizeHost(String host) {
        String normalizedHost = host == null ? "" : host.strip();

        while (normalizedHost.endsWith("/")) {
            normalizedHost = normalizedHost.substring(0, normalizedHost.length() - 1);
        }

        return normalizedHost;
    }

    private Profile readProfile(String profileName) {
        Map<String, Profile> profiles;

        try {
            profiles = ConfigFile.read(configFile);
        } catch (IOException exception) {
            throw new CliException(4, "Cannot read config file " + configFile + ": " + exception.getMessage());
        } catch (IllegalArgumentException exception) {
            throw new CliException(4, "Invalid config file " + configFile + ": " + exception.getMessage());
        }

        if (profileName == null) {
            return profiles.get(DEFAULT_PROFILE);
        }

        Profile profile = profiles.get(profileName);

        if (profile == null) {
            String knownProfiles = profiles.isEmpty() ? "none" : String.join(", ", profiles.keySet());

            throw new CliException(
                4, "No profile '" + profileName + "' in " + configFile + " (profiles: " + knownProfiles
                    + "). Run 'bytechef configure --profile " + profileName + "' to add it.");
        }

        return profile;
    }

    private static String pick(String flagValue, String environmentValue, String fileValue) {
        if (flagValue != null && !flagValue.isBlank()) {
            return flagValue;
        }

        if (environmentValue != null && !environmentValue.isBlank()) {
            return environmentValue;
        }

        return fileValue;
    }
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud;

import com.bytechef.platform.component.ComponentConnection;
import com.google.auth.oauth2.ServiceAccountCredentials;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 * @version ee
 */
public record GoogleCloudConnectionSettings(String serviceAccountKey, @Nullable String configuredProjectId) {

    static final String PROJECT_ID = "projectId";
    static final String SERVICE_ACCOUNT_KEY = "serviceAccountKey";

    private static final Pattern PROJECT_ID_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9.:-]{4,61}[a-z0-9]$");

    public static GoogleCloudConnectionSettings of(ComponentConnection connection) {
        Map<String, ?> parameters = connection.getParameters();

        String serviceAccountKey = text(parameters, SERVICE_ACCOUNT_KEY);

        return new GoogleCloudConnectionSettings(
            serviceAccountKey == null ? "" : serviceAccountKey, text(parameters, PROJECT_ID));
    }

    public ServiceAccountCredentials credentials() {
        if (serviceAccountKey.isEmpty()) {
            throw new IllegalArgumentException("The googleCloud connection needs a service account key");
        }

        try {
            return ServiceAccountCredentials.fromStream(
                new ByteArrayInputStream(serviceAccountKey.getBytes(StandardCharsets.UTF_8)));
        } catch (IOException | RuntimeException exception) {
            // The cause can quote the key it could not read, so it is left out.
            throw new IllegalArgumentException(
                "The googleCloud connection's service account key is not the JSON key file of a service account");
        }
    }

    public String projectId() {
        String projectId = configuredProjectId;

        if (projectId == null) {
            projectId = credentials().getProjectId();
        }

        if (projectId == null || !PROJECT_ID_PATTERN.matcher(projectId)
            .matches()) {

            throw new IllegalArgumentException("The googleCloud connection needs a valid project ID");
        }

        return projectId;
    }

    public void validate() {
        credentials();
        projectId();
    }

    @Override
    public String toString() {
        return "GoogleCloudConnectionSettings[serviceAccountKey=***, configuredProjectId=%s]".formatted(
            configuredProjectId);
    }

    @Nullable
    private static String text(Map<String, ?> parameters, String name) {
        Object value = parameters.get(name);

        if (value == null) {
            return null;
        }

        String trimmed = value.toString()
            .trim();

        return trimmed.isEmpty() ? null : trimmed;
    }
}

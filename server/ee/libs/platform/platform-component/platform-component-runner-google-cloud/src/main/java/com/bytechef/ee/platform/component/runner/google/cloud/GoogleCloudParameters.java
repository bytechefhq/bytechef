/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.google.cloud;

import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.ENTRYPOINT;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.IMAGE;

import com.bytechef.component.definition.ComponentDsl.ModifiableValueProperty;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.component.runner.remote.DefaultImages;
import java.time.Duration;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * The task properties every Google Cloud runner has.
 *
 * @author Ivica Cardic
 * @version ee
 */
public final class GoogleCloudParameters {

    public static final String BUCKET = "bucket";
    public static final String COMPLETION_CHECK_INTERVAL = "completionCheckInterval";
    public static final String NETWORK = "network";
    public static final String REGION = "region";
    public static final String SERVICE_ACCOUNT = "serviceAccount";
    public static final String SUBNETWORK = "subnetwork";

    private static final Pattern BUCKET_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9._-]{1,220}[a-z0-9]$");
    private static final Duration DEFAULT_COMPLETION_CHECK_INTERVAL = Duration.ofSeconds(5);
    private static final Pattern REGION_PATTERN = Pattern.compile("^[a-z]{1,40}-[a-z-]{1,40}[0-9]{1,3}$");

    private GoogleCloudParameters() {
    }

    public static String bucket(String type, Parameters parameters) {
        String bucket = text(parameters, BUCKET);

        if (bucket == null || !BUCKET_PATTERN.matcher(bucket)
            .matches()) {

            throw new IllegalArgumentException(
                "The %s runner's staging bucket '%s' is not a valid Cloud Storage bucket name".formatted(
                    type, bucket == null ? "" : bucket));
        }

        return bucket;
    }

    public static Duration completionCheckInterval(String type, Parameters parameters) {
        String value = text(parameters, COMPLETION_CHECK_INTERVAL);

        if (value == null) {
            return DEFAULT_COMPLETION_CHECK_INTERVAL;
        }

        Duration duration;

        try {
            duration = Duration.parse(value);
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException(
                "The %s runner cannot read '%s' as the ISO-8601 duration %s expects".formatted(
                    type, value, COMPLETION_CHECK_INTERVAL),
                exception);
        }

        if (duration.isZero() || duration.isNegative()) {
            throw new IllegalArgumentException(
                "The %s runner's %s must be greater than zero".formatted(type, COMPLETION_CHECK_INTERVAL));
        }

        return duration;
    }

    public static String image(String type, String languageId, Parameters parameters) {
        String image = text(parameters, IMAGE);

        if (image != null) {
            return image;
        }

        return DefaultImages.find(languageId)
            .orElseThrow(() -> new IllegalArgumentException(
                "The %s runner has no default image for language '%s'; name one on the task runner".formatted(
                    type, languageId)));
    }

    /**
     * The region ends up in the host name the credentials are sent to, so nothing but a region's own form passes.
     */
    public static String region(String type, Parameters parameters) {
        String region = text(parameters, REGION);

        if (region == null || !REGION_PATTERN.matcher(region)
            .matches()) {

            throw new IllegalArgumentException(
                "The %s runner needs a Google Cloud region such as europe-west1, not '%s'".formatted(
                    type, region == null ? "" : region));
        }

        return region;
    }

    @Nullable
    public static String text(Parameters parameters, String name) {
        String value = parameters.getString(name);

        if (value == null) {
            return null;
        }

        String trimmed = value.trim();

        return trimmed.isEmpty() ? null : trimmed;
    }

    public static ModifiableValueProperty<?, ?> bucketProperty(String access) {
        return string(BUCKET)
            .label("Staging Bucket")
            .description("The Cloud Storage bucket inputs and outputs are staged in, under bytechef/. " + access)
            .required(true);
    }

    public static ModifiableValueProperty<?, ?> completionCheckIntervalProperty() {
        return string(COMPLETION_CHECK_INTERVAL)
            .label("Completion Check Interval")
            .description("How often the job's state is polled, as an ISO-8601 duration. Defaults to PT5S.")
            .defaultValue("PT5S")
            .required(false);
    }

    public static ModifiableValueProperty<?, ?> entrypointProperty(String imageNeeds) {
        return array(ENTRYPOINT)
            .label("Entrypoint")
            .description(
                "Replaces the interpreter as a list of arguments, such as python3 and -u. The script or commands " +
                    "file is appended as the last argument either way. Defaults to the interpreter for the " +
                    "action's language. " + imageNeeds)
            .items(string())
            .required(false);
    }

    public static ModifiableValueProperty<?, ?> imageProperty(String registries) {
        return string(IMAGE)
            .label("Image")
            .description(
                "The container image the code runs in, as a registry reference such as " +
                    "europe-docker.pkg.dev/acme/tools/python:1.4. It must contain the interpreter for the " +
                    "action's language. Defaults to an image for the language, such as Ubuntu for Bash and shell " +
                    "commands, Node.js for JavaScript and Python for Python." + registries)
            .required(false);
    }

    public static ModifiableValueProperty<?, ?> networkProperty() {
        return string(NETWORK)
            .label("Network")
            .description("The VPC network the job joins, as its name or its projects/.../networks/... path.")
            .required(false);
    }

    public static ModifiableValueProperty<?, ?> regionProperty() {
        return string(REGION)
            .label("Region")
            .description("The Google Cloud region the job runs in, for example europe-west1.")
            .required(true);
    }

    public static ModifiableValueProperty<?, ?> serviceAccountProperty() {
        return string(SERVICE_ACCOUNT)
            .label("Service Account")
            .description(
                "The email of the service account the job runs as, for the code's own Google Cloud calls. " +
                    "Defaults to the project's Compute Engine default service account.")
            .required(false);
    }

    public static ModifiableValueProperty<?, ?> subnetworkProperty() {
        return string(SUBNETWORK)
            .label("Subnetwork")
            .description("The subnetwork the job joins, as its projects/.../regions/.../subnetworks/... path.")
            .required(false);
    }
}

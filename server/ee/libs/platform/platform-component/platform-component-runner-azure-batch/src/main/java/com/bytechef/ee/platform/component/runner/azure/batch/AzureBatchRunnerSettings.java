/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.azure.batch;

import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.ENTRYPOINT;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.IMAGE;

import com.bytechef.component.definition.ComponentDsl.ModifiableValueProperty;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.component.runner.remote.DefaultImages;
import java.time.Duration;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.regex.Pattern;

/**
 * @author Ivica Cardic
 * @version ee
 */
record AzureBatchRunnerSettings(String image, String poolId, String container) {

    static final String COMPLETION_CHECK_INTERVAL = "completionCheckInterval";
    static final String CONTAINER = "container";
    static final String POOL_ID = "poolId";

    private static final Pattern CONTAINER_PATTERN = Pattern.compile("^(?!.*--)[a-z0-9][a-z0-9-]{1,61}[a-z0-9]$");
    private static final Duration DEFAULT_COMPLETION_CHECK_INTERVAL = Duration.ofSeconds(5);
    private static final Pattern POOL_ID_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{1,64}$");

    static AzureBatchRunnerSettings of(String languageId, Parameters parameters) {
        String image = text(parameters, IMAGE);

        if (image.isEmpty()) {
            image = DefaultImages.find(languageId)
                .orElseThrow(() -> new IllegalArgumentException(
                    "The azure-batch runner has no default image for language '%s'; name one on the task runner"
                        .formatted(languageId)));
        }

        String poolId = text(parameters, POOL_ID);

        if (!POOL_ID_PATTERN.matcher(poolId)
            .matches()) {

            throw new IllegalArgumentException("The azure-batch runner needs the ID of a pool");
        }

        return new AzureBatchRunnerSettings(image, poolId, container(parameters));
    }

    static Duration completionCheckInterval(Parameters parameters) {
        String value = text(parameters, COMPLETION_CHECK_INTERVAL);

        if (value.isEmpty()) {
            return DEFAULT_COMPLETION_CHECK_INTERVAL;
        }

        Duration duration;

        try {
            duration = Duration.parse(value);
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException(
                "The azure-batch runner cannot read '%s' as the ISO-8601 duration %s expects".formatted(
                    value, COMPLETION_CHECK_INTERVAL),
                exception);
        }

        if (duration.isZero() || duration.isNegative()) {
            throw new IllegalArgumentException(
                "The azure-batch runner's %s must be greater than zero".formatted(COMPLETION_CHECK_INTERVAL));
        }

        return duration;
    }

    static String container(Parameters parameters) {
        String container = text(parameters, CONTAINER);

        if (!CONTAINER_PATTERN.matcher(container)
            .matches()) {

            throw new IllegalArgumentException(
                "The azure-batch runner's staging container '%s' is not a valid blob container name".formatted(
                    container));
        }

        return container;
    }

    static List<ModifiableValueProperty<?, ?>> properties() {
        return List.of(
            string(IMAGE)
                .label("Image")
                .description(
                    "The container image the code runs in, as a registry reference such as " +
                        "acme.azurecr.io/tools/python:1.4. It must contain the interpreter for the action's " +
                        "language. Defaults to an image for the language, such as Ubuntu for Bash and shell " +
                        "commands, Node.js for JavaScript and Python for Python. A private registry has to be " +
                        "configured on the pool.")
                .required(false),
            array(ENTRYPOINT)
                .label("Entrypoint")
                .description(
                    "Replaces the interpreter as a list of arguments, such as python3 and -u. The script or commands " +
                        "file is appended as the last argument either way. Defaults to the interpreter for the " +
                        "action's language. The image must provide /bin/sh and tar.")
                .items(string())
                .required(false),
            string(POOL_ID)
                .label("Pool ID")
                .description("The ID of a Linux pool that can run containers. Its size decides the CPU and memory.")
                .required(true),
            string(CONTAINER)
                .label("Staging Container")
                .description(
                    "The blob container inputs and outputs are staged in, under bytechef/. The job reaches it only " +
                        "through shared access signatures.")
                .required(true),
            string(COMPLETION_CHECK_INTERVAL)
                .label("Completion Check Interval")
                .description(
                    "How often the job's state and output are polled, as an ISO-8601 duration. Defaults to PT5S.")
                .defaultValue("PT5S")
                .required(false));
    }

    private static String text(Parameters parameters, String name) {
        String value = parameters.getString(name);

        return value == null ? "" : value.trim();
    }
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.vm;

import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.platform.component.runner.TaskRunnerConstants.ENTRYPOINT;

import com.bytechef.component.definition.ComponentDsl.ModifiableValueProperty;
import com.bytechef.component.definition.Parameters;
import java.time.Duration;
import java.time.format.DateTimeParseException;
import org.jspecify.annotations.Nullable;

/**
 * The parameters the virtual machine runners share.
 *
 * @author Ivica Cardic
 * @version ee
 */
public final class VirtualMachineParameters {

    public static final String COMPLETION_CHECK_INTERVAL = "completionCheckInterval";

    public static final String MACHINE_CLEANUP = "machineCleanup";

    private static final Duration DEFAULT_COMPLETION_CHECK_INTERVAL = Duration.ofSeconds(5);

    private VirtualMachineParameters() {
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

    public static MachineCleanup machineCleanup(String type, Parameters parameters) {
        String value = text(parameters, MACHINE_CLEANUP);

        if (value == null) {
            return MachineCleanup.DELETE;
        }

        try {
            return MachineCleanup.valueOf(value);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(
                "The %s runner's %s must be DELETE, STOP or KEEP, not '%s'".formatted(type, MACHINE_CLEANUP, value),
                exception);
        }
    }

    public static String requiredText(String type, Parameters parameters, String name, String label) {
        String value = text(parameters, name);

        if (value == null) {
            throw new IllegalArgumentException("The %s runner needs %s".formatted(type, label));
        }

        return value;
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

    public static ModifiableValueProperty<?, ?> completionCheckIntervalProperty() {
        return string(COMPLETION_CHECK_INTERVAL)
            .label("Completion Check Interval")
            .description("How often the task's state is polled, as an ISO-8601 duration. Defaults to PT5S.")
            .defaultValue("PT5S")
            .required(false);
    }

    public static ModifiableValueProperty<?, ?> machineCleanupProperty() {
        return string(MACHINE_CLEANUP)
            .label("After the Task")
            .description(
                "What happens to a machine the runner created once its task has ended. A machine that is stopped or " +
                    "kept stays in your account, with the task's files on its disk, until you delete it. The machine " +
                    "of a task that timed out is always deleted.")
            .options(
                option("Delete the machine", MachineCleanup.DELETE.name()),
                option("Stop the machine", MachineCleanup.STOP.name()),
                option("Keep the machine running", MachineCleanup.KEEP.name()))
            .defaultValue(MachineCleanup.DELETE.name())
            .required(false);
    }

    public static ModifiableValueProperty<?, ?> entrypointProperty(String location) {
        return array(ENTRYPOINT)
            .label("Entrypoint")
            .description(
                "Replaces the interpreter as a list of arguments, such as python3.12 and -u. The script or commands " +
                    "file is appended as the last argument either way. Defaults to the interpreter for the " +
                    "action's language, which has to be installed " + location + " and on the system PATH.")
            .items(string())
            .required(false);
    }
}

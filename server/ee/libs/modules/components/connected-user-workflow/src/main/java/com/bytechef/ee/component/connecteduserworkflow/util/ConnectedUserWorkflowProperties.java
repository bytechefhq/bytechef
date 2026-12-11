/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.component.connecteduserworkflow.util;

import static com.bytechef.component.definition.ComponentDsl.string;

import com.bytechef.component.definition.ComponentDsl.ModifiableStringProperty;
import com.bytechef.component.definition.Parameters;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConnectedUserWorkflowTarget;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Locale;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class ConnectedUserWorkflowProperties {

    public static final String CONFIRMATION_TOKEN = "confirmationToken";
    public static final String FINAL_STEP_TYPE = "finalStepType";
    public static final String GROUP = "group";
    public static final String WORKFLOW_UUID = "workflowUuid";

    private static final String FIXED_DESCRIPTION =
        " The agent workflow or the host app sets it; the model must not choose it.";

    private static final DateTimeFormatter NEXT_RUN_FORMATTER = DateTimeFormatter
        .ofPattern("EEEE d MMMM yyyy 'at' HH:mm 'UTC'", Locale.ENGLISH)
        .withZone(ZoneOffset.UTC);

    private ConnectedUserWorkflowProperties() {
    }

    public static ModifiableStringProperty confirmationToken() {
        return string(CONFIRMATION_TOKEN)
            .label("Confirmation Token")
            .description(
                "Leave it empty to get a confirmation token. After the user has said yes, a token this tool " +
                    "returned for the same workflow.");
    }

    public static ModifiableStringProperty group() {
        return string(GROUP)
            .label("Group")
            .description(
                "The id the host app groups the user's workflows by. Every workflow built with it keeps it, and its " +
                    "final step receives it." + FIXED_DESCRIPTION + " It organizes the user's workflows and is not " +
                    "a security boundary.")
            .required(true);
    }

    public static ModifiableStringProperty[] withConnectedUserWorkflowTarget(ModifiableStringProperty... properties) {
        ModifiableStringProperty[] targetProperties = connectedUserWorkflowTarget();

        ModifiableStringProperty[] allProperties = Arrays.copyOf(
            targetProperties, targetProperties.length + properties.length);

        System.arraycopy(properties, 0, allProperties, targetProperties.length, properties.length);

        return allProperties;
    }

    private static ModifiableStringProperty[] connectedUserWorkflowTarget() {
        return new ModifiableStringProperty[] {
            group(),
            string(FINAL_STEP_TYPE)
                .label("Final Step Type")
                .description(
                    "The component action every built workflow ends with, as component/vN/action. It receives the " +
                        "group and the result parameters." + FIXED_DESCRIPTION)
                .required(true)
        };
    }

    public static String formatTime(Instant instant) {
        return NEXT_RUN_FORMATTER.format(instant);
    }

    public static ConnectedUserWorkflowTarget getConnectedUserWorkflowTarget(Parameters inputParameters) {
        return new ConnectedUserWorkflowTarget(
            inputParameters.getRequiredString(GROUP), inputParameters.getRequiredString(FINAL_STEP_TYPE));
    }

    public static ModifiableStringProperty workflowUuid() {
        return string(WORKFLOW_UUID)
            .label("Workflow Uuid")
            .description("The workflowUuid of the workflow, as listed by listWorkflows.")
            .required(true);
    }
}

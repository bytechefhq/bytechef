/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.connecteduserworkflow;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record ConnectedUserWorkflowTarget(String group, String finalStepType) {

    private static final Pattern FINAL_STEP_TYPE_PATTERN = Pattern.compile("[a-zA-Z0-9_]+/v\\d+/[a-zA-Z0-9_]+");
    private static final String TOOLS_COMPONENT_PREFIX = "connectedUserWorkflow/";

    public ConnectedUserWorkflowTarget {
        group = requireText(group, "group");
        finalStepType = requireText(finalStepType, "finalStepType");

        Matcher finalStepTypeMatcher = FINAL_STEP_TYPE_PATTERN.matcher(finalStepType);

        if (!finalStepTypeMatcher.matches()) {
            throw new IllegalArgumentException("finalStepType must look like component/v1/action");
        }

        if (finalStepType.startsWith(TOOLS_COMPONENT_PREFIX)) {
            throw new IllegalArgumentException("finalStepType must not be a connectedUserWorkflow action");
        }
    }

    private static String requireText(@Nullable String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }

        return value;
    }
}

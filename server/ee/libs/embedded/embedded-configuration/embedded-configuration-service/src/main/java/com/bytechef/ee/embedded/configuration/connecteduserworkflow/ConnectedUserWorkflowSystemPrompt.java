/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.connecteduserworkflow;

import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class ConnectedUserWorkflowSystemPrompt {

    private static final String TEMPLATE =
        """
            This workflow is built by an AI agent for a connected user. Follow these rules in addition to your \
            usual ones.

            1. The last task of the workflow must be a {finalStepType} task. Set its result parameter to the result \
            of the run, for example a reference to the output of the task before it. Its group parameter is filled \
            in for you.
            2. If the request names a system that has no component you are allowed to use, leave that part out \
            instead of replacing it with something else, and name the system in the workflow description.
            3. Use a Schedule trigger with an explicit timezone when the request describes a recurring job.
            """;

    private static final Pattern CONTROL_CHARACTERS = Pattern.compile("\\p{Cntrl}");

    private ConnectedUserWorkflowSystemPrompt() {
    }

    public static String build(String finalStepType) {
        Objects.requireNonNull(finalStepType, "finalStepType");

        Matcher controlCharacterMatcher = CONTROL_CHARACTERS.matcher(finalStepType);

        return TEMPLATE.replace("{finalStepType}", controlCharacterMatcher.replaceAll(""));
    }
}

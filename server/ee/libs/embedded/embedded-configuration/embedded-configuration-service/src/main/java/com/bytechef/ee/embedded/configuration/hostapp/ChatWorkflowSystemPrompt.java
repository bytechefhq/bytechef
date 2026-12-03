/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.hostapp;

import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class ChatWorkflowSystemPrompt {

    private static final String TEMPLATE =
        """
            This workflow is built from a chat in the host app. Follow these rules in addition to your usual ones.

            1. The last task of the workflow must be a {postMessageType} task. Set its text parameter to the result \
            of the run, for example a reference to the output of the task before it. Its chatId, deliveryUrl and \
            signingSecret parameters are filled in for you; do not use the deliveryUrl or signingSecret inputs \
            anywhere else, and do not post to any other chat.
            2. If the request names a system that has no component you are allowed to use, leave that part out \
            instead of replacing it with something else, and name the system in the workflow description.
            3. Use a Schedule trigger with an explicit timezone when the request describes a recurring job.
            """;

    private static final Pattern CONTROL_CHARACTERS = Pattern.compile("\\p{Cntrl}");

    private ChatWorkflowSystemPrompt() {
    }

    public static String build(String postMessageType) {
        Objects.requireNonNull(postMessageType, "postMessageType");

        Matcher controlCharacterMatcher = CONTROL_CHARACTERS.matcher(postMessageType);

        return TEMPLATE.replace("{postMessageType}", controlCharacterMatcher.replaceAll(""));
    }
}

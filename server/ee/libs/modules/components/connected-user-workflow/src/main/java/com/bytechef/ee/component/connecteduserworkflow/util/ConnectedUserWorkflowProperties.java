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
import com.bytechef.ee.embedded.configuration.hostapp.ChatWorkflowTarget;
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

    public static final String CHAT_ID = "chatId";
    public static final String CONFIRMATION_TOKEN = "confirmationToken";
    public static final String DELIVERY_URL = "deliveryUrl";
    public static final String POST_MESSAGE_TYPE = "postMessageType";
    public static final String SIGNING_SECRET = "signingSecret";
    public static final String WORKFLOW_UUID = "workflowUuid";

    private static final String FIXED_DESCRIPTION = " Set it in the agent workflow; the model must not choose it.";

    private static final DateTimeFormatter NEXT_RUN_FORMATTER = DateTimeFormatter
        .ofPattern("EEEE d MMMM yyyy 'at' HH:mm 'UTC'", Locale.ENGLISH)
        .withZone(ZoneOffset.UTC);

    private ConnectedUserWorkflowProperties() {
    }

    public static ModifiableStringProperty chatId() {
        return string(CHAT_ID)
            .label("Chat Id")
            .description("The id of the chat the user is talking in." + FIXED_DESCRIPTION)
            .required(true);
    }

    public static ModifiableStringProperty[] withChatWorkflowTarget(ModifiableStringProperty... properties) {
        ModifiableStringProperty[] targetProperties = chatWorkflowTarget();

        ModifiableStringProperty[] allProperties = Arrays.copyOf(
            targetProperties, targetProperties.length + properties.length);

        System.arraycopy(properties, 0, allProperties, targetProperties.length, properties.length);

        return allProperties;
    }

    private static ModifiableStringProperty[] chatWorkflowTarget() {
        return new ModifiableStringProperty[] {
            chatId(),
            string(DELIVERY_URL)
                .label("Delivery URL")
                .description("Where the host app receives chat messages." + FIXED_DESCRIPTION)
                .required(true),
            string(SIGNING_SECRET)
                .label("Signing Secret")
                .description("The secret the host app checks chat messages with." + FIXED_DESCRIPTION)
                .required(true),
            string(POST_MESSAGE_TYPE)
                .label("Post Message Type")
                .description(
                    "The component action that posts a result to the chat, for example " +
                        "crewline/v1/postMessage." + FIXED_DESCRIPTION)
                .required(true)
        };
    }

    public static String formatTime(Instant instant) {
        return NEXT_RUN_FORMATTER.format(instant);
    }

    public static ChatWorkflowTarget getChatWorkflowTarget(Parameters inputParameters) {
        return new ChatWorkflowTarget(
            inputParameters.getRequiredString(CHAT_ID), inputParameters.getRequiredString(DELIVERY_URL),
            inputParameters.getRequiredString(SIGNING_SECRET), inputParameters.getRequiredString(POST_MESSAGE_TYPE));
    }

    public static ModifiableStringProperty workflowUuid() {
        return string(WORKFLOW_UUID)
            .label("Workflow Uuid")
            .description("The workflowUuid of the workflow, as listed by listWorkflows.")
            .required(true);
    }
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.hostapp;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record ChatWorkflowTarget(String chatId, String deliveryUrl, String signingSecret, String postMessageType) {

    private static final Pattern POST_MESSAGE_TYPE_PATTERN = Pattern.compile("[a-zA-Z0-9_]+/v\\d+/[a-zA-Z0-9_]+");

    public ChatWorkflowTarget {
        chatId = requireText(chatId, "chatId");
        deliveryUrl = requireText(deliveryUrl, "deliveryUrl");
        signingSecret = requireText(signingSecret, "signingSecret");
        postMessageType = requireText(postMessageType, "postMessageType");

        if (!POST_MESSAGE_TYPE_PATTERN.matcher(postMessageType)
            .matches()) {

            throw new IllegalArgumentException("postMessageType must look like component/v1/action");
        }

        checkDeliveryUrl(deliveryUrl);
    }

    @Override
    public String toString() {
        return "ChatWorkflowTarget[chatId=" + chatId + ", deliveryUrl=" + deliveryUrl + ", postMessageType=" +
            postMessageType + "]";
    }

    private static void checkDeliveryUrl(String deliveryUrl) {
        URI uri;

        try {
            uri = new URI(deliveryUrl);
        } catch (URISyntaxException uriSyntaxException) {
            throw new IllegalArgumentException("deliveryUrl must be an http or https URL", uriSyntaxException);
        }

        String scheme = uri.getScheme();

        if (uri.getHost() == null || !("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme))) {
            throw new IllegalArgumentException("deliveryUrl must be an http or https URL");
        }
    }

    private static String requireText(@Nullable String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }

        return value;
    }
}

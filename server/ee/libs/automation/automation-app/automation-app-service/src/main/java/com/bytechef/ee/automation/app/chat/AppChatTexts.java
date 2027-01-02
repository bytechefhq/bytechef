/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.chat;

import com.bytechef.commons.util.JsonUtils;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AppChatTexts {

    private static final String GUARDRAIL = "guardrail";
    private static final int MIN_COMMON_LENGTH = 20;
    private static final String RESPONSE = "response";

    private AppChatTexts() {
    }

    public static int getCutLength(CharSequence text, int maxLength) {
        if (text.length() <= maxLength) {
            return text.length();
        }

        return Character.isSurrogatePair(text.charAt(maxLength - 1), text.charAt(maxLength))
            ? maxLength - 1 : maxLength;
    }

    static String join(String liveText, Reply reply) {
        String replyText = reply.text();

        if (reply.replacesText()) {
            return replyText;
        }

        String strippedLiveText = liveText.stripTrailing();
        String strippedReplyText = replyText.stripTrailing();

        int commonLength = getCommonLength(strippedLiveText, strippedReplyText);

        if (commonLength == strippedReplyText.length()) {
            return liveText;
        }

        if (commonLength >= MIN_COMMON_LENGTH) {
            return strippedLiveText + replyText.substring(commonLength);
        }

        return replyText;
    }

    static String join(String liveText, int pausedTextLength, Reply reply) {
        if (reply.replacesText() || pausedTextLength <= 0) {
            return join(liveText, reply);
        }

        int prefixLength = Math.min(pausedTextLength, liveText.length());

        String prefix = liveText.substring(0, prefixLength);
        String strippedPrefix = prefix.strip();
        String replyText = reply.text();

        if (!strippedPrefix.isEmpty() && replyText.startsWith(strippedPrefix)) {
            return join(liveText, reply);
        }

        return prefix + join(liveText.substring(prefixLength), reply);
    }

    static Reply toReply(@Nullable Object message) {
        if (message == null) {
            return new Reply("", false);
        }

        if (message instanceof String text) {
            return new Reply(text, false);
        }

        if (message instanceof Map<?, ?> messageMap && messageMap.containsKey(GUARDRAIL) &&
            messageMap.containsKey(RESPONSE)) {

            Reply reply = toReply(messageMap.get(RESPONSE));

            return new Reply(reply.text(), true);
        }

        return new Reply(JsonUtils.write(message), false);
    }

    private static int getCommonLength(String liveText, String replyText) {
        int[] borderLengths = getBorderLengths(replyText);
        int commonLength = 0;

        for (int index = Math.max(0, liveText.length() - replyText.length()); index < liveText.length(); index++) {
            char character = liveText.charAt(index);

            while (commonLength > 0 && replyText.charAt(commonLength) != character) {
                commonLength = borderLengths[commonLength - 1];
            }

            if (replyText.charAt(commonLength) == character) {
                commonLength++;
            }
        }

        return commonLength;
    }

    private static int[] getBorderLengths(String text) {
        int[] borderLengths = new int[text.length()];
        int borderLength = 0;

        for (int index = 1; index < text.length(); index++) {
            while (borderLength > 0 && text.charAt(borderLength) != text.charAt(index)) {
                borderLength = borderLengths[borderLength - 1];
            }

            if (text.charAt(borderLength) == text.charAt(index)) {
                borderLength++;
            }

            borderLengths[index] = borderLength;
        }

        return borderLengths;
    }

    record Reply(String text, boolean replacesText) {
    }
}

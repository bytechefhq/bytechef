/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.messaging.commons;

import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.approval.ApprovalChannelFunction;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class ApprovalMessageUtils {

    private static final String BYTECHEF_PLACE = "BYTECHEF";
    private static final String DEFAULT_TEXT = "You have a new approval request.\n";
    private static final String ELLIPSIS = "...";
    private static final int MAX_TITLE_LENGTH = 150;
    private static final int MIN_DESCRIPTION_LENGTH = 100;
    private static final String SHORTENED_NOTICE = ELLIPSIS + "\n\nThis request is shortened.";

    private ApprovalMessageUtils() {
    }

    public static String buildText(
        @Nullable String title, @Nullable String description, @Nullable String expiresAt, @Nullable String formUrl,
        boolean inputsRequired, int maxLength) {

        return buildText(title, description, expiresAt, formUrl, inputsRequired, maxLength, null);
    }

    public static String buildText(
        @Nullable String title, @Nullable String description, @Nullable String expiresAt, @Nullable String formUrl,
        boolean inputsRequired, int maxLength, @Nullable String requestKind) {

        String heading = isBlank(title) ? "" : shortenTitle(title.trim()) + "\n";
        String ending = (isBlank(expiresAt) ? "" : "Expires: " + expiresAt + "\n") +
            getResponseText(formUrl, inputsRequired, requestKind);

        if (isBlank(description)) {
            return (heading.isEmpty() ? DEFAULT_TEXT : heading) + ending;
        }

        int maxDescriptionLength = Math.max(
            MIN_DESCRIPTION_LENGTH, maxLength - heading.length() - ending.length() - 1);

        return heading + shortenDescription(description.trim(), maxDescriptionLength, formUrl) + "\n" + ending;
    }

    public static void checkRespondents(boolean respondentsRestricted, @Nullable String secret, String setting) {
        if (respondentsRestricted && isBlank(secret)) {
            throw new IllegalStateException(
                "Who Can Answer needs " + setting + " on this connection, so the people on the list can be " +
                    "recognized.");
        }
    }

    public static void checkLinkOnly(Parameters inputParameters, String place, String channelTitle) {
        if (isRestricted(inputParameters) && isPlaceListed(inputParameters, place) &&
            !isPlaceListed(inputParameters, BYTECHEF_PLACE)) {

            throw new IllegalStateException(
                "The people on the Who Can Answer list cannot answer this request in a " + channelTitle +
                    " message. Add a ByteChef account, which can answer on the page.");
        }
    }

    public static boolean isRestricted(Parameters inputParameters) {
        return inputParameters.getBoolean(ApprovalChannelFunction.RESPONDENTS_RESTRICTED, false);
    }

    public static boolean isPlaceListed(Parameters inputParameters, String place) {
        List<String> places = inputParameters.getList(
            ApprovalChannelFunction.RESPONDENT_PLACES, String.class, List.of());

        return places.contains(place);
    }

    public static String formLinkLabel(@Nullable String requestKind) {
        return ApprovalChannelFunction.isAnswerRequest(requestKind) ? "Answer" : "Open Approval Form";
    }

    public static String linkIntroText(@Nullable String requestKind) {
        return ApprovalChannelFunction.isAnswerRequest(requestKind)
            ? "Answer using the link below:" : "Please review and respond using the link below:";
    }

    public static String unavailableLinkText(@Nullable String requestKind) {
        return ApprovalChannelFunction.isAnswerRequest(requestKind)
            ? "The link to answer is unavailable because no public URL is configured."
            : "The approval form link is unavailable because no public URL is configured.";
    }

    public static String shortenTitle(String title) {
        return title.length() <= MAX_TITLE_LENGTH ? title : shorten(title, MAX_TITLE_LENGTH, ELLIPSIS);
    }

    public static String shortenDescription(String description, int maxLength, @Nullable String formUrl) {
        if (description.length() <= maxLength) {
            return description;
        }

        if (formUrl == null || formUrl.isBlank() || formUrl.length() > maxLength / 2) {
            return shorten(description, maxLength, SHORTENED_NOTICE);
        }

        return shorten(
            description, maxLength, SHORTENED_NOTICE + " Read all of it before you decide: " + formUrl);
    }

    private static String getResponseText(
        @Nullable String formUrl, boolean inputsRequired, @Nullable String requestKind) {
        if (isBlank(formUrl)) {
            return "\n" + unavailableLinkText(requestKind);
        }

        if (ApprovalChannelFunction.isAnswerRequest(requestKind)) {
            return "\nAnswer: " + formUrl;
        }

        if (inputsRequired) {
            return "\nReview and respond: " + formUrl;
        }

        return "\nApprove: " + formUrl + "?approved=true\nDiscard: " + formUrl + "?approved=false";
    }

    private static boolean isBlank(@Nullable String text) {
        return text == null || text.isBlank();
    }

    private static String shorten(String text, int maxLength, String ending) {
        String shortenedText = text.substring(0, MessageUtils.getPartEnd(text, maxLength - ending.length()));

        return shortenedText.stripTrailing() + ending;
    }
}

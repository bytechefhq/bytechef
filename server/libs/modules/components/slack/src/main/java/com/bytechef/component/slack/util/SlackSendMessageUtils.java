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

package com.bytechef.component.slack.util;

import static com.bytechef.component.slack.constant.SlackConstants.CHANNEL;
import static com.bytechef.component.slack.constant.SlackConstants.ERROR;
import static com.bytechef.component.slack.constant.SlackConstants.OK;
import static com.bytechef.component.slack.constant.SlackConstants.POST_AT;
import static com.bytechef.component.slack.constant.SlackConstants.TEXT;
import static com.bytechef.component.slack.constant.SlackConstants.THREAD_TS;
import static com.bytechef.component.slack.util.SlackUtils.getSlackTimeZone;

import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.messaging.commons.MessageUtils;
import com.bytechef.messaging.commons.RetryUtils;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * @author Nikolina Spehar
 */
public class SlackSendMessageUtils {

    private static final int MAX_TEXT_LENGTH = 40_000;
    private static final String RATE_LIMITED = "ratelimited";

    private SlackSendMessageUtils() {
    }

    public static Object sendMessage(
        String channel, String text, LocalDateTime postAt, List<Map<String, Object>> blocks, Context context) {

        return sendMessage(channel, text, postAt, blocks, null, context);
    }

    public static Object sendMessage(
        String channel, String text, @Nullable LocalDateTime postAt, @Nullable List<Map<String, Object>> blocks,
        @Nullable String threadTs, Context context) {

        String threadTimestamp = StringUtils.trimToNull(threadTs);

        if (postAt != null) {
            return checkResponse(sendMessageScheduled(channel, text, postAt, blocks, threadTimestamp, context));
        }

        if (blocks != null) {
            return sendMessageNormal(channel, text, blocks, threadTimestamp, context);
        }

        return MessageUtils.sendInParts(
            text, MAX_TEXT_LENGTH, part -> sendMessageNormal(channel, part, null, threadTimestamp, context));
    }

    private static Map<String, Object> checkResponse(Map<String, Object> response) {
        if (Boolean.TRUE.equals(response.get(OK))) {
            return response;
        }

        throw new ProviderException((String) response.get(ERROR));
    }

    private static Map<String, Object> sendMessageNormal(
        String channel, String text, @Nullable List<Map<String, Object>> blocks, @Nullable String threadTs,
        Context context) {

        return RetryUtils.executeWithRetry(
            () -> checkResponse(
                context
                    .http(http -> http.post("/chat.postMessage"))
                    .body(
                        Http.Body.of(
                            CHANNEL, channel,
                            TEXT, text,
                            THREAD_TS, threadTs,
                            "blocks", blocks))
                    .configuration(Http.responseType(Http.ResponseType.JSON))
                    .execute()
                    .getBody(new TypeReference<>() {})),
            providerException -> RATE_LIMITED.equals(providerException.getMessage()));
    }

    private static Map<String, Object> sendMessageScheduled(
        String channel, String text, LocalDateTime schedule, @Nullable List<Map<String, Object>> blocks,
        @Nullable String threadTs, Context context) {

        String timeZone = getSlackTimeZone(context);
        ZonedDateTime zonedSchedule = schedule.atZone(ZoneId.of(timeZone));
        long seconds = zonedSchedule.toEpochSecond();

        return context
            .http(http -> http.post("/chat.scheduleMessage"))
            .body(
                Http.Body.of(
                    CHANNEL, channel,
                    TEXT, text,
                    POST_AT, seconds,
                    THREAD_TS, threadTs,
                    "blocks", blocks))
            .configuration(Http.responseType(Http.ResponseType.JSON))
            .execute()
            .getBody(new TypeReference<>() {});
    }
}

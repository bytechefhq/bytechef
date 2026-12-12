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

package com.bytechef.component.twilio.util;

import static com.bytechef.component.definition.ComponentDsl.option;

import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Option;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.messaging.commons.ReplyWindowUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * @author Monika Kušter
 */
public class TwilioUtils {

    private static final int MAX_PARAMETER_LENGTH = 900;
    private static final int MAX_TEMPLATE_BODY_LENGTH = 1024;

    private TwilioUtils() {
    }

    public static List<Option<String>> getContentSidOptions(
        Parameters inputParameters, Parameters connectionParameters, Map<String, String> lookupDependsOnPaths,
        String searchText, Context context) {

        Map<String, Object> body = context.http(http -> http.get("https://content.twilio.com/v1/Content"))
            .configuration(Http.responseType(Http.ResponseType.JSON))
            .execute()
            .getBody(new TypeReference<>() {});

        List<Option<String>> options = new ArrayList<>();

        if (body.get("contents") instanceof List<?> contents) {
            for (Object content : contents) {
                if (content instanceof Map<?, ?> map) {
                    options.add(option((String) map.get("friendly_name"), (String) map.get("sid")));
                }
            }
        }

        return options;
    }

    public static Map<String, String> getFallbackContentVariables(
        String contentSid, String text, Context context) {

        Map<String, Object> content;

        try {
            content = context.http(http -> http.get("https://content.twilio.com/v1/Content/" + contentSid))
                .configuration(Http.responseType(Http.ResponseType.JSON))
                .execute()
                .getBody(new TypeReference<>() {});
        } catch (RuntimeException exception) {
            return Map.of("1", ReplyWindowUtils.getTemplateParameterText(text, MAX_PARAMETER_LENGTH));
        }

        List<String> variableNames = new ArrayList<>();

        if (content != null && content.get("variables") instanceof Map<?, ?> variables) {
            for (Object variableName : variables.keySet()) {
                variableNames.add(String.valueOf(variableName));
            }
        }

        if (variableNames.size() > 1) {
            throw new ProviderException(
                ("The fallback template '%s' has %s variables. Use a template with one variable, which is filled " +
                    "with the message.").formatted(contentSid, variableNames.size()));
        }

        if (variableNames.isEmpty()) {
            return Map.of();
        }

        int templateBodyLength = getTemplateBodyLength(content);
        int maxLength = templateBodyLength == 0
            ? MAX_PARAMETER_LENGTH : Math.max(1, MAX_TEMPLATE_BODY_LENGTH - templateBodyLength);

        return Map.of(variableNames.getFirst(), ReplyWindowUtils.getTemplateParameterText(text, maxLength));
    }

    private static int getTemplateBodyLength(Map<String, Object> content) {
        if (!(content.get("types") instanceof Map<?, ?> types)) {
            return 0;
        }

        for (Object type : types.values()) {
            if (type instanceof Map<?, ?> typeMap && typeMap.get("body") instanceof String body) {
                return body.length();
            }
        }

        return 0;
    }
}

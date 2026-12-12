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

package com.bytechef.component.infobip.util;

import static com.bytechef.component.infobip.constant.InfobipConstants.CONTENT;
import static com.bytechef.component.infobip.constant.InfobipConstants.FROM;
import static com.bytechef.component.infobip.constant.InfobipConstants.LANGUAGE;
import static com.bytechef.component.infobip.constant.InfobipConstants.MESSAGES;
import static com.bytechef.component.infobip.constant.InfobipConstants.NAME;
import static com.bytechef.component.infobip.constant.InfobipConstants.PLACEHOLDERS;
import static com.bytechef.component.infobip.constant.InfobipConstants.TEMPLATE_NAME;
import static com.bytechef.component.infobip.constant.InfobipConstants.TEXT;
import static com.bytechef.component.infobip.constant.InfobipConstants.TO;

import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.messaging.commons.ReplyWindowUtils;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class InfobipWhatsAppTemplateUtils {

    private static final int MAX_PARAMETER_LENGTH = 900;
    private static final int MAX_TEMPLATE_BODY_LENGTH = 1024;
    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\{\\{(.*?)}}");

    private InfobipWhatsAppTemplateUtils() {
    }

    public static Map<String, Object> sendFallbackTemplate(
        String from, String to, String name, @Nullable String language, String text, Context context) {

        Map<String, Object> template = findTemplate(from, name, language, context);

        String templateLanguage = language;

        if ((templateLanguage == null || templateLanguage.isBlank()) && template != null &&
            template.get(LANGUAGE) instanceof String foundLanguage) {

            templateLanguage = foundLanguage;
        }

        if (templateLanguage == null || templateLanguage.isBlank()) {
            throw new ProviderException(
                "The fallback template '%s' was not found for the sender %s. Check its name or set its language."
                    .formatted(name, from));
        }

        List<String> placeholders = getPlaceholders(name, template, text);

        return context
            .http(http -> http.post("/whatsapp/1/message/template"))
            .body(
                Http.Body.of(
                    MESSAGES, List.of(
                        Map.of(
                            FROM, from,
                            TO, to,
                            CONTENT, Map.of(
                                TEMPLATE_NAME, name,
                                "templateData", Map.of("body", Map.of(PLACEHOLDERS, placeholders)),
                                LANGUAGE, templateLanguage)))))
            .configuration(Http.responseType(Http.ResponseType.JSON))
            .execute()
            .getBody(new TypeReference<>() {});
    }

    private static @Nullable Map<String, Object> findTemplate(
        String from, String name, @Nullable String language, Context context) {

        List<Map<String, Object>> templates;

        try {
            templates = InfobipUtils.getTemplates(from, context);
        } catch (RuntimeException exception) {
            return null;
        }

        if (templates == null) {
            return null;
        }

        for (Map<String, Object> template : templates) {
            boolean languageMatches = language == null || language.isBlank() || language.equals(
                template.get(LANGUAGE));

            if (name.equals(template.get(NAME)) && languageMatches) {
                return template;
            }
        }

        return null;
    }

    private static List<String> getPlaceholders(String name, @Nullable Map<String, Object> template, String text) {
        if (template == null) {
            return List.of(ReplyWindowUtils.getTemplateParameterText(text, MAX_PARAMETER_LENGTH));
        }

        String body = getBodyText(template);
        Set<String> placeholderNames = new LinkedHashSet<>();

        Matcher matcher = PLACEHOLDER_PATTERN.matcher(body);

        while (matcher.find()) {
            placeholderNames.add(matcher.group(1));
        }

        if (placeholderNames.size() > 1) {
            throw new ProviderException(
                ("The fallback template '%s' has %s placeholders. Use a template whose body has one placeholder, " +
                    "which is filled with the message.").formatted(name, placeholderNames.size()));
        }

        if (placeholderNames.isEmpty()) {
            return List.of();
        }

        return List.of(
            ReplyWindowUtils.getTemplateParameterText(text, Math.max(1, MAX_TEMPLATE_BODY_LENGTH - body.length())));
    }

    private static String getBodyText(Map<String, Object> template) {
        if (template.get("structure") instanceof Map<?, ?> structure &&
            structure.get("body") instanceof Map<?, ?> body && body.get(TEXT) instanceof String text) {

            return text;
        }

        return "";
    }
}

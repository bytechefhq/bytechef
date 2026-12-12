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

package com.bytechef.component.whatsapp.util;

import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.BODY;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.BUSINESS_ACCOUNT_ID;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.TEXT;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.TYPE;

import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Option;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.exception.ProviderException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class WhatsAppTemplateUtils {

    private static final int MAX_BODY_LENGTH = 1024;
    private static final int MAX_PARAMETER_LENGTH = 900;
    private static final String TEMPLATE = "template";
    private static final String TEMPLATE_LIMIT = "200";
    private static final Pattern VARIABLE_PATTERN = Pattern.compile("\\{\\{\\s*(\\w+)\\s*}}");

    private WhatsAppTemplateUtils() {
    }

    public static List<Option<String>> getTemplateNameOptions(
        Parameters inputParameters, Parameters connectionParameters, Map<String, String> lookupDependsOnPaths,
        String searchText, Context context) {

        if (StringUtils.isBlank(connectionParameters.getString(BUSINESS_ACCOUNT_ID))) {
            return List.of();
        }

        Set<String> names = new LinkedHashSet<>();

        for (Template template : getTemplates(null, connectionParameters, context)) {
            names.add(template.name());
        }

        List<Option<String>> options = new ArrayList<>();

        for (String name : names) {
            options.add(option(name, name));
        }

        return options;
    }

    public static List<Template> getTemplates(
        @Nullable String name, Parameters connectionParameters, Context context) {

        String businessAccountId = connectionParameters.getString(BUSINESS_ACCOUNT_ID);

        if (StringUtils.isBlank(businessAccountId)) {
            throw new ProviderException(
                "Set the WhatsApp Business Account ID on the WhatsApp connection to look up message templates.");
        }

        Http.Executor executor = context
            .http(http -> http.get("/" + businessAccountId + "/message_templates"))
            .queryParameter("fields", "name,language,category,components,parameter_format")
            .queryParameter("status", "APPROVED")
            .queryParameter("limit", TEMPLATE_LIMIT);

        if (name != null) {
            executor = executor.queryParameter("name", name);
        }

        Map<String, Object> response = executor.configuration(Http.responseType(Http.ResponseType.JSON))
            .execute()
            .getBody(new TypeReference<>() {});

        List<Template> templates = new ArrayList<>();

        if (response != null && response.get("data") instanceof List<?> data) {
            for (Object item : data) {
                if (item instanceof Map<?, ?> template) {
                    templates.add(toTemplate(template));
                }
            }
        }

        return templates;
    }

    public static Map<String, Object> sendFallbackTemplate(
        String to, String name, String language, String text, Parameters connectionParameters, Context context) {

        Template template = findTemplate(name, language, connectionParameters, context);

        if (template == null) {
            return sendTemplate(
                to, name, language, List.of(getParameterText(text, MAX_PARAMETER_LENGTH)), null, connectionParameters,
                context);
        }

        List<String> variables = template.variables();

        if (variables.size() > 1) {
            throw new ProviderException(
                ("The reply template '%s' has %s variables. Use a template whose body has one variable, which is " +
                    "filled with the message.").formatted(name, variables.size()));
        }

        List<String> parameters = List.of();

        if (!variables.isEmpty()) {
            String body = template.body();

            parameters = List.of(getParameterText(text, Math.max(1, MAX_BODY_LENGTH - body.length())));
        }

        return sendTemplate(to, name, language, parameters, template, connectionParameters, context);
    }

    public static Map<String, Object> sendTemplate(
        String to, String name, String language, List<String> parameters, Parameters connectionParameters,
        Context context) {

        Template template = parameters.isEmpty() ? null
            : findTemplate(name, language, connectionParameters, context);

        if (template != null) {
            List<String> variables = template.variables();

            if (variables.size() != parameters.size()) {
                throw new ProviderException(
                    "The template '%s' has the variables %s, but %s values were given.".formatted(
                        name, variables, parameters.size()));
            }
        }

        return sendTemplate(to, name, language, parameters, template, connectionParameters, context);
    }

    private static @Nullable Template findTemplate(
        String name, String language, Parameters connectionParameters, Context context) {

        if (StringUtils.isBlank(connectionParameters.getString(BUSINESS_ACCOUNT_ID))) {
            return null;
        }

        for (Template template : getTemplates(name, connectionParameters, context)) {
            if (name.equals(template.name()) && language.equals(template.language())) {
                return template;
            }
        }

        throw new ProviderException(
            "WhatsApp has no approved template '%s' in the language '%s'.".formatted(name, language));
    }

    private static String getParameterText(String text, int maxLength) {
        return StringUtils.abbreviate(StringUtils.normalizeSpace(text), Math.max(maxLength, 4));
    }

    private static Map<String, Object> sendTemplate(
        String to, String name, String language, List<String> parameters, @Nullable Template template,
        Parameters connectionParameters, Context context) {

        Map<String, Object> content = new LinkedHashMap<>();

        content.put("name", name);
        content.put("language", Map.of("code", language));

        if (!parameters.isEmpty()) {
            List<Map<String, Object>> bodyParameters = new ArrayList<>();

            for (int i = 0; i < parameters.size(); i++) {
                Map<String, Object> bodyParameter = new LinkedHashMap<>();

                bodyParameter.put(TYPE, TEXT);
                bodyParameter.put(TEXT, parameters.get(i));

                if (template != null && template.named()) {
                    List<String> variables = template.variables();

                    bodyParameter.put("parameter_name", variables.get(i));
                }

                bodyParameters.add(bodyParameter);
            }

            content.put("components", List.of(Map.of(TYPE, BODY, "parameters", bodyParameters)));
        }

        return WhatsAppSendMessageUtils.sendMessage(to, TEMPLATE, content, connectionParameters, context);
    }

    private static Template toTemplate(Map<?, ?> template) {
        String body = "";

        if (template.get("components") instanceof List<?> components) {
            for (Object component : components) {
                if (component instanceof Map<?, ?> componentMap && "BODY".equals(componentMap.get(TYPE)) &&
                    componentMap.get(TEXT) instanceof String text) {

                    body = text;
                }
            }
        }

        Set<String> variables = new LinkedHashSet<>();
        Matcher matcher = VARIABLE_PATTERN.matcher(body);

        while (matcher.find()) {
            variables.add(matcher.group(1));
        }

        return new Template(
            String.valueOf(template.get("name")), String.valueOf(template.get("language")),
            String.valueOf(template.get("category")), body, List.copyOf(variables),
            "NAMED".equals(template.get("parameter_format")));
    }

    public record Template(
        String name, String language, String category, String body, List<String> variables, boolean named) {

        public Template {
            variables = List.copyOf(variables);
        }
    }
}

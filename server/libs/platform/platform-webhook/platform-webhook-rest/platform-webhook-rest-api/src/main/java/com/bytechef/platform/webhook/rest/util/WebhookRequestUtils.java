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

package com.bytechef.platform.webhook.rest.util;

import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.commons.util.ConvertUtils;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.commons.util.MimeTypeUtils;
import com.bytechef.commons.util.XmlUtils;
import com.bytechef.component.definition.TriggerDefinition.WebhookBody.ContentType;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.platform.component.domain.WebhookTriggerFlags;
import com.bytechef.platform.component.trigger.WebhookRequest;
import com.bytechef.platform.component.trigger.WebhookRequest.WebhookBodyImpl;
import com.bytechef.platform.file.storage.TempFileStorage;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.Part;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MimeType;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StreamUtils;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * Utility class for extracting {@link WebhookRequest} data from {@link HttpServletRequest}.
 *
 * @author Ivica Cardic
 */
public class WebhookRequestUtils {

    /**
     * A multipart part without a content type is read into memory as text. The server's multipart limit is sized for
     * custom component uploads, so text parts keep Spring Boot's default 1 MB file limit.
     */
    private static final long MAX_TEXT_PART_SIZE = 1024 * 1024;

    private WebhookRequestUtils() {
    }

    public static WebhookRequest getWebhookRequest(
        HttpServletRequest httpServletRequest, TempFileStorage tempFileStorage) throws IOException, ServletException {

        return getWebhookRequest(
            httpServletRequest, tempFileStorage, new WebhookTriggerFlags(false, false, false, false, false));
    }

    public static WebhookRequest getWebhookRequest(
        HttpServletRequest httpServletRequest, TempFileStorage tempFileStorage,
        WebhookTriggerFlags webhookTriggerFlags) throws IOException, ServletException {

        WebhookBodyImpl body = null;
        String contentType = httpServletRequest.getContentType();
        Map<String, List<String>> headers = getHeaderMap(httpServletRequest);
        Map<String, List<String>> parameters;

        if (contentType == null) {
            parameters = MapUtils.toMap(httpServletRequest.getParameterMap());
        } else {
            BodyAndParameters bodyAndParameters = getBodyAndParameters(
                httpServletRequest, contentType, webhookTriggerFlags, tempFileStorage);

            body = bodyAndParameters.body;
            parameters = bodyAndParameters.parameters;
        }

        return new WebhookRequest(headers, parameters, body, WebhookMethod.valueOf(httpServletRequest.getMethod()));
    }

    public static Map<String, List<String>> getHeaderMap(HttpServletRequest httpServletRequest) {
        Map<String, List<String>> headerMap = new HashMap<>();
        Enumeration<String> headerNames = httpServletRequest.getHeaderNames();

        while (headerNames.hasMoreElements()) {
            String headerName = headerNames.nextElement();

            headerMap.put(headerName, CollectionUtils.toList(httpServletRequest.getHeaders(headerName)));
        }

        return headerMap;
    }

    /**
     * Counts how many values each parameter has in the query string. The names are decoded the way the servlet
     * container decodes them, so that they match the names in {@link HttpServletRequest#getParameterMap()}.
     */
    private static Map<String, Integer> getQueryParameterCounts(HttpServletRequest httpServletRequest) {
        Map<String, Integer> queryParameterCounts = new HashMap<>();
        String queryString = httpServletRequest.getQueryString();

        if (queryString == null) {
            return queryParameterCounts;
        }

        for (String queryParameter : queryString.split("&")) {
            int separatorIndex = queryParameter.indexOf('=');

            String name = separatorIndex == -1 ? queryParameter : queryParameter.substring(0, separatorIndex);

            queryParameterCounts.merge(URLDecoder.decode(name, StandardCharsets.UTF_8), 1, Integer::sum);
        }

        return queryParameterCounts;
    }

    private static String getFilename(String mimeTypeString) {
        MimeType mimeType = org.springframework.util.MimeTypeUtils.parseMimeType(mimeTypeString);

        String subtype = mimeType.getSubtype();

        return "file.%s.%s.binary".formatted(UUID.randomUUID(), subtype.toLowerCase());
    }

    @SuppressWarnings("unchecked")
    static Map<String, ?> parseMap(Map<String, ?> map) {
        Map<String, Object> multiMap = new HashMap<>();

        for (Map.Entry<String, ?> entry : map.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();

            // Split the key on [ or .
            String[] keys = key.split("\\[|\\.");

            Map<String, Object> currentMap = multiMap;

            for (int i = 0; i < keys.length; i++) {
                String currentKey = keys[i];

                // Remove any trailing ]
                if (currentKey.endsWith("]")) {
                    currentKey = currentKey.substring(0, currentKey.length() - 1);
                }

                if (i == keys.length - 1) {
                    // If we're at the last key, add the value

                    List<Object> values;

                    if (value instanceof Object[] objects) {
                        values = Arrays.stream(objects)
                            .map(WebhookRequestUtils::convertValue)
                            .toList();
                    } else if (value instanceof List<?> list) {
                        values = list.stream()
                            .map(WebhookRequestUtils::convertValue)
                            .toList();
                    } else {
                        values = List.of(convertValue(value));
                    }

                    currentMap.put(
                        currentKey, values.isEmpty() ? null : values.size() == 1 ? values.getFirst() : values);
                } else {
                    // Otherwise, add a new map if one doesn't already exist
                    currentMap.putIfAbsent(currentKey, new HashMap<String, Object>());

                    currentMap = (Map<String, Object>) currentMap.get(currentKey);
                }
            }
        }

        return multiMap;
    }

    private static Object convertValue(Object value) {
        if (value instanceof String string) {
            if (string.isBlank()) {
                return string;
            }

            return ConvertUtils.convertString(string);
        }

        return value;
    }

    private static BodyAndParameters getBodyAndParameters(
        HttpServletRequest httpServletRequest, String contentType, WebhookTriggerFlags webhookTriggerFlags,
        TempFileStorage tempFileStorage) throws IOException, ServletException {

        WebhookBodyImpl body;
        Map<String, List<String>> parameters;

        if (contentType.startsWith(MediaType.MULTIPART_FORM_DATA_VALUE)) {
            MultiValueMap<String, Object> multipartFormDataMap = new LinkedMultiValueMap<>();

            for (Part part : httpServletRequest.getParts()) {
                List<Object> value = multipartFormDataMap.getOrDefault(part.getName(), new ArrayList<>());

                if (part.getContentType() == null) {
                    if (part.getSize() > MAX_TEXT_PART_SIZE) {
                        throw new MaxUploadSizeExceededException(MAX_TEXT_PART_SIZE);
                    }

                    try (InputStream inputStream = part.getInputStream()) {
                        value.add(StreamUtils.copyToString(inputStream, StandardCharsets.UTF_8));
                    }
                } else {
                    value.add(tempFileStorage.storeFileContent(part.getSubmittedFileName(), part.getInputStream()));
                }

                multipartFormDataMap.put(part.getName(), value);
            }

            body = new WebhookBodyImpl(
                parseMap(multipartFormDataMap), ContentType.FORM_DATA, httpServletRequest.getContentType(), null);
            parameters = MapUtils.toMap(httpServletRequest.getParameterMap());
        } else if (contentType.startsWith(MediaType.APPLICATION_FORM_URLENCODED_VALUE)) {
            Map<String, Integer> queryParameterCounts = getQueryParameterCounts(httpServletRequest);
            Map<String, List<String>> formParameters = new HashMap<>();

            parameters = new HashMap<>();

            // The parameter map holds the decoded values of the query string and of the form body together. The servlet
            // specification puts the query string values of a parameter before its form body values.
            for (Map.Entry<String, String[]> entry : httpServletRequest.getParameterMap()
                .entrySet()) {

                String name = entry.getKey();
                List<String> values = Arrays.asList(entry.getValue());

                int queryValueCount = Math.min(queryParameterCounts.getOrDefault(name, 0), values.size());

                if (queryValueCount > 0) {
                    parameters.put(name, List.copyOf(values.subList(0, queryValueCount)));
                }

                if (queryValueCount < values.size()) {
                    formParameters.put(name, List.copyOf(values.subList(queryValueCount, values.size())));
                }
            }

            body = new WebhookBodyImpl(
                parseMap(formParameters), ContentType.FORM_URL_ENCODED, httpServletRequest.getContentType(), null);
        } else if (contentType.startsWith(MimeTypeUtils.MIME_APPLICATION_JSON)) {
            try (InputStream inputStream = httpServletRequest.getInputStream()) {
                String rawContent = StreamUtils.copyToString(inputStream, StandardCharsets.UTF_8);

                if (rawContent.isBlank()) {
                    body = null;
                } else {
                    Object content = webhookTriggerFlags.webhookRawBody()
                        ? rawContent : readContent(rawContent, JsonUtils::read, "JSON");

                    body = new WebhookBodyImpl(
                        content, ContentType.JSON, httpServletRequest.getContentType(), rawContent);
                }

                parameters = MapUtils.toMap(httpServletRequest.getParameterMap());
            }
        } else if (contentType.startsWith(MimeTypeUtils.MIME_APPLICATION_XML)) {
            try (InputStream inputStream = httpServletRequest.getInputStream()) {
                String rawContent = StreamUtils.copyToString(inputStream, StandardCharsets.UTF_8);

                if (rawContent.isBlank()) {
                    body = null;
                } else {
                    Object content = webhookTriggerFlags.webhookRawBody()
                        ? rawContent : readContent(rawContent, XmlUtils::read, "XML");

                    body = new WebhookBodyImpl(
                        content, ContentType.XML, httpServletRequest.getContentType(), rawContent);
                }

                parameters = MapUtils.toMap(httpServletRequest.getParameterMap());
            }
        } else if (contentType.startsWith("application/")) {
            body = new WebhookBodyImpl(
                tempFileStorage.storeFileContent(
                    getFilename(httpServletRequest.getContentType()), httpServletRequest.getInputStream()),
                ContentType.BINARY, httpServletRequest.getContentType(), null);
            parameters = MapUtils.toMap(httpServletRequest.getParameterMap());
        } else {
            try (InputStream inputStream = httpServletRequest.getInputStream()) {
                String rawContent = StreamUtils.copyToString(inputStream, StandardCharsets.UTF_8);

                body = new WebhookBodyImpl(rawContent, ContentType.RAW, httpServletRequest.getContentType(), null);
                parameters = MapUtils.toMap(httpServletRequest.getParameterMap());
            }
        }

        return new BodyAndParameters(body, parameters);
    }

    @SuppressWarnings("PMD.PreserveStackTrace")
    private static Object readContent(String rawContent, Function<String, Object> reader, String format) {
        try {
            return reader.apply(rawContent);
        } catch (RuntimeException runtimeException) {
            throw new IllegalArgumentException(
                "Invalid %s request body: %s".formatted(format, runtimeException.getMessage()));
        }
    }

    private record BodyAndParameters(@Nullable WebhookBodyImpl body, Map<String, List<String>> parameters) {
    }
}

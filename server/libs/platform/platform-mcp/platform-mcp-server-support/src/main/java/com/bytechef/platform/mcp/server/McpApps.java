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

package com.bytechef.platform.mcp.server;

import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Mono;

/**
 * @author Ivica Cardic
 */
public final class McpApps {

    public static final String RESOURCE_MIME_TYPE = "text/html;profile=mcp-app";

    private static final Logger log = LoggerFactory.getLogger(McpApps.class);

    private McpApps() {
    }

    public static Map<String, Object> getToolMeta(String resourceUri) {
        return Map.of("ui", Map.of("resourceUri", resourceUri));
    }

    public static List<McpServerFeatures.AsyncResourceSpecification> getResourceSpecifications(
        String resourceUri, String title, String description) {

        return createResourceSpecifications(resourceUri, title, description, null, List.of());
    }

    public static List<McpServerFeatures.AsyncResourceSpecification> getResourceSpecifications(
        String resourceUri, String title, String description, List<String> resourceDomains) {

        return createResourceSpecifications(resourceUri, title, description, null, resourceDomains);
    }

    public static List<McpServerFeatures.AsyncResourceSpecification> getResourceSpecifications(
        String resourceUri, String title, String description, @Nullable String publicUrl) {

        return createResourceSpecifications(resourceUri, title, description, publicUrl, List.of());
    }

    private static List<McpServerFeatures.AsyncResourceSpecification> createResourceSpecifications(
        String resourceUri, String title, String description, @Nullable String publicUrl,
        List<String> resourceDomains) {

        String name = resourceUri.substring(resourceUri.lastIndexOf('/') + 1);
        String classpathLocation = "mcp-apps/" + name + ".html";

        ClassLoader classLoader = McpApps.class.getClassLoader();

        if (classLoader.getResource(classpathLocation) == null) {
            log.warn(
                "MCP App HTML not found at classpath:{}; the {} resource will not be served. Build it via its "
                    + "Gradle task (npm run build:mcp-{} in client), then rebuild this module.",
                classpathLocation, resourceUri, name);

            return List.of();
        }

        String html;

        try (InputStream inputStream = classLoader.getResourceAsStream(classpathLocation)) {
            html = new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ioException) {
            throw new UncheckedIOException(ioException);
        }

        McpSchema.Resource.Builder resourceBuilder = McpSchema.Resource.builder(resourceUri, name)
            .title(title)
            .description(description)
            .mimeType(RESOURCE_MIME_TYPE);

        McpSchema.TextResourceContents.Builder textResourceContentsBuilder =
            McpSchema.TextResourceContents.builder(resourceUri, html)
                .mimeType(RESOURCE_MIME_TYPE);

        if (StringUtils.isNotBlank(publicUrl)) {
            String normalizedPublicUrl = publicUrl.strip()
                .replaceAll("/+$", "");

            String injectedHtml = html.replace(
                "<head>",
                "<head><script>window.__BYTECHEF_ICON_BASE_URL__="
                    + toJsStringLiteral(normalizedPublicUrl + "/icons") + ";</script>");

            Map<String, Object> uiMeta = toUiMeta(List.of(toOrigin(normalizedPublicUrl)));

            resourceBuilder.meta(uiMeta);

            textResourceContentsBuilder = McpSchema.TextResourceContents.builder(resourceUri, injectedHtml)
                .mimeType(RESOURCE_MIME_TYPE)
                .meta(uiMeta);
        } else if (!resourceDomains.isEmpty()) {
            Map<String, Object> uiMeta = toUiMeta(resourceDomains);

            resourceBuilder.meta(uiMeta);
            textResourceContentsBuilder.meta(uiMeta);
        }

        McpSchema.ReadResourceResult readResourceResult = McpSchema.ReadResourceResult.builder(
            List.of(textResourceContentsBuilder.build()))
            .build();

        return List.of(new McpServerFeatures.AsyncResourceSpecification(
            resourceBuilder.build(), (exchange, readResourceRequest) -> Mono.just(readResourceResult)));
    }

    private static String toJsStringLiteral(String value) {
        return "\"" + value.replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("<", "\\u003c") + "\"";
    }

    private static String toOrigin(String url) {
        URI uri = URI.create(url);

        return uri.getScheme() + "://" + uri.getAuthority();
    }

    private static Map<String, Object> toUiMeta(List<String> resourceDomains) {
        return Map.of("ui", Map.of("csp", Map.of("resourceDomains", List.copyOf(resourceDomains))));
    }
}

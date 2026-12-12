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

import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Context.Http.Configuration.ConfigurationBuilder;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.exception.ProviderException;
import java.net.URI;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public class AttachmentUtils {

    private static final Logger log = LoggerFactory.getLogger(AttachmentUtils.class);

    public static final long MAX_ATTACHMENT_SIZE = 25L * 1024 * 1024;

    private static final Duration DOWNLOAD_TIMEOUT = Duration.ofMinutes(1);
    private static final Map<String, String> FILE_EXTENSIONS = Map.ofEntries(
        Map.entry("application/pdf", "pdf"), Map.entry("audio/aac", "aac"), Map.entry("audio/amr", "amr"),
        Map.entry("audio/mp4", "m4a"), Map.entry("audio/mpeg", "mp3"), Map.entry("audio/ogg", "ogg"),
        Map.entry("image/gif", "gif"), Map.entry("image/jpeg", "jpg"), Map.entry("image/png", "png"),
        Map.entry("image/webp", "webp"), Map.entry("text/plain", "txt"), Map.entry("video/3gpp", "3gp"),
        Map.entry("video/mp4", "mp4"));

    private static final String HTML_MIME_TYPE = "text/html";

    private AttachmentUtils() {
    }

    public static Optional<FileEntry> download(
        Attachment attachment, Predicate<String> allowedHostPredicate, boolean authorized, Context context) {

        String filename = attachment.filename();
        String url = attachment.url();

        try {
            URI uri = URI.create(url);

            String host = uri.getHost();

            if (!"https".equalsIgnoreCase(uri.getScheme()) || host == null ||
                !allowedHostPredicate.test(host.toLowerCase(Locale.ROOT))) {

                log.warn("Skipping an attachment because its address is not on a host of the provider: {}", host);

                return Optional.empty();
            }

            Http.Response response = executeRequest(url, authorized, filename, context);

            int statusCode = response.getStatusCode();

            if (statusCode >= 300 && statusCode < 400) {
                URI location = uri.resolve(response.getFirstHeader("location"));

                if (!"https".equalsIgnoreCase(location.getScheme())) {
                    log.warn("Skipping an attachment because it redirects to an address without HTTPS");

                    return Optional.empty();
                }

                response = executeRequest(location.toString(), false, filename, context);

                statusCode = response.getStatusCode();
            }

            if (statusCode >= 300) {
                log.warn("Skipping an attachment because its download from {} answered {}", host, statusCode);

                return Optional.empty();
            }

            if (isUnexpectedWebPage(response, attachment.mimeType())) {
                log.warn(
                    "Skipping an attachment because {} answered with a web page instead of the file. Check the " +
                        "permissions of the connection",
                    host);

                return Optional.empty();
            }

            return Optional.ofNullable(response.getBody(FileEntry.class));
        } catch (RuntimeException runtimeException) {
            Class<?> exceptionClass = runtimeException.getClass();

            log.warn(
                "Skipping an attachment because its download failed: {}",
                runtimeException instanceof ProviderException ? runtimeException.getMessage()
                    : exceptionClass.getSimpleName());

            return Optional.empty();
        }
    }

    public static @Nullable String getFilename(
        @Nullable String filename, String defaultName, @Nullable String mimeType) {

        if (filename != null) {
            String name = filename.replaceAll("[\\\\/\\p{Cntrl}]", "_");

            if (name.lastIndexOf('.') > 0 && !name.endsWith(".")) {
                return name;
            }
        }

        if (mimeType == null) {
            return null;
        }

        String baseMimeType = mimeType.split(";")[0];

        String extension = FILE_EXTENSIONS.get(
            baseMimeType.trim()
                .toLowerCase(Locale.ROOT));

        return extension == null ? null : defaultName + "." + extension;
    }

    public static String getPlaceholder(String type, @Nullable String filename) {
        return filename == null || filename.isBlank() ? "[" + type + "]" : "[" + type + ": " + filename + "]";
    }

    public static boolean isTooLarge(@Nullable Object size) {
        return size instanceof Number number && number.longValue() > MAX_ATTACHMENT_SIZE;
    }

    private static boolean isUnexpectedWebPage(Http.Response response, @Nullable String mimeType) {
        String contentType = response.getFirstHeader("content-type");

        return contentType != null && contentType.startsWith(HTML_MIME_TYPE) && mimeType != null &&
            !mimeType.startsWith(HTML_MIME_TYPE);
    }

    private static Http.Response executeRequest(
        String url, boolean authorized, @Nullable String filename, Context context) {

        ConfigurationBuilder configurationBuilder = Http.responseType(Http.ResponseType.BINARY)
            .disableAuthorization(!authorized)
            .requestTimeout(DOWNLOAD_TIMEOUT);

        if (filename != null) {
            configurationBuilder.filename(filename);
        }

        return context.http(http -> http.get(url))
            .configuration(configurationBuilder)
            .execute();
    }

    public record Attachment(String url, @Nullable String filename, @Nullable String mimeType) {
    }
}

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

package com.bytechef.cli.command.embedded;

import com.bytechef.cli.core.config.CliConfig;
import com.bytechef.cli.core.config.Environment;
import com.bytechef.cli.core.config.Overrides;
import com.bytechef.cli.core.config.ProfileResolver;
import com.bytechef.cli.core.error.CliException;
import com.fasterxml.jackson.core.JsonLocation;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * @author Ivica Cardic
 */
final class EmbeddedSupport {

    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    static final String EMBEDDED_API_PATH = "/api/embedded/v1";

    private static final String FILE_PREFIX = "@";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final String STANDARD_INPUT = "-";

    private EmbeddedSupport() {
    }

    static CliConfig resolve(
        Path configPath, Map<String, String> environmentVariables, String profile, String host, String token,
        String environment) {

        return new ProfileResolver(configPath, environmentVariables).resolve(
            new Overrides(
                host, token, Environment.parse(environment, "--environment"), null, profile));
    }

    static <T> T required(T value, String description) {
        if (value == null) {
            throw new CliException(1, "ByteChef returned an empty response for " + description + ".");
        }

        return value;
    }

    static <T> T readBody(String data, Class<T> type) {
        return readBody(data, type, System.in);
    }

    static <T> T readBody(String data, Class<T> type, InputStream standardInput) {
        return parseBody(readData(data, standardInput), type);
    }

    static <T> T readCredentialBody(String data, Class<T> type, InputStream standardInput) {
        if (!data.startsWith(FILE_PREFIX) && !STANDARD_INPUT.equals(data)) {
            throw new CliException(
                1,
                "Pass --data as @path/to/file.json or - (standard input): this body can hold connection credentials.");
        }

        return readBody(data, type, standardInput);
    }

    @SuppressFBWarnings(
        value = "PATH_TRAVERSAL_IN", justification = "The data file path is supplied by the CLI user on purpose.")
    private static String readData(String data, InputStream standardInput) {
        try {
            if (STANDARD_INPUT.equals(data)) {
                return new String(standardInput.readAllBytes(), StandardCharsets.UTF_8);
            }

            if (data.startsWith(FILE_PREFIX)) {
                return Files.readString(Path.of(data.substring(1)));
            }
        } catch (IOException exception) {
            throw new CliException(1, "Could not read the --data " + (STANDARD_INPUT.equals(data)
                ? "standard input" : "file " + data.substring(1)) + ".");
        }

        return data;
    }

    private static <T> T parseBody(String json, Class<T> type) {
        T value;

        try {
            value = OBJECT_MAPPER.readValue(json, type);
        } catch (MismatchedInputException exception) {
            throw new CliException(1, "Invalid --data: " + describeMismatch(exception) + ".");
        } catch (JsonProcessingException exception) {
            JsonLocation location = exception.getLocation();

            throw new CliException(
                1, location == null ? "Invalid --data JSON."
                    : "Invalid --data JSON at line " + location.getLineNr() + ", column " + location.getColumnNr()
                        + ".");
        }

        if (value == null) {
            throw new CliException(1, "Invalid --data JSON: it is empty.");
        }

        return value;
    }

    private static String describeMismatch(MismatchedInputException exception) {
        String fieldPath = fieldPath(exception.getPath());

        if (exception instanceof UnrecognizedPropertyException) {
            return "unknown field '" + fieldPath + "'";
        }

        if (!fieldPath.isEmpty()) {
            return "field '" + fieldPath + "' does not have the expected type";
        }

        JsonLocation location = exception.getLocation();

        return location == null ? "the JSON does not have the expected structure"
            : "the JSON does not have the expected structure at line " + location.getLineNr() + ", column "
                + location.getColumnNr();
    }

    private static String fieldPath(List<JsonMappingException.Reference> references) {
        StringBuilder sb = new StringBuilder();

        for (JsonMappingException.Reference reference : references) {
            String fieldName = reference.getFieldName();

            if (fieldName != null) {
                if (!sb.isEmpty()) {
                    sb.append('.');
                }

                sb.append(fieldName);
            } else if (reference.getIndex() >= 0) {
                sb.append('[')
                    .append(reference.getIndex())
                    .append(']');
            }
        }

        return sb.toString();
    }
}

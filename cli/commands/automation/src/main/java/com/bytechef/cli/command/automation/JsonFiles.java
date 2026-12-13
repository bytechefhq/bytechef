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

package com.bytechef.cli.command.automation;

import com.bytechef.cli.core.error.CliException;
import com.fasterxml.jackson.core.JsonLocation;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * @author Ivica Cardic
 */
final class JsonFiles {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final String STANDARD_INPUT = "-";

    private JsonFiles() {
    }

    @SuppressFBWarnings(
        value = "PATH_TRAVERSAL_IN", justification = "The file path is supplied by the CLI user on purpose.")
    static <T> T read(String optionName, String file, InputStream standardInput, TypeReference<T> typeReference) {
        byte[] content;

        try {
            content = STANDARD_INPUT.equals(file) ? standardInput.readAllBytes() : Files.readAllBytes(Path.of(file));
        } catch (IOException exception) {
            throw new CliException(1, "Could not read the " + optionName + " file " + file + ".");
        }

        T value;

        try {
            value = OBJECT_MAPPER.readValue(content, typeReference);
        } catch (MismatchedInputException exception) {
            throw new CliException(1, "Invalid " + optionName + ": " + describeMismatch(exception) + ".");
        } catch (JsonProcessingException exception) {
            JsonLocation location = exception.getLocation();

            throw new CliException(
                1, location == null ? "Invalid JSON in " + optionName + "."
                    : "Invalid JSON in " + optionName + " at line " + location.getLineNr() + ", column "
                        + location.getColumnNr() + ".");
        } catch (IOException exception) {
            throw new CliException(1, "Could not read the " + optionName + " file " + file + ".");
        }

        if (value == null) {
            throw new CliException(1, "Invalid JSON in " + optionName + ": it is empty.");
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

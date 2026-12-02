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

package com.bytechef.cli.core.http;

import com.bytechef.cli.core.error.CliException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.ConnectException;
import java.net.UnknownHostException;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;
import java.nio.channels.UnresolvedAddressException;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * @author Ivica Cardic
 */
public final class HttpFailures {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final List<Class<? extends Throwable>> UNREACHABLE_CAUSES = List.of(
        ConnectException.class, UnknownHostException.class, UnresolvedAddressException.class,
        HttpConnectTimeoutException.class);

    private HttpFailures() {
    }

    public static CliException toCliException(int status, String exceptionMessage, String responseBody) {
        return toCliException(status, exceptionMessage, responseBody, null);
    }

    public static CliException toCliException(
        int status, String exceptionMessage, String responseBody, Throwable cause) {

        if (status == 0) {
            return noReply(exceptionMessage, cause);
        }

        if (status == UpgradeRequired.STATUS) {
            return UpgradeRequired.toCliException(responseBody);
        }

        String detail = detail(responseBody);

        if (status == 401) {
            return new CliException(2, "Authentication failed (HTTP 401)" + detail + ".");
        }

        if (status == 403) {
            return new CliException(2, "Not allowed (HTTP 403)" + detail + ".");
        }

        if (status == 404) {
            return new CliException(3, "Not found (HTTP 404)" + detail + ".");
        }

        return new CliException(1, "Request failed (HTTP " + status + ")" + detail + ".");
    }

    public static CliException noReply(String exceptionMessage, Throwable cause) {
        if (isUnreachable(cause)) {
            return new CliException(
                1, "Cannot reach ByteChef: " + Objects.requireNonNullElse(exceptionMessage, "no response") + ".");
        }

        return new CliException(
            1, "ByteChef gave no usable reply. The request may have reached ByteChef: check before retrying.");
    }

    public static CliException noUsableReply(String checkCommand) {
        return new CliException(
            1, "ByteChef gave no usable reply. The request may have reached ByteChef: run '" + checkCommand
                + "' before retrying.");
    }

    public static boolean isUnreachable(Throwable throwable) {
        return causedBy(throwable, UNREACHABLE_CAUSES);
    }

    public static boolean isTimedOut(Throwable throwable) {
        return causedBy(throwable, List.of(HttpTimeoutException.class));
    }

    static String detail(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            return "";
        }

        JsonNode errorNode;

        try {
            errorNode = OBJECT_MAPPER.readTree(responseBody);
        } catch (JsonProcessingException exception) {
            return "";
        }

        JsonNode detailNode = errorNode.path("detail");
        JsonNode codeNode = errorNode.path("code");
        JsonNode messageNode = errorNode.path("message");

        String detail = withoutTrailingPeriods(detailNode.asText(""));

        if (!detail.isEmpty()) {
            return ": " + detail;
        }

        String code = codeNode.asText("");
        String message = withoutTrailingPeriods(messageNode.asText(""));

        if (code.isEmpty() && message.isEmpty()) {
            return "";
        }

        if (code.isEmpty()) {
            return ": " + message;
        }

        if (message.isEmpty()) {
            return ": " + code;
        }

        return ": " + code + ": " + message;
    }

    private static boolean causedBy(Throwable throwable, List<Class<? extends Throwable>> causeTypes) {
        Set<Throwable> visited = new HashSet<>();
        Throwable current = throwable;

        while (current != null && visited.add(current)) {
            for (Class<? extends Throwable> causeType : causeTypes) {
                if (causeType.isInstance(current)) {
                    return true;
                }
            }

            current = current.getCause();
        }

        return false;
    }

    private static String withoutTrailingPeriods(String text) {
        String strippedText = text.strip();

        while (strippedText.endsWith(".")) {
            strippedText = strippedText.substring(0, strippedText.length() - 1);
        }

        return strippedText;
    }
}

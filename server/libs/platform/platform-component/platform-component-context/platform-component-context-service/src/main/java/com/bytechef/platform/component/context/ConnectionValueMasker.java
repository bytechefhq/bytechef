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

package com.bytechef.platform.component.context;

import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.component.definition.Authorization.ApplyResponse;
import com.bytechef.component.exception.ProviderException;
import com.bytechef.exception.AbstractErrorType;
import com.bytechef.exception.AbstractException;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ErrorType;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.component.ComponentConnection;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
class ConnectionValueMasker {

    static final String MASK = "***";
    static final int MAX_MATCH_LENGTH = 4_096;

    private static final Pattern ADDRESS_PATTERN = Pattern.compile(
        "(?i)^[a-z][a-z0-9+.:-]*://(?:([^/?#]*)@)?[^/?#]*([^?#]*)(?:\\?([^#]*))?.*$", Pattern.DOTALL);
    private static final int CHUNK_LENGTH = 200;
    private static final Set<String> COMMON_VALUES = Set.of(
        "basic", "bearer", "common", "default", "disabled", "enabled", "false", "header", "none", "null", "production",
        "public", "query_parameters", "sandbox", "true");
    private static final int GENERATED_VALUE_LENGTH = 16;
    private static final int MAX_AUTHORIZATION_VALUES = 20;
    private static final int MIN_BOUNDLESS_LENGTH = 8;
    private static final int MIN_SECRET_LENGTH = 4;
    private static final int MIN_VALUE_LENGTH = 6;
    private static final Pattern NAMED_VALUE_PATTERN = Pattern.compile("^[\\w.-]+=\"?([^\"]{4,})\"?,?$");
    private static final Set<String> PUBLIC_PARAMETERS = Set.of(
        "accountidentifier", "addto", "apidomain", "authorizationtype", "authorizationurl", "base", "baseuri",
        "baseurl", "companydomain", "database", "databasename", "datacenter", "deployment", "domain", "endpoint",
        "environment", "expiresat", "expiresin", "headerprefix", "host", "hostname", "hosturl", "instanceurl", "issuer",
        "location", "masterurl", "namespace", "port", "projecturl", "protocol", "proxyurl", "refreshurl", "region",
        "resource", "responsetype", "scope", "scopes", "serverurl", "shopname", "sitename", "subdomain",
        "tokenendpointauthmethod", "tokentype", "tokenurl", "uri", "url", "website");
    private static final Pattern PUBLIC_VALUE_PATTERN = Pattern.compile(
        "(?i)[a-z]+/[a-z0-9.+*-]+|\\d{4}-\\d{2}-\\d{2}|v?\\d+(?:\\.\\d+)+");
    private static final Pattern QUERY_PARAMETER_PATTERN = Pattern.compile("(?<=[?&])([^=&#?\\s]+)=[^&#?\\s]*");
    private static final Pattern REPEATED_MASK_PATTERN = Pattern.compile("(?:\\*{3}){2,}");
    private static final Pattern SECRET_NAME_PATTERN = Pattern.compile(
        "(?i)passw|passphrase|secret|token|key|auth|credential|cookie|signature|^value$|^pin$|^code$");

    private final Set<String> authorizationValues = new LinkedHashSet<>();
    private final Set<String> connectionValues = new LinkedHashSet<>();
    private final Set<String> headerNames = new HashSet<>();
    private volatile @Nullable Patterns patterns;
    private final Set<String> publicValues = new HashSet<>();
    private final Set<String> queryParameterNames = new HashSet<>();

    ConnectionValueMasker(@Nullable ComponentConnection componentConnection) {
        if (componentConnection != null) {
            Map<String, ?> parameters = componentConnection.getParameters();

            for (Map.Entry<String, ?> entry : parameters.entrySet()) {
                String name = entry.getKey();

                boolean publicParameter =
                    isPublicParameter(name) || (name.equals("key") && parameters.containsKey("value"));

                collectValues(name, entry.getValue(), publicParameter);
            }
        }
    }

    synchronized void addAuthorization(ApplyResponse applyResponse) {
        Map<String, List<String>> headers = applyResponse.getHeaders();
        Map<String, List<String>> queryParameters = applyResponse.getQueryParameters();

        for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
            String name = entry.getKey();

            headerNames.add(name.toLowerCase(Locale.ROOT));

            addAuthorizationValues(name, entry.getValue());
        }

        for (Map.Entry<String, List<String>> entry : queryParameters.entrySet()) {
            String name = entry.getKey();

            queryParameterNames.add(name);

            addAuthorizationValues(name, entry.getValue());
        }
    }

    String mask(String text) {
        Patterns currentPatterns = getPatterns();

        if (currentPatterns == null || text.isEmpty()) {
            return text;
        }

        String maskedText = maskBase64(currentPatterns.base64Pattern(), text);

        Pattern textPattern = currentPatterns.textPattern();

        Matcher textMatcher = textPattern.matcher(maskedText);

        maskedText = textMatcher.replaceAll(Matcher.quoteReplacement(MASK));

        if (maskedText.equals(text)) {
            return text;
        }

        Matcher repeatedMaskMatcher = REPEATED_MASK_PATTERN.matcher(maskedText);

        return repeatedMaskMatcher.replaceAll(Matcher.quoteReplacement(MASK));
    }

    Exception mask(Exception exception) {
        return (Exception) maskThrowable(exception);
    }

    synchronized Map<String, List<String>> maskHeaders(Map<String, List<String>> headers) {
        Map<String, List<String>> maskedHeaders = new LinkedHashMap<>();

        for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
            String name = entry.getKey();

            maskedHeaders.put(
                name, headerNames.contains(name.toLowerCase(Locale.ROOT)) ? List.of(MASK) : entry.getValue());
        }

        return maskedHeaders;
    }

    synchronized Map<String, List<String>> maskQueryParameters(Map<String, List<String>> queryParameters) {
        Map<String, List<String>> maskedQueryParameters = new LinkedHashMap<>();

        for (Map.Entry<String, List<String>> entry : queryParameters.entrySet()) {
            String name = entry.getKey();

            maskedQueryParameters.put(name, queryParameterNames.contains(name) ? List.of(MASK) : entry.getValue());
        }

        return maskedQueryParameters;
    }

    synchronized String maskQuery(String url) {
        Matcher queryParameterMatcher = QUERY_PARAMETER_PATTERN.matcher(url);

        return queryParameterMatcher.replaceAll(matchResult -> {
            String name = matchResult.group(1);

            return Matcher.quoteReplacement(
                queryParameterNames.contains(decode(name)) ? name + "=" + MASK : matchResult.group());
        });
    }

    private void addAuthorizationValues(String name, @Nullable List<String> values) {
        if (values == null) {
            return;
        }

        for (String value : values) {
            String credentials = getCredentials(value);

            if (publicValues.contains(credentials) || connectionValues.contains(credentials) ||
                !isMaskable(name, credentials) || matches(PUBLIC_VALUE_PATTERN, credentials)) {

                continue;
            }

            if (authorizationValues.add(credentials)) {
                if (authorizationValues.size() > MAX_AUTHORIZATION_VALUES) {
                    Iterator<String> iterator = authorizationValues.iterator();

                    iterator.next();
                    iterator.remove();
                }

                patterns = null;
            }
        }
    }

    private static void appendCharacter(StringBuilder sb, int codePoint) {
        String character = Character.toString(codePoint);

        if (codePoint < 128 && Character.isLetterOrDigit(codePoint)) {
            sb.append(character);

            return;
        }

        List<String> alternatives = new ArrayList<>();

        switch (character) {
            case "\"" -> alternatives.addAll(List.of("\\\"", "&quot;", "&#34;"));
            case "\\" -> alternatives.add("\\\\");
            case "/" -> alternatives.addAll(List.of("\\/", "_"));
            case "+" -> alternatives.add("-");
            case "&" -> alternatives.add("&amp;");
            case "<" -> alternatives.add("&lt;");
            case ">" -> alternatives.add("&gt;");
            case "'" -> alternatives.addAll(List.of("&#39;", "&apos;"));
            case " " -> alternatives.add("+");
            case "\n" -> alternatives.add("\\n");
            case "\r" -> alternatives.add("\\r");
            case "\t" -> alternatives.add("\\t");
            default -> {
            }
        }

        alternatives.add(character);

        sb.append("(?:");

        for (String alternative : alternatives) {
            sb.append(Pattern.quote(alternative));
            sb.append('|');
        }

        for (byte encodedByte : character.getBytes(StandardCharsets.UTF_8)) {
            sb.append("%(?:25)?");
            sb.append("%02x".formatted(encodedByte));
        }

        sb.append('|');

        for (char unit : character.toCharArray()) {
            sb.append("\\\\u");
            sb.append("%04x".formatted((int) unit));
        }

        sb.append(')');
    }

    private void collectAddressValues(String value) {
        Matcher addressMatcher = ADDRESS_PATTERN.matcher(value);

        if (!addressMatcher.matches()) {
            return;
        }

        String userInfo = addressMatcher.group(1);

        if (userInfo != null) {
            String[] credentials = userInfo.split(":", 2);

            if (credentials.length == 2) {
                collectValues("username", decode(credentials[0]), false);
                collectValues("password", decode(credentials[1]), false);
            } else {
                collectValues("token", decode(credentials[0]), false);
            }
        }

        String path = addressMatcher.group(2);

        for (String segment : path.split("/")) {

            if (isGenerated(segment)) {
                connectionValues.add(decode(segment));
            }
        }

        String query = addressMatcher.group(3);

        if (query != null) {
            for (String pair : query.split("&")) {
                String name = StringUtils.substringBefore(pair, "=");
                String queryValue = decode(StringUtils.substringAfter(pair, "="));

                if (isSecretName(name) || isGenerated(queryValue)) {
                    collectValues(name, queryValue, false);
                }
            }
        }
    }

    private void collectValues(String name, @Nullable Object value, boolean publicParameter) {
        if (value instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String nestedName = String.valueOf(entry.getKey());

                collectValues(nestedName, entry.getValue(), publicParameter || isPublicParameter(nestedName));
            }
        } else if (value instanceof Iterable<?> iterable) {
            for (Object item : iterable) {
                collectValues(name, item, publicParameter);
            }
        } else if (value instanceof String || value instanceof Number) {
            String text = StringUtils.trim(value.toString());

            collectAddressValues(text);

            if (publicParameter) {
                publicValues.add(text);
            } else if (isMaskable(name, text)) {
                connectionValues.add(text);

                for (String line : text.split("\\R")) {
                    if (line.length() >= GENERATED_VALUE_LENGTH) {
                        connectionValues.add(line.trim());
                    }
                }
            }
        }
    }

    private static Throwable copy(Throwable throwable, @Nullable String message, @Nullable Throwable cause) {
        return switch (throwable) {
            case ProviderException providerException -> copyProviderException(
                providerException, message, cause);
            case ExecutionException executionException -> new ExecutionException(
                message, cause, copyErrorType(executionException));
            case AbstractException abstractException -> new ConfigurationException(
                message, cause, copyErrorType(abstractException));
            case IllegalArgumentException ignored -> new IllegalArgumentException(message, cause);
            case IllegalStateException ignored -> new IllegalStateException(message, cause);
            case IOException ignored -> new IOException(message, cause);
            default -> {
                Class<?> throwableClass = throwable.getClass();

                yield new RuntimeException(throwableClass.getName() + ": " + message, cause);
            }
        };
    }

    private static ErrorType copyErrorType(AbstractException abstractException) {
        return new AbstractErrorType(abstractException.getEntityClass(), abstractException.getErrorKey()) {};
    }

    private static ProviderException copyProviderException(
        ProviderException providerException, @Nullable String message, @Nullable Throwable cause) {

        String retryAfter = providerException.getRetryAfter();
        boolean retryable = providerException.isRetryable();

        ProviderException maskedProviderException = new ProviderException(providerException.getStatusCode(), message) {

            @Override
            public String getRetryAfter() {
                return retryAfter;
            }

            @Override
            public boolean isRetryable() {
                return retryable;
            }
        };

        if (cause != null) {
            maskedProviderException.initCause(cause);
        }

        return maskedProviderException;
    }

    private static String decode(String value) {
        try {
            return URLDecoder.decode(value, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException illegalArgumentException) {
            return value;
        }
    }

    private static List<String> getBase64Fragments(String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        List<String> fragments = new ArrayList<>();

        int length = Math.min(bytes.length, 48);

        for (int offset = 0; offset < 3; offset++) {
            byte[] shiftedBytes = new byte[offset + length];

            System.arraycopy(bytes, 0, shiftedBytes, offset, length);

            String encodedValue = EncodingUtils.base64EncodeToString(shiftedBytes);

            fragments.add(encodedValue.substring((offset * 8 + 5) / 6, shiftedBytes.length * 8 / 6));
        }

        return fragments;
    }

    private static String getCredentials(@Nullable String value) {
        String credentials = StringUtils.trimToEmpty(value);

        int whitespaceIndex = credentials.lastIndexOf(' ');

        if (whitespaceIndex >= 0) {
            credentials = credentials.substring(whitespaceIndex + 1);
        }

        Matcher namedValueMatcher = NAMED_VALUE_PATTERN.matcher(credentials);

        return namedValueMatcher.matches() ? namedValueMatcher.group(1) : credentials;
    }

    private @Nullable Patterns getPatterns() {
        Patterns currentPatterns = patterns;

        if (currentPatterns != null) {
            return currentPatterns;
        }

        synchronized (this) {
            if (connectionValues.isEmpty() && authorizationValues.isEmpty()) {
                return null;
            }

            if (patterns == null) {
                Set<String> values = new LinkedHashSet<>(connectionValues);

                values.addAll(authorizationValues);

                patterns = Patterns.of(values);
            }

            return patterns;
        }
    }

    private static boolean isGenerated(String value) {
        return value.length() >= GENERATED_VALUE_LENGTH && StringUtils.containsAny(value, "0123456789") &&
            value.chars()
                .anyMatch(Character::isLetter);
    }

    private static boolean isMaskable(String name, String value) {
        int minimumLength = isSecretName(name) ? MIN_SECRET_LENGTH : MIN_VALUE_LENGTH;

        return value.length() >= minimumLength && !COMMON_VALUES.contains(value.toLowerCase(Locale.ROOT));
    }

    private static boolean isPublicParameter(String name) {
        String normalizedName = name.replaceAll("[_.\\-]", "");

        return PUBLIC_PARAMETERS.contains(normalizedName.toLowerCase(Locale.ROOT));
    }

    private static boolean isSecretName(String name) {
        Matcher secretNameMatcher = SECRET_NAME_PATTERN.matcher(name);

        return secretNameMatcher.find();
    }

    private static String maskBase64(Pattern base64Pattern, String text) {
        Matcher base64Matcher = base64Pattern.matcher(text);
        StringBuilder sb = new StringBuilder();
        int position = 0;

        while (base64Matcher.find(position)) {
            int start = base64Matcher.start();
            int end = base64Matcher.end();

            while (start > position && StringUtils.contains("+_-%", text.charAt(start - 1)) ||
                start > position && Character.isLetterOrDigit(text.charAt(start - 1))) {

                start--;
            }

            while (end < text.length() && (StringUtils.contains("+/_-%=", text.charAt(end)) ||
                Character.isLetterOrDigit(text.charAt(end)))) {

                end++;
            }

            sb.append(text, position, start);
            sb.append(MASK);

            position = end;
        }

        sb.append(text, position, text.length());

        return sb.toString();
    }

    private Throwable maskThrowable(Throwable throwable) {
        String message = throwable.getMessage();
        Throwable cause = throwable.getCause();

        String maskedMessage = message == null ? null : mask(message);
        Throwable maskedCause = cause == null ? null : maskThrowable(cause);

        if (StringUtils.equals(message, maskedMessage) && cause == maskedCause) {
            return throwable;
        }

        Throwable maskedThrowable = copy(throwable, maskedMessage, maskedCause);

        maskedThrowable.setStackTrace(throwable.getStackTrace());

        return maskedThrowable;
    }

    private static boolean matches(Pattern pattern, String value) {
        Matcher matcher = pattern.matcher(value);

        return matcher.matches();
    }

    private record Patterns(Pattern base64Pattern, Pattern textPattern) {

        private static Patterns of(Collection<String> values) {
            Set<String> textValues = new LinkedHashSet<>();
            Set<String> base64Values = new LinkedHashSet<>();

            for (String value : values) {
                textValues.addAll(Arrays.asList(split(value)));

                if (value.length() >= MIN_VALUE_LENGTH) {
                    base64Values.addAll(getBase64Fragments(value));

                    HexFormat hexFormat = HexFormat.of();

                    String hexValue = hexFormat.formatHex(value.getBytes(StandardCharsets.UTF_8));

                    textValues.addAll(Arrays.asList(split(hexValue)));
                }
            }

            return new Patterns(compile(base64Values, false), compile(textValues, true));
        }

        private static Pattern compile(Set<String> values, boolean bounded) {
            List<String> sortedValues = new ArrayList<>(values);

            sortedValues.sort(Comparator.comparingInt(String::length)
                .reversed());

            StringBuilder sb = new StringBuilder();

            for (String value : sortedValues) {
                boolean wholeWord = bounded && value.length() < MIN_BOUNDLESS_LENGTH;

                if (!sb.isEmpty()) {
                    sb.append('|');
                }

                if (wholeWord) {
                    sb.append("(?:(?<![\\p{L}\\p{N}])|(?<=%[0-9a-f]{2})|(?<=\\\\[nrt])|(?<=\\\\u[0-9a-f]{4}))");
                }

                value.codePoints()
                    .forEach(codePoint -> appendCharacter(sb, codePoint));

                if (wholeWord) {
                    sb.append("(?![\\p{L}\\p{N}])");
                }
            }

            return Pattern.compile(
                sb.isEmpty() ? "(?!)" : sb.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        }

        private static String[] split(String value) {
            int chunkCount = Math.max(1, value.length() / CHUNK_LENGTH);
            String[] chunks = new String[chunkCount];

            for (int i = 0; i < chunkCount; i++) {
                int end = i == chunkCount - 1 ? value.length() : (i + 1) * CHUNK_LENGTH;

                chunks[i] = value.substring(i * CHUNK_LENGTH, end);
            }

            return chunks;
        }
    }
}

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
import com.bytechef.platform.component.ComponentConnection;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.SequencedSet;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.io.JsonStringEncoder;

/**
 * @author Ivica Cardic
 */
class ConnectionValueMasker {

    static final String MASK = "***";

    private static final Pattern ADDRESS_CREDENTIALS_PATTERN = Pattern.compile("://([^/?#\\s]+)@");
    private static final int MAX_AUTHORIZATION_SECRETS = 20;
    private static final int MIN_SECRET_LENGTH = 4;
    private static final int MIN_UNBOUNDED_SECRET_LENGTH = 8;
    private static final Pattern PUBLIC_NAME_PATTERN = Pattern.compile(
        "(?i)public|fingerprint|prefix|expir|(?:ur[il]|id|name|type|method|scopes?|header|algorithm|size|count|limit|" +
            "tokens)$");
    private static final Pattern QUERY_PARAMETER_PATTERN = Pattern.compile("(?<=[?&])([^=&#?\\s]+)=([^&#?\\s]*)");
    private static final Pattern SCHEME_PATTERN = Pattern.compile("(?i)^(?:basic|bearer|token)\\s");
    private static final Pattern SECRET_NAME_PATTERN = Pattern.compile(
        "(?i)passw|passphrase|secret|token|key(?!space)|credential|cookie|connection_?string|auth(?:orization)?$|" +
            "^value$|^pin$|^code$");

    private final SequencedSet<String> authorizationSecrets = new LinkedHashSet<>();
    private final Set<String> connectionSecrets = new HashSet<>();
    private final Set<String> headerNames = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    private int maxSecretLength;
    private @Nullable Pattern pattern;
    private final Set<String> publicValues = new HashSet<>();
    private final Set<String> queryParameterNames = new HashSet<>();

    ConnectionValueMasker(@Nullable ComponentConnection componentConnection) {
        if (componentConnection != null) {
            Map<String, ?> parameters = componentConnection.getParameters();

            collectValues(parameters);
            collectBasicCredentials(parameters.get("username"), parameters.get("password"));
            collectBasicCredentials(parameters.get("clientId"), parameters.get("clientSecret"));
        }

        compilePattern();
    }

    synchronized void addAuthorization(ApplyResponse applyResponse) {
        Map<String, List<String>> headers = applyResponse.getHeaders();
        Map<String, List<String>> queryParameters = applyResponse.getQueryParameters();

        headerNames.addAll(headers.keySet());
        queryParameterNames.addAll(queryParameters.keySet());

        addAuthorizationSecrets(headers);
        addAuthorizationSecrets(queryParameters);
    }

    synchronized String cut(String text, int maxLength) {
        if (text.length() <= maxLength) {
            return text;
        }

        int windowStart = Math.max(0, maxLength - maxSecretLength);

        if (pattern != null) {
            Matcher matcher = pattern.matcher(
                text.substring(windowStart, Math.min(text.length(), maxLength + maxSecretLength)));

            while (matcher.find()) {
                if (windowStart + matcher.start() < maxLength && windowStart + matcher.end() > maxLength) {
                    return text.substring(0, windowStart + matcher.start());
                }
            }
        }

        return text.substring(0, maxLength);
    }

    synchronized String mask(String text) {
        if (pattern == null) {
            return text;
        }

        Matcher matcher = pattern.matcher(text);

        return matcher.replaceAll(Matcher.quoteReplacement(MASK));
    }

    ProviderException mask(ProviderException providerException) {
        String message = providerException.getMessage();

        if (message == null) {
            return providerException;
        }

        String maskedMessage = mask(message);

        return maskedMessage.equals(message) ? providerException : providerException.withMessage(maskedMessage);
    }

    synchronized Map<String, List<String>> maskHeaders(Map<String, List<String>> headers) {
        return maskEntries(headers, headerNames);
    }

    synchronized Map<String, List<String>> maskQueryParameters(Map<String, List<String>> queryParameters) {
        return maskEntries(queryParameters, queryParameterNames);
    }

    synchronized String maskQuery(String url) {
        Matcher queryParameterMatcher = QUERY_PARAMETER_PATTERN.matcher(url);

        return queryParameterMatcher.replaceAll(matchResult -> {
            String name = matchResult.group(1);

            return Matcher.quoteReplacement(
                queryParameterNames.contains(decode(name)) ? name + "=" + MASK : matchResult.group());
        });
    }

    private void addAuthorizationSecrets(Map<String, List<String>> entries) {
        boolean added = false;

        for (Map.Entry<String, List<String>> entry : entries.entrySet()) {
            for (String value : entry.getValue()) {
                Matcher schemeMatcher = SCHEME_PATTERN.matcher(value);

                if (!schemeMatcher.find() && !isSecretName(entry.getKey())) {
                    continue;
                }

                String secret = value.contains(" ") ? StringUtils.substringAfter(value, " ") : value;

                if (!publicValues.contains(secret) && !connectionSecrets.contains(secret)) {
                    added |= authorizationSecrets.add(secret);
                }
            }
        }

        while (authorizationSecrets.size() > MAX_AUTHORIZATION_SECRETS) {
            authorizationSecrets.removeFirst();
        }

        if (added) {
            compilePattern();
        }
    }

    private void collectAddressSecrets(String value) {
        Matcher credentialsMatcher = ADDRESS_CREDENTIALS_PATTERN.matcher(value);

        while (credentialsMatcher.find()) {
            String credentials = credentialsMatcher.group(1);

            connectionSecrets.add(
                decode(credentials.contains(":") ? StringUtils.substringAfter(credentials, ":") : credentials));
        }

        if (value.contains("://")) {
            Matcher queryParameterMatcher = QUERY_PARAMETER_PATTERN.matcher(value);

            while (queryParameterMatcher.find()) {
                if (isSecretName(queryParameterMatcher.group(1))) {
                    connectionSecrets.add(decode(queryParameterMatcher.group(2)));
                }
            }
        }
    }

    private void collectBasicCredentials(@Nullable Object username, @Nullable Object password) {
        if (username != null && password != null) {
            connectionSecrets.add(EncodingUtils.base64EncodeToString(username + ":" + password));
        }
    }

    private void collectValues(Map<?, ?> parameters) {
        for (Map.Entry<?, ?> entry : parameters.entrySet()) {
            String name = String.valueOf(entry.getKey());

            if (entry.getValue() instanceof Map<?, ?> map) {
                collectValues(map);
            } else if (entry.getValue() instanceof String || entry.getValue() instanceof Number) {
                String value = StringUtils.trim(String.valueOf(entry.getValue()));

                collectAddressSecrets(value);

                if (isSecretName(name) && !(name.equals("key") && parameters.containsKey("value"))) {
                    connectionSecrets.add(value);
                } else {
                    publicValues.add(value);
                }
            }
        }
    }

    private void compilePattern() {
        List<String> forms = Stream.concat(connectionSecrets.stream(), authorizationSecrets.stream())
            .filter(secret -> secret.length() >= MIN_SECRET_LENGTH)
            .flatMap(ConnectionValueMasker::getForms)
            .distinct()
            .sorted(Comparator.comparingInt(String::length)
                .reversed())
            .toList();

        if (!forms.isEmpty()) {
            String longestForm = forms.getFirst();

            maxSecretLength = longestForm.length();
            pattern = Pattern.compile(
                forms.stream()
                    .map(ConnectionValueMasker::toExpression)
                    .collect(Collectors.joining("|")),
                Pattern.CASE_INSENSITIVE);
        }
    }

    private static String decode(String value) {
        try {
            return URLDecoder.decode(value, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException exception) {
            return value;
        }
    }

    private static Stream<String> getForms(String secret) {
        JsonStringEncoder jsonStringEncoder = JsonStringEncoder.getInstance();

        String jsonEscapedSecret = String.valueOf(jsonStringEncoder.quoteAsCharArray(secret));
        String urlEncodedSecret = EncodingUtils.urlEncode(secret);

        return Stream.of(secret, jsonEscapedSecret, urlEncodedSecret, urlEncodedSecret.replace("+", "%20"));
    }

    private static boolean isSecretName(String name) {
        Matcher secretNameMatcher = SECRET_NAME_PATTERN.matcher(name);
        Matcher publicNameMatcher = PUBLIC_NAME_PATTERN.matcher(name);

        return secretNameMatcher.find() && !publicNameMatcher.find();
    }

    private static Map<String, List<String>> maskEntries(Map<String, List<String>> entries, Set<String> names) {
        Map<String, List<String>> maskedEntries = new LinkedHashMap<>();

        for (Map.Entry<String, List<String>> entry : entries.entrySet()) {
            String name = entry.getKey();

            maskedEntries.put(name, names.contains(name) ? List.of(MASK) : entry.getValue());
        }

        return maskedEntries;
    }

    private static String toExpression(String form) {
        String expression = Pattern.quote(form);

        return form.length() < MIN_UNBOUNDED_SECRET_LENGTH ? "(?<!\\w)" + expression + "(?!\\w)" : expression;
    }
}

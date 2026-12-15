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

package com.bytechef.commons.util;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.apache.commons.lang3.StringUtils;

/**
 * @author Igor Beslic
 * @author Ivica Cardic
 */
public class ObfuscateUtils {

    private static final Set<String> SECURITY_INSENSITIVE_KEYS;
    private static final Set<String> SECURITY_SENSITIVE_KEYS;
    private static final List<String> SECURITY_SENSITIVE_KEY_SUFFIXES = List.of(
        "password", "passwd", "secret", "token", "apikey", "apitoken", "authorization", "privatekey", "credentials",
        "credential", "passphrase", "secretkey", "accesskey");

    static {
        Set<String> insensitiveKeys = new HashSet<>(
            Set.of(
                "addTo", "authorizationType", "authorizationUrl", "base", "baseUri", "baseUrl", "bucketName",
                "clientId", "collection", "collectionName", "companyDomain", "companyId", "connectionString",
                "containerName", "contactPoints", "cryptoProtocol", "database", "databaseName", "datacenter",
                "deployment", "dimensions", "distanceType", "domain", "embeddingDimension", "endpoint", "headerPrefix",
                "host", "indexName", "initializeSchema", "instance_url", "keyPrefix", "keyspace", "optimization",
                "organization_id", "port", "protocol", "publicEndpoint", "refreshUrl", "region", "schemaName",
                "scopeName", "scopes", "serverUrl", "shopName", "similarity", "siteName", "subdomain", "table",
                "tableName", "timeToLive", "tokenUrl", "uri", "url", "username", "website"));

        SECURITY_INSENSITIVE_KEYS = Collections.unmodifiableSet(insensitiveKeys);

        Set<String> sensitiveKeys = new HashSet<>(Set.of("password"));

        SECURITY_SENSITIVE_KEYS = Collections.unmodifiableSet(sensitiveKeys);
    }

    private ObfuscateUtils() {
    }

    /**
     * Tells by its name whether a key holds a secret, such as {@code client_secret}, {@code accessToken} or
     * {@code x-api-key}.
     *
     * @param key the name of the key
     * @return true if values stored under the key must not be shown
     */
    public static boolean isSensitiveKey(String key) {
        String lowerCaseKey = key.toLowerCase(Locale.ROOT);
        String withoutUnderscores = lowerCaseKey.replace("_", "");
        String normalizedKey = withoutUnderscores.replace("-", "");

        return SECURITY_SENSITIVE_KEY_SUFFIXES.stream()
            .anyMatch(normalizedKey::endsWith);
    }

    /**
     * Obfuscates original string value. Argument maxLength value may be used to influence the length of new obfuscated
     * string. Argument visibleLength may be used to leave the portion unobfuscated. It can be used as a hint.
     *
     * @param string        value to obfuscate
     * @param maxLength     maximum length of obfuscated value
     * @param visibleLength maximum number of unobfuscated characters
     * @return obfuscated value
     */
    public static String obfuscate(String string, int maxLength, int visibleLength) {
        if (!StringUtils.isEmpty(string)) {
            if (string.length() > maxLength) {
                string = string.substring(string.length() - maxLength);
            }

            string =
                ".".repeat(maxLength) + string.substring(string.length() - Math.min(string.length(), visibleLength));
        }

        return string;
    }

    /**
     * Obfuscates values stored in the map. Arguments maxLength and visibleLength operate as described in
     * {@link #obfuscate(String, int, int)} method.
     *
     * @param map           the map with values to obfuscate
     * @param maxLength     maximum length of obfuscated value
     * @param visibleLength maximum number of unobfuscated characters
     * @return new hash map with obfuscated values
     */
    public static Map<String, Object> toObfuscatedMap(Map<String, Object> map, int maxLength, int visibleLength) {

        Map<String, Object> obfuscatedMap = new HashMap<>();

        map.forEach(
            (key, valueIn) -> {
                obfuscatedMap.computeIfAbsent(
                    key, k -> {
                        if (SECURITY_INSENSITIVE_KEYS.contains(key)) {
                            return String.valueOf(valueIn);
                        }

                        int secureVisibleLength = getSecureVisibleLength(key, visibleLength);

                        return obfuscate(String.valueOf(valueIn), maxLength, secureVisibleLength);
                    });

            });

        return obfuscatedMap;
    }

    /**
     * Returns secure number of the visible characters depending on the nature of the key. Keys like password point to
     * very sensitive value. In that case visible length is always 0.
     *
     * @param keyName               name of the key
     * @param expectedVisibleLength the visible length requested by the caller
     * @return secure visible length
     */
    private static int getSecureVisibleLength(String keyName, int expectedVisibleLength) {
        if (SECURITY_SENSITIVE_KEYS.contains(keyName)) {
            return 0;
        }

        return expectedVisibleLength;
    }

}

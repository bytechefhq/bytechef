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

package com.bytechef.platform.component.jdbc.util;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @author Ivica Cardic
 */
public class JdbcUrlUtils {

    public static final String MARIADB_URL_PREFIX = "jdbc:mariadb:";
    public static final String MYSQL_URL_PREFIX = "jdbc:mysql:";
    public static final String ORACLE_URL_PREFIX = "jdbc:oracle:thin:";
    public static final String POSTGRESQL_URL_PREFIX = "jdbc:postgresql:";

    private static final Map<String, Set<String>> ALLOWED_OPTIONS = Map.of(
        MARIADB_URL_PREFIX,
        Set.of(
            "allowmultiqueries", "allowpublickeyretrieval", "connectiontimezone", "connecttimeout",
            "createdatabaseifnotexist", "forceconnectiontimezonetosession", "rewritebatchedstatements",
            "sockettimeout", "sslmode", "tcpkeepalive", "timezone", "tinyint1isbit", "trustservercertificate",
            "usebulkstmts", "useserverprepstmts", "usessl"),
        MYSQL_URL_PREFIX,
        Set.of(
            "allowmultiqueries", "allowpublickeyretrieval", "autoreconnect", "cacheprepstmts", "characterencoding",
            "connectioncollation", "connectiontimezone", "connecttimeout", "createdatabaseifnotexist",
            "defaultfetchsize", "forceconnectiontimezonetosession", "noaccesstoprocedurebodies",
            "nullcatalogmeanscurrent", "prepstmtcachesize", "prepstmtcachesqllimit", "requiressl",
            "rewritebatchedstatements", "servertimezone", "sockettimeout", "sslmode", "tcpkeepalive",
            "tinyint1isbit", "tlsversions", "usecursorfetch", "useinformationschema", "uselegacydatetimecode",
            "useserverprepstmts", "usessl", "useunicode", "verifyservercertificate", "zerodatetimebehavior"),
        POSTGRESQL_URL_PREFIX,
        Set.of(
            "applicationname", "binarytransfer", "channel_binding", "channelbinding", "connecttimeout",
            "currentschema", "defaultrowfetchsize", "gssencmode", "loggerlevel", "logintimeout", "options",
            "preferquerymode", "preparedstatementcachequeries", "preparethreshold", "readonly",
            "rewritebatchedinserts", "sockettimeout", "ssl", "sslmode", "stringtype", "targetservertype",
            "tcpkeepalive"));

    private static final Set<String> ALLOWED_ORACLE_DESCRIPTOR_KEYS = Set.of(
        "address", "address_list", "connect_data", "connect_timeout", "description", "description_list", "failover",
        "host", "load_balance", "port", "protocol", "retry_count", "retry_delay", "security", "server",
        "service_name", "sid", "ssl_server_cert_dn", "ssl_server_dn_match", "transport_connect_timeout");

    private static final Pattern DATABASE_PATTERN = Pattern.compile("[^/?&#;()=\\\\\\p{Cntrl}]*");
    private static final Pattern HOSTS_PATTERN = Pattern.compile("[\\w.:,\\[\\]-]+");
    private static final Pattern OPTIONS_PATTERN = Pattern.compile("[^#;\\p{Cntrl}]*");
    private static final Pattern ORACLE_ADDRESS_PATTERN = Pattern.compile(
        "(?:(?:tcps?:)?//)?(?!(?:ldaps?|config-\\w+):)[\\w.,\\[\\]-]+(?::[\\w.$#-]+){0,2}(?:/[\\w.$#-]+(?::\\w+)?)?",
        Pattern.CASE_INSENSITIVE);
    private static final Pattern ORACLE_DESCRIPTOR_TOKEN_PATTERN = Pattern.compile(
        "\\G\\s*(?:\\)|\\(\\s*(\\w+)\\s*=\\s*(\"[^\"]*+\"|[^()\"=]*+))");

    private static final List<String> URL_PREFIXES = List.of(
        MARIADB_URL_PREFIX, MYSQL_URL_PREFIX, ORACLE_URL_PREFIX, POSTGRESQL_URL_PREFIX);

    public static String validateUrl(String url) {
        String urlPrefix = URL_PREFIXES.stream()
            .filter(url::startsWith)
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException("The JDBC URL is not of a supported database"));

        return validateUrl(url, urlPrefix);
    }

    public static String validateUrl(String url, String urlPrefix) {
        if (!url.startsWith(urlPrefix)) {
            throw new IllegalArgumentException("The JDBC URL must start with " + urlPrefix);
        }

        String address = url.substring(urlPrefix.length());

        if (urlPrefix.equals(ORACLE_URL_PREFIX)) {
            validateOracleAddress(address);
        } else {
            validateAddress(address, ALLOWED_OPTIONS.get(urlPrefix));
        }

        return url;
    }

    private static void validateAddress(String address, Set<String> allowedOptions) {
        int optionsIndex = address.indexOf('?');

        String location = optionsIndex < 0 ? address : address.substring(0, optionsIndex);
        String options = optionsIndex < 0 ? "" : address.substring(optionsIndex + 1);

        if (!isValidLocation(location) || !matches(OPTIONS_PATTERN, options)) {
            throw new IllegalArgumentException("The JDBC URL has an invalid host, port or database");
        }

        for (String option : options.split("&")) {
            if (option.isEmpty()) {
                continue;
            }

            String name = option.split("=", 2)[0];

            if (!allowedOptions.contains(name.toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException("The JDBC URL option '" + name + "' is not supported");
            }
        }
    }

    private static boolean isValidLocation(String location) {
        if (!location.startsWith("//")) {
            return false;
        }

        int databaseIndex = location.indexOf('/', 2);

        String hosts = databaseIndex < 0 ? location.substring(2) : location.substring(2, databaseIndex);
        String database = databaseIndex < 0 ? "" : location.substring(databaseIndex + 1);

        return matches(HOSTS_PATTERN, hosts) && matches(DATABASE_PATTERN, database);
    }

    private static boolean matches(Pattern pattern, String value) {
        Matcher matcher = pattern.matcher(value);

        return matcher.matches();
    }

    private static void validateOracleAddress(String address) {
        if (address.startsWith("@")) {
            String target = address.substring(1);

            Matcher matcher = ORACLE_ADDRESS_PATTERN.matcher(target);

            if (matcher.matches() || isValidOracleDescriptor(target)) {
                return;
            }
        }

        throw new IllegalArgumentException("The JDBC URL has an invalid or unsupported Oracle address");
    }

    private static boolean isValidOracleDescriptor(String descriptor) {
        Matcher matcher = ORACLE_DESCRIPTOR_TOKEN_PATTERN.matcher(descriptor);

        int end = 0;

        while (matcher.find()) {
            end = matcher.end();

            String key = matcher.group(1);

            if (key == null) {
                continue;
            }

            String lowerCaseKey = key.toLowerCase(Locale.ROOT);

            if (!ALLOWED_ORACLE_DESCRIPTOR_KEYS.contains(lowerCaseKey)) {
                return false;
            }

            String value = matcher.group(2);

            if (lowerCaseKey.equals("protocol") && !isTcpProtocol(value.strip())) {
                return false;
            }
        }

        String remainder = descriptor.substring(end);

        return end > 0 && remainder.isBlank();
    }

    private static boolean isTcpProtocol(String protocol) {
        return protocol.equalsIgnoreCase("tcp") || protocol.equalsIgnoreCase("tcps");
    }

    private JdbcUrlUtils() {
    }
}

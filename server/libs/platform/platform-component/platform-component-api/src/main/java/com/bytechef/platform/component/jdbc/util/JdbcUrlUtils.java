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
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;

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
            "allowmultiqueries", "allowpublickeyretrieval", "autoreconnect", "characterencoding",
            "connectiontimezone", "connecttimeout", "createdatabaseifnotexist", "forceconnectiontimezonetosession",
            "password", "rewritebatchedstatements", "servertimezone", "sessionvariables", "sockettimeout", "sslmode",
            "tcpkeepalive", "timezone", "tinyint1isbit", "trustservercertificate", "usebulkstmts", "user",
            "useserverprepstmts", "usessl", "useunicode"),
        MYSQL_URL_PREFIX,
        Set.of(
            "allowmultiqueries", "allowpublickeyretrieval", "autoreconnect", "cacheprepstmts",
            "cacheserverconfiguration", "characterencoding", "connectioncollation", "connectiontimezone",
            "connecttimeout", "createdatabaseifnotexist", "defaultfetchsize", "enabledtlsprotocols",
            "forceconnectiontimezonetosession", "maxreconnects", "noaccesstoprocedurebodies",
            "nullcatalogmeanscurrent", "password", "prepstmtcachesize", "prepstmtcachesqllimit", "requiressl",
            "rewritebatchedstatements", "servertimezone", "sessionvariables", "sockettimeout", "sslmode",
            "tcpkeepalive", "tinyint1isbit", "tlsversions", "useaffectedrows", "usecursorfetch",
            "useinformationschema", "uselegacydatetimecode", "user", "useserverprepstmts", "usessl", "useunicode",
            "verifyservercertificate", "zerodatetimebehavior"),
        POSTGRESQL_URL_PREFIX,
        Set.of(
            "applicationname", "assumeminserverversion", "autosave", "binarytransfer", "channel_binding",
            "channelbinding", "connecttimeout", "currentschema", "defaultrowfetchsize", "gssencmode",
            "hostrecheckseconds", "loadbalancehosts", "loggerlevel", "logintimeout", "options", "password",
            "preferquerymode", "preparedstatementcachequeries", "preparethreshold", "readonly",
            "rewritebatchedinserts", "sockettimeout", "ssl", "sslmode", "sslnegotiation", "sslrootcert", "stringtype",
            "targetservertype", "tcpkeepalive", "user"));

    private static final Set<String> ALLOWED_ORACLE_DESCRIPTOR_KEYS = Set.of(
        "address", "address_list", "connect_data", "connect_timeout", "description", "description_list", "enable",
        "expire_time", "failover", "failover_mode", "host", "instance_name", "load_balance", "method", "port",
        "protocol", "retry_count", "retry_delay", "sdu", "security", "server", "service_name", "sid",
        "ssl_server_cert_dn", "ssl_server_dn_match", "transport_connect_timeout", "type", "ur");

    private static final Pattern CERTIFICATE_PATH_PATTERN = Pattern.compile("[\\w./-]+\\.(pem|crt|cer)");
    private static final Pattern DATABASE_PATTERN = Pattern.compile("[^/?&#;()=\\\\\\p{Cntrl}]*");
    private static final Pattern HOSTS_PATTERN = Pattern.compile("[\\w\\[][\\w.:,\\[\\]-]*");
    private static final Pattern OPTION_NAME_PATTERN = Pattern.compile("\\w+");
    private static final Pattern OPTIONS_PATTERN = Pattern.compile("[^#;()\\p{Cntrl}]*");
    private static final Pattern ORACLE_ADDRESS_PATTERN = Pattern.compile(
        "(?:(?:tcps?:)?//)?(?!(?:ldaps?|config-\\w+):)[\\w.:,\\[\\]$#-]+(?:/[\\w.:$#-]+){0,2}",
        Pattern.CASE_INSENSITIVE);
    private static final Pattern ORACLE_DESCRIPTOR_TOKEN_PATTERN = Pattern.compile(
        "\\G\\s*(?:\\)|\\(\\s*(\\w+)\\s*=\\s*(\"[^()\"'\\\\?#]*+\"|[^()\"'\\\\?#=]*+))");

    private static final String PERMIT_MYSQL_SCHEME = "permitMysqlScheme";

    private static final String SSL_ROOT_CERT = "sslrootcert";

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
        if (Strings.CI.contains(address, PERMIT_MYSQL_SCHEME)) {
            throw new IllegalArgumentException("The JDBC URL must not contain " + PERMIT_MYSQL_SCHEME);
        }

        int optionsIndex = address.indexOf('?');

        String location = optionsIndex < 0 ? address : address.substring(0, optionsIndex);
        String options = optionsIndex < 0 ? "" : address.substring(optionsIndex + 1);

        if (!isValidLocation(location)) {
            throw new IllegalArgumentException("The JDBC URL has an invalid host, port or database");
        }

        if (!matches(OPTIONS_PATTERN, options)) {
            throw new IllegalArgumentException("The JDBC URL has invalid options");
        }

        for (String option : options.split("&")) {
            if (option.isEmpty()) {
                continue;
            }

            validateOption(option, allowedOptions);
        }
    }

    private static void validateOption(String option, Set<String> allowedOptions) {
        String name = StringUtils.substringBefore(option, "=");

        if (!matches(OPTION_NAME_PATTERN, name)) {
            throw new IllegalArgumentException("The JDBC URL has an invalid option");
        }

        String lowerCaseName = name.toLowerCase(Locale.ROOT);

        if (!allowedOptions.contains(lowerCaseName)) {
            throw new IllegalArgumentException("The JDBC URL option '" + name + "' is not supported");
        }

        if (lowerCaseName.equals(SSL_ROOT_CERT) &&
            !matches(CERTIFICATE_PATH_PATTERN, StringUtils.substringAfter(option, "="))) {

            throw new IllegalArgumentException(
                "The JDBC URL option '" + name + "' must be the path of a .pem, .crt or .cer file");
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

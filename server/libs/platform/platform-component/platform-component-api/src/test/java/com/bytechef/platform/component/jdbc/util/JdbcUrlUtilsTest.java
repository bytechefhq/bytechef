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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class JdbcUrlUtilsTest {

    @ParameterizedTest
    @ValueSource(strings = {
        "jdbc:postgresql://localhost:5432/postgres",
        "jdbc:postgresql://localhost/postgres",
        "jdbc:postgresql://[::1]:5432/postgres",
        "jdbc:postgresql://db_1:5432,db-2.example.com:5432/my-db?targetServerType=primary",
        "jdbc:postgresql://db.example.com/app?sslmode=require&channel_binding=require",
        "jdbc:postgresql://localhost:5432/test?loggerLevel=OFF&options=-c%20enable_sort%3Doff",
        "jdbc:mysql://localhost:3306/shop?useSSL=true&serverTimezone=UTC",
        "jdbc:mariadb://localhost:3306/mydb?sslMode=verify-full",
        "jdbc:oracle:thin:@localhost:1521/FREEPDB1",
        "jdbc:oracle:thin:@localhost:1521:XE",
        "jdbc:oracle:thin:@localhost:XE",
        "jdbc:oracle:thin:@//localhost:1521/db.example.com",
        "jdbc:oracle:thin:@tcps://db.example.com:1522/service_high",
        "jdbc:oracle:thin:@(description= (retry_count=20)(retry_delay=3)" +
            "(address=(protocol=tcps)(port=1522)(host=adb.eu-zurich-1.oraclecloud.com))" +
            "(connect_data=(service_name=abc_high.adb.oraclecloud.com))" +
            "(security=(ssl_server_dn_match=yes)(ssl_server_cert_dn=\"CN=adb.oraclecloud.com, O=Oracle\")))"
    })
    void testValidateUrl(String url) {
        assertThat(JdbcUrlUtils.validateUrl(url)).isEqualTo(url);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "",
        "jdbc:h2:mem:test",
        "jdbc:duckdb:",
        " jdbc:postgresql://localhost/postgres",
        "JDBC:H2:mem:test",
        "jdbc:postgresql:postgres",
        "jdbc:postgresql:///postgres",
        "jdbc:mysql:loadbalance://localhost/shop",
        "jdbc:mysql://address=(host=localhost)(allowLoadLocalInfile=true)/shop",
        "jdbc:mysql://(host=localhost,allowLoadLocalInfile=true)/shop",
        "jdbc:mysql://localhost/shop#fragment",
        "jdbc:mariadb://localhost/a/b",
        "jdbc:oracle:oci:@localhost:1521/FREEPDB1",
        "jdbc:oracle:thin:scott/tiger@localhost:1521/FREEPDB1",
        "jdbc:oracle:thin:@ldap://localhost:389/cn",
        "jdbc:oracle:thin:@ldap:389:cn",
        "jdbc:oracle:thin:@config-file://config.json",
        "jdbc:oracle:thin:@config-https://localhost/config",
        "jdbc:oracle:thin:@localhost:1521/FREEPDB1?TNS_ADMIN=/tmp",
        "jdbc:oracle:thin:@(description=(address=(protocol=beq)(host=localhost))(connect_data=(sid=XE)))",
        "jdbc:oracle:thin:@(description=(address=(protocol=tcp)(program=test))(connect_data=(sid=XE)))",
        "jdbc:oracle:thin:@(description=(address=(protocol=tcp)(host=localhost)))trailing"
    })
    void testValidateUrlRejectsAddress(String url) {
        assertThatThrownBy(() -> JdbcUrlUtils.validateUrl(url)).isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "jdbc:postgresql://localhost/postgres?socketFactory=test",
        "jdbc:postgresql://localhost/postgres?sslmode=require&sslfactory=test",
        "jdbc:postgresql://localhost/postgres?sslmode=require&socket%46actory=test",
        "jdbc:mysql://localhost/shop?allowLoadLocalInfile=true",
        "jdbc:mysql://localhost/shop?ALLOWLOADLOCALINFILE=true",
        "jdbc:mysql://localhost/shop?useSSL=true& allowLoadLocalInfile=true",
        "jdbc:mysql://localhost/shop?queryInterceptors=test",
        "jdbc:mariadb://localhost/mydb?allowLocalInfile=true"
    })
    void testValidateUrlRejectsOption(String url) {
        assertThatThrownBy(() -> JdbcUrlUtils.validateUrl(url))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("option");
    }

    @Test
    void testValidateUrlRejectsOtherDatabase() {
        assertThatThrownBy(
            () -> JdbcUrlUtils.validateUrl("jdbc:mysql://localhost/shop", JdbcUrlUtils.POSTGRESQL_URL_PREFIX))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(JdbcUrlUtils.POSTGRESQL_URL_PREFIX);
    }
}

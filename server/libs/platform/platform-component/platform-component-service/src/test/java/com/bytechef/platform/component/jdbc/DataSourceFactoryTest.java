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

package com.bytechef.platform.component.jdbc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
public class DataSourceFactoryTest {

    private static final String MYSQL_URL_TEMPLATE = "jdbc:mysql://{host}:{port}/{database}";
    private static final String ORACLE_URL_TEMPLATE = "jdbc:oracle:thin:@{host}:{port}:{database}";

    @Test
    public void testGetDataSource() {
        SingleConnectionDataSource dataSource = getDataSource("localhost", "shop?useSSL=true");

        assertThat(dataSource.getUrl()).isEqualTo("jdbc:mysql://localhost:3306/shop?useSSL=true");
    }

    @Test
    public void testGetDataSourceRejectsDatabaseWithUnsupportedOption() {
        assertThatThrownBy(() -> getDataSource("localhost", "shop?unsupportedOption=true"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    public void testGetDataSourceRejectsHostWithOption() {
        assertThatThrownBy(() -> getDataSource("localhost/shop?unsupportedOption=true&x=", "shop"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    public void testGetDataSourceRejectsPortWithOption() {
        assertThatThrownBy(
            () -> getDataSource(MYSQL_URL_TEMPLATE, "localhost", "3306/shop?unsupportedOption=true&x=", "shop"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    public void testGetDataSourceWithOracleTemplate() {
        SingleConnectionDataSource dataSource = getDataSource(ORACLE_URL_TEMPLATE, "localhost", "1521", "XE");

        assertThat(dataSource.getUrl()).isEqualTo("jdbc:oracle:thin:@localhost:1521:XE");
    }

    @Test
    public void testGetDataSourceWithoutPort() {
        SingleConnectionDataSource dataSource = getDataSource(ORACLE_URL_TEMPLATE, "localhost", "", "XE");

        assertThat(dataSource.getUrl()).isEqualTo("jdbc:oracle:thin:@localhost:XE");
    }

    private static SingleConnectionDataSource getDataSource(String host, String database) {
        return getDataSource(MYSQL_URL_TEMPLATE, host, "3306", database);
    }

    private static SingleConnectionDataSource getDataSource(
        String urlTemplate, String host, String port, String database) {

        return DataSourceFactory.getDataSource(
            Map.of("host", host, "port", port, "database", database, "username", "user", "password", "password"),
            urlTemplate, "com.mysql.jdbc.Driver");
    }
}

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

package com.bytechef.component.ai.vectorstore.oracle.constant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.datasource.SimpleDriverDataSource;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class OracleConstantsTest {

    @Test
    void testCreateDataSource() {
        SimpleDriverDataSource dataSource = OracleConstants.createDataSource(
            getConnectionParameters("jdbc:oracle:thin:@localhost:1521/FREEPDB1"));

        assertThat(dataSource.getDriver()).isInstanceOf(oracle.jdbc.OracleDriver.class);
        assertThat(dataSource.getUrl()).isEqualTo("jdbc:oracle:thin:@localhost:1521/FREEPDB1");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "jdbc:h2:mem:test",
        "jdbc:mysql://localhost/shop",
        "jdbc:oracle:thin:@localhost:1521/XE?unsupportedOption=true"
    })
    void testCreateDataSourceRejectsUrl(String url) {
        Parameters connectionParameters = getConnectionParameters(url);

        assertThatThrownBy(() -> OracleConstants.createDataSource(connectionParameters))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testVectorStoreRejectsOtherDatabase() {
        Parameters connectionParameters = getConnectionParameters("jdbc:h2:mem:test");

        assertThatThrownBy(
            () -> OracleConstants.VECTOR_STORE.createVectorStore(
                ParametersFactory.create(Map.of()), connectionParameters, null))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("JDBC");
    }

    private static Parameters getConnectionParameters(String url) {
        return ParametersFactory.create(Map.of("url", url, "username", "user", "password", "password"));
    }
}

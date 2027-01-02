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

package com.bytechef.component.ai.vectorstore.mariadb.constant;

import static com.bytechef.component.definition.Authorization.PASSWORD;
import static com.bytechef.component.definition.Authorization.USERNAME;

import com.bytechef.component.ai.vectorstore.JdbcVectorStore;
import com.bytechef.component.ai.vectorstore.mariadb.util.AdditionalColumnsMariaDBVectorStore;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.component.jdbc.util.JdbcUrlUtils;
import java.util.Map;
import java.util.Properties;
import org.mariadb.jdbc.Driver;
import org.springframework.ai.vectorstore.mariadb.MariaDBVectorStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SimpleDriverDataSource;

/**
 * @author Marko Krišković
 */
public class MariaDBVectorStoreConstants {

    public static final String DIMENSIONS = "dimensions";
    public static final String DISTANCE_TYPE = "distanceType";
    public static final String INITIALIZE_SCHEMA = "initializeSchema";
    public static final String MARIA_DB_VECTOR_STORE = "mariaDbVectorStore";
    public static final String SCHEMA_NAME = "schemaName";
    public static final String TABLE_NAME = "tableName";
    public static final String URL = "url";

    public static final JdbcVectorStore VECTOR_STORE = (inputParameters, connectionParameters, embeddingModel) -> {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(createDataSource(connectionParameters));

        String tableName = connectionParameters.getString(TABLE_NAME, MariaDBVectorStore.DEFAULT_TABLE_NAME);
        String schemaName = connectionParameters.getString(SCHEMA_NAME, null);

        MariaDBVectorStore.MariaDBBuilder builder = MariaDBVectorStore.builder(jdbcTemplate, embeddingModel)
            .vectorTableName(tableName)
            .schemaName(schemaName)
            .distanceType(
                connectionParameters.get(DISTANCE_TYPE, MariaDBVectorStore.MariaDBDistanceType.class,
                    MariaDBVectorStore.MariaDBDistanceType.COSINE))
            .dimensions(connectionParameters.getInteger(DIMENSIONS, MariaDBVectorStore.INVALID_EMBEDDING_DIMENSION))
            .initializeSchema(connectionParameters.getBoolean(INITIALIZE_SCHEMA, false));

        Map<String, Object> additionalColumns = JdbcVectorStore.getAdditionalColumns(inputParameters);

        MariaDBVectorStore vectorStore = additionalColumns.isEmpty()
            ? builder.build()
            : new AdditionalColumnsMariaDBVectorStore(builder, jdbcTemplate, schemaName, tableName, additionalColumns);

        try {
            vectorStore.afterPropertiesSet();
        } catch (Exception e) {
            throw new RuntimeException("Failed to initialize MariaDB vector store", e);
        }

        return vectorStore;
    };

    static SimpleDriverDataSource createDataSource(Parameters connectionParameters) {
        SimpleDriverDataSource dataSource = new SimpleDriverDataSource(
            new Driver(),
            JdbcUrlUtils.validateUrl(connectionParameters.getRequiredString(URL), JdbcUrlUtils.MARIADB_URL_PREFIX),
            connectionParameters.getRequiredString(USERNAME), connectionParameters.getRequiredString(PASSWORD));

        Properties connectionProperties = new Properties();

        connectionProperties.setProperty("allowLocalInfile", "false");

        dataSource.setConnectionProperties(connectionProperties);

        return dataSource;
    }

    private MariaDBVectorStoreConstants() {
    }
}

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

package com.bytechef.component.ai.agent.chat.memory.jdbc.util;

import static com.bytechef.component.ai.agent.chat.memory.jdbc.constant.JdbcChatMemoryConstants.ADDITIONAL_COLUMNS;
import static com.bytechef.platform.component.definition.ai.agent.DataSourceFunction.DATA_SOURCE;

import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ClusterElementContextAware;
import com.bytechef.platform.component.definition.MultipleConnectionsOptionsFunction;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.definition.ai.agent.ChatMemoryConversationOptions;
import com.bytechef.platform.component.definition.ai.agent.DataSourceFunction;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.sql.DatabaseMetaData;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.memory.repository.jdbc.HsqldbChatMemoryRepositoryDialect;
import org.springframework.ai.chat.memory.repository.jdbc.JdbcChatMemoryRepository;
import org.springframework.ai.chat.memory.repository.jdbc.JdbcChatMemoryRepositoryDialect;
import org.springframework.ai.chat.memory.repository.jdbc.MysqlChatMemoryRepositoryDialect;
import org.springframework.ai.chat.memory.repository.jdbc.OracleChatMemoryRepositoryDialect;
import org.springframework.ai.chat.memory.repository.jdbc.SqlServerChatMemoryRepositoryDialect;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.DatabasePopulatorUtils;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.jdbc.support.JdbcUtils;

/**
 * @author Ivica Cardic
 */
public class JdbcChatMemoryUtils {

    private JdbcChatMemoryUtils() {
    }

    public static ChatMemoryRepository getChatMemoryRepository(
        Parameters inputParameters, Parameters extensions, Map<String, ComponentConnection> componentConnections,
        ClusterElementDefinitionService clusterElementDefinitionService) throws Exception {

        DataSource dataSource = getDataSource(extensions, componentConnections, clusterElementDefinitionService);

        return createChatMemoryRepository(
            dataSource, JdbcChatMemoryTable.of(inputParameters),
            inputParameters.getMap(ADDITIONAL_COLUMNS, new TypeReference<>() {}, Map.of()));
    }

    static ChatMemoryRepository createChatMemoryRepository(
        DataSource dataSource, JdbcChatMemoryTable chatMemoryTable, Map<String, Object> additionalColumns) {

        initializeSchema(dataSource, chatMemoryTable);

        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);

        JdbcChatMemoryRepositoryDialect dialect = JdbcChatMemoryRepositoryDialect.from(dataSource);

        ChatMemoryRepository delegate = JdbcChatMemoryRepository.builder()
            .jdbcTemplate(jdbcTemplate)
            .dialect(
                chatMemoryTable.isDefault()
                    ? dialect : new TableAwareChatMemoryRepositoryDialect(dialect, chatMemoryTable))
            .build();

        if (!additionalColumns.isEmpty()) {
            delegate = new AdditionalColumnsJdbcChatMemoryRepository(
                delegate, jdbcTemplate, dialect, chatMemoryTable, additionalColumns);
        }

        return new OrderedJdbcChatMemoryRepository(
            delegate, jdbcTemplate,
            chatMemoryTable.rewriteSql(getSelectConversationIdsOrderedSql(dialect)),
            chatMemoryTable.rewriteSql(getSelectFirstMessagesSql(dialect)));
    }

    public static String getSelectConversationIdsOrderedSql(JdbcChatMemoryRepositoryDialect dialect) {
        if (dialect instanceof MysqlChatMemoryRepositoryDialect) {
            return "SELECT conversation_id FROM SPRING_AI_CHAT_MEMORY GROUP BY conversation_id ORDER BY MAX(`timestamp`) DESC";
        } else if (dialect instanceof OracleChatMemoryRepositoryDialect) {
            return "SELECT CONVERSATION_ID FROM SPRING_AI_CHAT_MEMORY GROUP BY CONVERSATION_ID ORDER BY MAX(\"TIMESTAMP\") DESC";
        } else if (dialect instanceof SqlServerChatMemoryRepositoryDialect) {
            return "SELECT conversation_id FROM SPRING_AI_CHAT_MEMORY GROUP BY conversation_id ORDER BY MAX([timestamp]) DESC";
        } else if (dialect instanceof HsqldbChatMemoryRepositoryDialect) {
            return "SELECT conversation_id FROM SPRING_AI_CHAT_MEMORY GROUP BY conversation_id ORDER BY MAX(timestamp) DESC";
        }

        return "SELECT conversation_id FROM SPRING_AI_CHAT_MEMORY GROUP BY conversation_id ORDER BY MAX(\"timestamp\") DESC";
    }

    public static String getSelectFirstMessagesSql(JdbcChatMemoryRepositoryDialect dialect) {
        if (dialect instanceof MysqlChatMemoryRepositoryDialect) {
            return getSelectFirstMessagesSql("`timestamp`", "LIMIT ?");
        } else if (dialect instanceof OracleChatMemoryRepositoryDialect) {
            return getSelectFirstMessagesSql("\"TIMESTAMP\"", "FETCH FIRST ? ROWS ONLY");
        } else if (dialect instanceof SqlServerChatMemoryRepositoryDialect) {
            return getSelectFirstMessagesSql("[timestamp]", "OFFSET 0 ROWS FETCH NEXT ? ROWS ONLY");
        } else if (dialect instanceof HsqldbChatMemoryRepositoryDialect) {
            return getSelectFirstMessagesSql("timestamp", "LIMIT ?");
        }

        return getSelectFirstMessagesSql("\"timestamp\"", "LIMIT ?");
    }

    private static String getSelectFirstMessagesSql(String timestampColumn, String limitClause) {
        return "SELECT m.conversation_id, m.content FROM SPRING_AI_CHAT_MEMORY m " +
            "JOIN (SELECT conversation_id, MIN(sequence_id) AS first_sequence_id, MAX(" + timestampColumn +
            ") AS last_timestamp FROM SPRING_AI_CHAT_MEMORY WHERE LOWER(conversation_id) LIKE ? ESCAPE '!' " +
            "GROUP BY conversation_id ORDER BY MAX(" + timestampColumn + ") DESC, conversation_id " + limitClause +
            ") c ON m.conversation_id = c.conversation_id AND m.sequence_id = c.first_sequence_id " +
            "ORDER BY c.last_timestamp DESC, c.conversation_id";
    }

    private static void initializeSchema(DataSource dataSource, JdbcChatMemoryTable chatMemoryTable) {
        ClassPathResource schemaScriptResource = new ClassPathResource(resolveSchemaScript(dataSource));

        Resource resource = schemaScriptResource;

        if (!chatMemoryTable.isDefault()) {
            try {
                String schemaScript = schemaScriptResource.getContentAsString(StandardCharsets.UTF_8);

                resource = new ByteArrayResource(
                    chatMemoryTable.rewriteSchemaScript(schemaScript)
                        .getBytes(StandardCharsets.UTF_8));
            } catch (IOException ioException) {
                throw new UncheckedIOException(ioException);
            }
        }

        ResourceDatabasePopulator populator = new ResourceDatabasePopulator(resource);

        populator.setContinueOnError(true);

        DatabasePopulatorUtils.execute(populator, dataSource);
    }

    private static String resolveSchemaScript(DataSource dataSource) {
        String productName = null;

        try {
            productName = JdbcUtils.extractDatabaseMetaData(dataSource, DatabaseMetaData::getDatabaseProductName);
        } catch (Exception ignored) {
        }

        String schemaName = switch (productName != null ? productName : "") {
            case "MySQL" -> "schema-mysql.sql";
            case "MariaDB" -> "schema-mariadb.sql";
            case "Oracle" -> "schema-oracle.sql";
            default -> "schema-postgresql.sql";
        };

        return "org/springframework/ai/chat/memory/repository/jdbc/" + schemaName;
    }

    public static DataSource getDataSource(
        Parameters extensions, Map<String, ComponentConnection> componentConnections,
        ClusterElementDefinitionService clusterElementDefinitionService) throws Exception {

        ClusterElement clusterElement = ClusterElementMap.of(extensions)
            .getClusterElement(DATA_SOURCE);

        DataSourceFunction dataSourceFunction = clusterElementDefinitionService.getClusterElement(
            clusterElement.getComponentName(), clusterElement.getComponentVersion(),
            clusterElement.getClusterElementName());

        ComponentConnection componentConnection = componentConnections.get(clusterElement.getWorkflowNodeName());

        Map<String, ?> componentConnectionParameters = componentConnection.getParameters();

        return dataSourceFunction.apply(
            ParametersFactory.create(clusterElement.getParameters()),
            ParametersFactory.create(componentConnectionParameters),
            ParametersFactory.create(clusterElement.getExtensions()), componentConnections);
    }

    public static ClusterElementDefinition.OptionsFunction<String> getClusterElementFirstMessages() {
        return (inputParameters, connectionParameters, lookupDependsOnPaths, searchText, context) -> {
            DataSource dataSource = ((ClusterElementContextAware) context).resolveClusterElement(
                DATA_SOURCE,
                (
                    dataSourceFn, elementInputParams, elementConnectionParams, elementExtensions,
                    elementComponentConnections, ctx) -> {
                    try {
                        return ((DataSourceFunction) dataSourceFn).apply(
                            elementInputParams, elementConnectionParams,
                            ParametersFactory.create(Map.of()), Map.of());
                    } catch (IllegalArgumentException illegalArgumentException) {
                        throw illegalArgumentException;
                    } catch (Exception exception) {
                        return null;
                    }
                });

            if (dataSource == null) {
                return List.of();
            }

            ChatMemoryRepository chatMemoryRepository = createChatMemoryRepository(
                dataSource, JdbcChatMemoryTable.of(inputParameters), Map.of());

            return ChatMemoryConversationOptions.getOptions(chatMemoryRepository, searchText);
        };
    }

    public static MultipleConnectionsOptionsFunction<String>
        getFirstMessages(ClusterElementDefinitionService clusterElementDefinitionService) {
        return (inputParameters, componentConnections, extensions, context) -> {
            ChatMemoryRepository chatMemoryRepository = getChatMemoryRepository(
                inputParameters, extensions, componentConnections, clusterElementDefinitionService);

            return ChatMemoryConversationOptions.getOptions(chatMemoryRepository, null);
        };
    }
}

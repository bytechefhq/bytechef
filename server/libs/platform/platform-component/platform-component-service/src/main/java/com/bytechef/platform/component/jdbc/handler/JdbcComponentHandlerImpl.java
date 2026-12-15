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

package com.bytechef.platform.component.jdbc.handler;

import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.authorization;
import static com.bytechef.component.definition.ComponentDsl.bool;
import static com.bytechef.component.definition.ComponentDsl.component;
import static com.bytechef.component.definition.ComponentDsl.connection;
import static com.bytechef.component.definition.ComponentDsl.date;
import static com.bytechef.component.definition.ComponentDsl.dateTime;
import static com.bytechef.component.definition.ComponentDsl.dynamicProperties;
import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.nullable;
import static com.bytechef.component.definition.ComponentDsl.number;
import static com.bytechef.component.definition.ComponentDsl.object;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.ComponentDsl.time;
import static com.bytechef.component.definition.ComponentDsl.trigger;
import static com.bytechef.platform.component.jdbc.constant.JdbcConstants.ALL_ROWS;
import static com.bytechef.platform.component.jdbc.constant.JdbcConstants.CALL;
import static com.bytechef.platform.component.jdbc.constant.JdbcConstants.COLUMNS;
import static com.bytechef.platform.component.jdbc.constant.JdbcConstants.CONDITION;
import static com.bytechef.platform.component.jdbc.constant.JdbcConstants.DATABASE;
import static com.bytechef.platform.component.jdbc.constant.JdbcConstants.EXECUTE;
import static com.bytechef.platform.component.jdbc.constant.JdbcConstants.HOST;
import static com.bytechef.platform.component.jdbc.constant.JdbcConstants.INITIALIZED;
import static com.bytechef.platform.component.jdbc.constant.JdbcConstants.LAST_ITEM;
import static com.bytechef.platform.component.jdbc.constant.JdbcConstants.MAX_ROWS;
import static com.bytechef.platform.component.jdbc.constant.JdbcConstants.MODE;
import static com.bytechef.platform.component.jdbc.constant.JdbcConstants.NAME;
import static com.bytechef.platform.component.jdbc.constant.JdbcConstants.ORDER_BY;
import static com.bytechef.platform.component.jdbc.constant.JdbcConstants.ORDER_DIRECTION;
import static com.bytechef.platform.component.jdbc.constant.JdbcConstants.OUTPUT_PARAMETERS;
import static com.bytechef.platform.component.jdbc.constant.JdbcConstants.PARAMETERS;
import static com.bytechef.platform.component.jdbc.constant.JdbcConstants.PASSWORD;
import static com.bytechef.platform.component.jdbc.constant.JdbcConstants.PORT;
import static com.bytechef.platform.component.jdbc.constant.JdbcConstants.QUERY;
import static com.bytechef.platform.component.jdbc.constant.JdbcConstants.ROWS;
import static com.bytechef.platform.component.jdbc.constant.JdbcConstants.SCHEMA;
import static com.bytechef.platform.component.jdbc.constant.JdbcConstants.TABLE;
import static com.bytechef.platform.component.jdbc.constant.JdbcConstants.TYPE;
import static com.bytechef.platform.component.jdbc.constant.JdbcConstants.USERNAME;
import static com.bytechef.platform.component.jdbc.constant.JdbcConstants.VALUES;

import com.bytechef.commons.util.MapUtils;
import com.bytechef.commons.util.OptionalUtils;
import com.bytechef.component.ComponentHandler;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.ComponentDsl.ModifiableConnectionDefinition;
import com.bytechef.component.definition.ComponentDsl.ModifiableTriggerDefinition;
import com.bytechef.component.definition.Option;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.Property.ControlType;
import com.bytechef.component.definition.Property.Type;
import com.bytechef.component.definition.Property.ValueProperty;
import com.bytechef.component.definition.Resources;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.definition.TriggerDefinition.PollOutput;
import com.bytechef.component.definition.TriggerDefinition.TriggerType;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.definition.BaseOutputDefinition.OutputResponse;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.JdbcComponentDefinition;
import com.bytechef.platform.component.definition.ai.agent.DataSourceFunction;
import com.bytechef.platform.component.exception.ComponentErrorType;
import com.bytechef.platform.component.jdbc.DataSourceFactory;
import com.bytechef.platform.component.jdbc.JdbcExecutor;
import com.bytechef.platform.component.jdbc.datastream.JdbcItemReader;
import com.bytechef.platform.component.jdbc.datastream.JdbcItemWriter;
import com.bytechef.platform.component.jdbc.operation.CallJdbcOperation;
import com.bytechef.platform.component.jdbc.operation.CallJdbcOperation.OutputParameter;
import com.bytechef.platform.component.jdbc.operation.DeleteJdbcOperation;
import com.bytechef.platform.component.jdbc.operation.ExecuteJdbcOperation;
import com.bytechef.platform.component.jdbc.operation.InsertJdbcOperation;
import com.bytechef.platform.component.jdbc.operation.QueryJdbcOperation;
import com.bytechef.platform.component.jdbc.operation.QueryJdbcOperation.QueryResult;
import com.bytechef.platform.component.jdbc.operation.UpdateJdbcOperation;
import com.bytechef.platform.component.util.SqlUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.Connection;
import java.sql.JDBCType;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

/**
 * @author Ivica Cardic
 * @author Igor Beslic
 * @author Monika Kušter
 */
public class JdbcComponentHandlerImpl implements ComponentHandler {

    private static final Logger log = LoggerFactory.getLogger(JdbcComponentHandlerImpl.class);

    private static final int POLL_BATCH_SIZE = QueryJdbcOperation.DEFAULT_MAX_ROWS;

    private static final ModifiableConnectionDefinition CONNECTION_DEFINITION = connection()
        .properties(
            string(HOST)
                .label("Host")
                .required(true),
            integer(PORT)
                .label("Port")
                .required(false),
            string(DATABASE)
                .label("Database")
                .required(true))
        .authorizations(
            authorization(AuthorizationType.CUSTOM)
                .properties(
                    string(USERNAME)
                        .label("Username")
                        .required(true),
                    string(PASSWORD)
                        .label("Password")
                        .controlType(ControlType.PASSWORD)
                        .required(true)));

    private final List<ModifiableActionDefinition> actionDefinitions = List.of(
        action(QUERY)
            .title("Query")
            .description("Execute an SQL query.")
            .properties(
                string(QUERY)
                    .label("Query")
                    .description(
                        "The raw SQL query to execute. You can use :property1 and :property2 in conjunction with " +
                            "parameters.")
                    .placeholder("SELECT id, name FROM customer WHERE age > :age AND height <= :height")
                    .controlType(ControlType.TEXT_AREA)
                    .required(true),
                object(PARAMETERS)
                    .label("Parameters")
                    .description("The list of properties which should be used as query parameters.")
                    .additionalProperties(bool(), dateTime(), number(), string()),
                integer(MAX_ROWS)
                    .label("Max Rows")
                    .description(
                        "The maximum number of rows the query may return. The action fails if the query returns more " +
                            "rows.")
                    .defaultValue(QueryJdbcOperation.DEFAULT_MAX_ROWS)
                    .minValue(1)
                    .maxValue(QueryJdbcOperation.MAX_MAX_ROWS))
            .output(this::queryOutput)
            .perform(this::performQuery),
        action("insert")
            .title("Insert")
            .description("Insert rows in database.")
            .properties(
                string(SCHEMA)
                    .label("Schema")
                    .description("Name of the schema the table belongs to.")
                    .required(true)
                    .defaultValue("public"),
                string(TABLE)
                    .label("Table")
                    .description("Name of the table in which to insert data to.")
                    .required(true),
                array(COLUMNS)
                    .label("Columns")
                    .description("The list of the table column names where corresponding values would be inserted.")
                    .items(
                        object()
                            .properties(
                                string(NAME)
                                    .label("Field Name")
                                    .description("Name of the column.")
                                    .required(true),
                                string(TYPE)
                                    .label("Type")
                                    .description("Type of the column.")
                                    .options(SqlUtils.getTypeOptions())
                                    .defaultValue("STRING")
                                    .required(true))),
                dynamicProperties(VALUES, JdbcComponentHandlerImpl::createProperties)
                    .propertiesLookupDependsOn(COLUMNS))
            .output()
            .perform(this::performInsert),
        action("update")
            .title("Update")
            .description("Update rows in database.")
            .properties(
                string(SCHEMA)
                    .label("Schema")
                    .description("Name of the schema the table belongs to.")
                    .required(true)
                    .defaultValue("public"),
                string(TABLE)
                    .label("Table")
                    .description("Name of the table in which to update data in.")
                    .required(true),
                string(CONDITION)
                    .label("Condition")
                    .description("Condition that will be checked in the column. Example: column1=5")
                    .required(true),
                array(COLUMNS)
                    .label("Columns")
                    .description("The list of the table column names where corresponding values would be updated.")
                    .items(
                        object()
                            .properties(
                                string(NAME)
                                    .label("Column Name")
                                    .description("Name of the column.")
                                    .required(true),
                                string(TYPE)
                                    .label("Type")
                                    .description("Type of the column.")
                                    .options(SqlUtils.getTypeOptions())
                                    .defaultValue("STRING")
                                    .required(true))),
                dynamicProperties(VALUES, JdbcComponentHandlerImpl::createProperties)
                    .propertiesLookupDependsOn(COLUMNS))
            .output()
            .perform(this::performUpdate),
        action("delete")
            .title("Delete")
            .description("Delete rows from database.")
            .properties(
                string(SCHEMA)
                    .label("Schema")
                    .description("Name of the schema the table belongs to.")
                    .required(true)
                    .defaultValue("public"),
                string(TABLE)
                    .label("Table")
                    .description("Name of the table in which to update data in.")
                    .required(true),
                string(CONDITION)
                    .label("Condition")
                    .description("Condition that will be checked in the column. Example: column1=5")
                    .required(true))
            .output()
            .perform(this::performDelete),
        action("execute")
            .title("Execute")
            .description("Execute an SQL DML or DML statement.")
            .properties(
                string(EXECUTE)
                    .label("Execute")
                    .description(
                        "The raw DML or DDL statement to execute. You can use :property1 and :property2 in " +
                            "conjunction with parameters.")
                    .placeholder("UPDATE TABLE product set name = :name WHERE product > :product AND price <= :price")
                    .controlType(ControlType.TEXT_AREA)
                    .required(true),
                array(COLUMNS)
                    .label("Fields to select")
                    .description("List of fields to select from.")
                    .items(object().additionalProperties(
                        array(), bool(), date(), dateTime(), integer(), nullable(), number(), object(),
                        string(), time())),
                object(PARAMETERS)
                    .label("Parameters")
                    .description(
                        "The list of values which should be used to replace corresponding criteria parameters.")
                    .additionalProperties(bool(), dateTime(), number(), string()))
            .output()
            .perform(this::performExecute),
        action(CALL)
            .title("Call Procedure")
            .description(
                "Call a stored procedure or function (PL/SQL, PL/pgSQL, ...) and return its output parameters.")
            .properties(
                string(CALL)
                    .label("Call")
                    .description(
                        "The call statement in JDBC escape syntax, for example {:result = call balance(:accountId)} " +
                            "for a function or {call transfer(:from, :to, :status)} for a procedure. A vendor block " +
                            "such as BEGIN :result := balance(:accountId); END; also works. Every :name placeholder " +
                            "is an input parameter unless it is declared in Output Parameters. Pass values through " +
                            "Parameters instead of writing them into the statement.")
                    .placeholder("{:result = call balance(:accountId)}")
                    .controlType(ControlType.TEXT_AREA)
                    .required(true),
                object(PARAMETERS)
                    .label("Parameters")
                    .description(
                        "Values of the input (IN) and input/output (IN_OUT) parameters, keyed by placeholder name.")
                    .additionalProperties(bool(), dateTime(), number(), string()),
                array(OUTPUT_PARAMETERS)
                    .label("Output Parameters")
                    .description(
                        "Placeholders the database writes to: the function return value and OUT or IN_OUT " +
                            "procedure arguments.")
                    .items(
                        object()
                            .properties(
                                string(NAME)
                                    .label("Name")
                                    .description("Placeholder name used in the call statement, without the colon.")
                                    .required(true),
                                string(TYPE)
                                    .label("Type")
                                    .description("JDBC type the database returns for this parameter.")
                                    .options(getOutputParameterTypeOptions())
                                    .defaultValue("VARCHAR")
                                    .required(true),
                                string(MODE)
                                    .label("Mode")
                                    .description(
                                        "OUT for a return value or OUT argument, IN_OUT for an argument that also " +
                                            "takes its value from Parameters.")
                                    .options(
                                        option("OUT", CallJdbcOperation.MODE_OUT),
                                        option("IN_OUT", CallJdbcOperation.MODE_IN_OUT))
                                    .defaultValue(CallJdbcOperation.MODE_OUT)
                                    .required(true))))
            .output(JdbcComponentHandlerImpl::callOutput)
            .perform(this::performCall));

    private final List<ModifiableTriggerDefinition> triggerDefinitions = List.of(
        trigger("newRow")
            .title("New Row")
            .description("Triggers when new row is added.")
            .type(TriggerType.POLLING)
            .properties(
                string(SCHEMA)
                    .label("Schema")
                    .description("Name of the schema the table belongs to.")
                    .required(true)
                    .defaultValue("public"),
                string(TABLE)
                    .label("Table")
                    .description("Name of the table in which to update data in.")
                    .required(true),
                string(ORDER_BY)
                    .label("Colum To Order By")
                    .description("Use something like a created timestamp or an auto-incrementing ID.")
                    .required(true),
                string(ORDER_DIRECTION)
                    .label("Order Direction")
                    .description("The direction to sort by such that the newest rows are fetched first.")
                    .options(
                        option("Ascending", "ASC"),
                        option("Descending", "DESC"))
                    .defaultValue("DESC")
                    .required(true))
            .output()
            .poll(this::poll));

    private final ComponentDefinition componentDefinition;
    private final String urlTemplate;
    private final CallJdbcOperation callJdbcOperation;
    private final DeleteJdbcOperation deleteJdbcOperation;
    private final ExecuteJdbcOperation executeJdbcOperation;
    private final InsertJdbcOperation insertJdbcOperation;
    private final String jdbcDriverClassName;
    private final QueryJdbcOperation queryJdbcOperation;
    private final UpdateJdbcOperation updateJdbcOperation;

    public JdbcComponentHandlerImpl(JdbcComponentDefinition jdbcComponentDefinition) {
        jdbcComponentDefinition.getResources()
            .map(Resources::getDocumentationUrl)
            .ifPresent(this::setHelp);

        this.urlTemplate = jdbcComponentDefinition.getUrlTemplate();
        this.jdbcDriverClassName = jdbcComponentDefinition.getJdbcDriverClassName();

        this.componentDefinition = getComponentDefinition(
            OptionalUtils.orElse(jdbcComponentDefinition.getDescription(), null), jdbcComponentDefinition.getName(),
            OptionalUtils.orElse(jdbcComponentDefinition.getIcon(), null),
            OptionalUtils.orElse(jdbcComponentDefinition.getTitle(), null), jdbcDriverClassName);

        this.callJdbcOperation = new CallJdbcOperation();
        this.deleteJdbcOperation = new DeleteJdbcOperation();
        this.executeJdbcOperation = new ExecuteJdbcOperation();
        this.insertJdbcOperation = new InsertJdbcOperation();
        this.queryJdbcOperation = new QueryJdbcOperation();
        this.updateJdbcOperation = new UpdateJdbcOperation();
    }

    @Override
    public ComponentDefinition getDefinition() {
        return componentDefinition;
    }

    protected Map<String, Object> performCall(
        Map<String, ?> inputParameters, Map<String, ?> connectionParameters, ActionContext context) {

        try (SingleConnectionDataSource dataSource = getDataSource(connectionParameters)) {
            return callJdbcOperation.execute(inputParameters, dataSource);
        }
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    static OutputResponse callOutput(
        Parameters inputParameters, Parameters connectionParameters, ActionContext context) {

        List<OutputParameter> outputParameters = inputParameters.getList(
            OUTPUT_PARAMETERS, OutputParameter.class, List.of());

        List<ValueProperty<?>> outputProperties = new ArrayList<>();

        for (OutputParameter outputParameter : outputParameters) {
            String name = outputParameter.name();
            String type = outputParameter.type();

            if (name == null || name.isBlank() || type == null) {
                continue;
            }

            outputProperties.add(toColumnProperty(name, CallJdbcOperation.getJdbcTypeNumber(type)));
        }

        return OutputResponse.of(object().properties(outputProperties));
    }

    protected Map<String, Integer> performDelete(
        Map<String, ?> inputParameters, Map<String, ?> connectionParameters, ActionContext context) {

        try (SingleConnectionDataSource dataSource = getDataSource(connectionParameters)) {
            return deleteJdbcOperation.execute(inputParameters, dataSource);
        }
    }

    protected Map<String, Integer> performExecute(
        Map<String, ?> inputParameters, Map<String, ?> connectionParameters, ActionContext context) {

        try (SingleConnectionDataSource dataSource = getDataSource(connectionParameters)) {
            return executeJdbcOperation.execute(inputParameters, dataSource);
        }

    }

    protected Map<String, Integer> performInsert(
        Map<String, ?> inputParameters, Map<String, ?> connectionParameters, ActionContext context) {

        try (SingleConnectionDataSource dataSource = getDataSource(connectionParameters)) {
            return insertJdbcOperation.execute(inputParameters, dataSource);
        }
    }

    protected List<Map<String, Object>> performQuery(
        Map<String, ?> inputParameters, Map<String, ?> connectionParameters, ActionContext context) {

        try (SingleConnectionDataSource dataSource = getDataSource(connectionParameters)) {
            return queryJdbcOperation.execute(inputParameters, dataSource);
        }
    }

    protected @Nullable OutputResponse queryOutput(
        Parameters inputParameters, Parameters connectionParameters, ActionContext context) throws SQLException {

        String query = inputParameters.getString(QUERY);

        if (query == null || query.isBlank() || !hasConnectionParameters(connectionParameters)) {
            return null;
        }

        try (SingleConnectionDataSource dataSource = getDataSource(connectionParameters)) {
            QueryResult queryResult = executeInReadOnlyTransaction(
                dataSource, () -> queryJdbcOperation.executeWithColumns(inputParameters, dataSource));

            List<ValueProperty<?>> columnProperties = queryResult.columns()
                .stream()
                .<ValueProperty<?>>map(column -> toColumnProperty(column.name(), column.type()))
                .toList();

            return OutputResponse.of(array().items(object().properties(columnProperties)), queryResult.rows());
        } catch (DataAccessException e) {
            if (log.isDebugEnabled()) {
                log.debug("Query output could not be resolved: {}", e.getMessage());
            }

            return null;
        }
    }

    static ValueProperty<?> toColumnProperty(String name, int jdbcType) {
        return switch (jdbcType) {
            case Types.BIT, Types.BOOLEAN -> bool(name);
            case Types.TINYINT, Types.SMALLINT, Types.INTEGER, Types.BIGINT -> integer(name);
            case Types.DECIMAL, Types.NUMERIC, Types.FLOAT, Types.REAL, Types.DOUBLE -> number(name);
            case Types.DATE -> date(name);
            case Types.TIME, Types.TIME_WITH_TIMEZONE -> time(name);
            case Types.TIMESTAMP, Types.TIMESTAMP_WITH_TIMEZONE -> dateTime(name);
            case Types.ARRAY -> array(name);
            case Types.STRUCT, Types.JAVA_OBJECT -> object(name);
            default -> string(name);
        };
    }

    static boolean hasConnectionParameters(Parameters connectionParameters) {
        String host = connectionParameters.getString(HOST);
        String database = connectionParameters.getString(DATABASE);

        return host != null && !host.isBlank() && database != null && !database.isBlank();
    }

    @SuppressFBWarnings("ODR")
    static <T> T executeInReadOnlyTransaction(SingleConnectionDataSource dataSource, Supplier<T> supplier)
        throws SQLException {

        Connection connection = dataSource.getConnection();

        boolean autoCommit = connection.getAutoCommit();
        boolean readOnly = connection.isReadOnly();

        connection.setAutoCommit(false);
        connection.setReadOnly(true);

        try {
            return supplier.get();
        } finally {
            try {
                connection.rollback();
            } finally {
                connection.setReadOnly(readOnly);
                connection.setAutoCommit(autoCommit);
            }
        }
    }

    protected Map<String, Integer> performUpdate(
        Map<String, ?> inputParameters, Map<String, ?> connectionParameters, ActionContext context) {

        try (SingleConnectionDataSource dataSource = getDataSource(connectionParameters)) {
            return updateJdbcOperation.execute(inputParameters, dataSource);
        }
    }

    private ComponentDefinition getComponentDefinition(
        String description, String name, String icon, String title, String jdbcDriverClassName) {

        ClusterElementDefinition<DataSourceFunction> dataSourceClusterElement =
            ComponentDsl.<DataSourceFunction>clusterElement("dataSource")
                .title("Data Source")
                .description("Provides a JDBC DataSource for database connections.")
                .type(DataSourceFunction.DATA_SOURCE)
                .object(() -> this::createDataSource);

        return component(name)
            .description(description)
            .icon(icon)
            .title(title)
            .connection(CONNECTION_DEFINITION)
            .actions(actionDefinitions)
            .triggers(triggerDefinitions)
            .clusterElements(
                JdbcItemReader.clusterElementDefinition(urlTemplate, jdbcDriverClassName),
                JdbcItemWriter.clusterElementDefinition(urlTemplate, jdbcDriverClassName),
                dataSourceClusterElement);
    }

    private void setHelp(String documentationUrl) {
        for (ModifiableActionDefinition actionDefinition : actionDefinitions) {
            actionDefinition.help("", getLearnMoreUrl(documentationUrl, actionDefinition.getTitle()
                .orElseThrow()));
        }

        for (ModifiableTriggerDefinition triggerDefinition : triggerDefinitions) {
            triggerDefinition.help("", getLearnMoreUrl(documentationUrl, triggerDefinition.getTitle()
                .orElseThrow()));
        }
    }

    private static String getLearnMoreUrl(String documentationUrl, String title) {
        String anchor = title.toLowerCase(Locale.ROOT)
            .replace(' ', '-');

        return documentationUrl + "#" + anchor;
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private javax.sql.DataSource createDataSource(
        Parameters inputParameters, Parameters connectionParameters, Parameters extensions,
        Map<String, ComponentConnection> componentConnections) {

        return DataSourceFactory.getDataSource(connectionParameters, urlTemplate, jdbcDriverClassName);
    }

    protected PollOutput poll(
        Parameters inputParameters, Parameters connectionParameters, Parameters closureParameters,
        TriggerContext triggerContext) {

        try (SingleConnectionDataSource dataSource = getDataSource(connectionParameters)) {
            String schema = MapUtils.getString(inputParameters, SCHEMA, "public");
            String table = MapUtils.getRequiredString(inputParameters, TABLE);
            String orderBy = MapUtils.getRequiredString(inputParameters, ORDER_BY);
            String orderDirection = MapUtils.getRequiredString(inputParameters, ORDER_DIRECTION);

            if (!orderDirection.equals("ASC") && !orderDirection.equals("DESC")) {
                throw new ConfigurationException(
                    "Invalid order direction: " + orderDirection, ComponentErrorType.INVALID_ORDER_DIRECTION);
            }

            String quoteString = SqlUtils.getIdentifierQuoteString(dataSource);

            String quotedSchema = SqlUtils.quoteIdentifier(schema, quoteString);
            String quotedTable = SqlUtils.quoteIdentifier(table, quoteString);
            String quotedOrderBy = SqlUtils.quoteIdentifier(orderBy, quoteString);

            List<Map<String, Object>> legacyAllRows = closureParameters.getList(
                ALL_ROWS, new TypeReference<>() {}, List.of());

            Object lastItem = closureParameters.get(LAST_ITEM);

            if (!legacyAllRows.isEmpty()) {
                Map<String, Object> newestLegacyRow = legacyAllRows.getFirst();

                lastItem = newestLegacyRow.get(orderBy);
            }

            if (lastItem == null && !closureParameters.getBoolean(INITIALIZED, false)) {
                List<Map<String, Object>> newestRows = JdbcExecutor.query(
                    "SELECT * FROM %s.%s WHERE %s IS NOT NULL ORDER BY %s %s".formatted(
                        quotedSchema, quotedTable, quotedOrderBy, quotedOrderBy, orderDirection),
                    Map.of(), JdbcComponentHandlerImpl::mapRow, 1, dataSource);

                Object newestItem = null;

                if (!newestRows.isEmpty()) {
                    Map<String, Object> newestRow = newestRows.getFirst();

                    newestItem = newestRow.get(orderBy);
                }

                return new PollOutput(List.of(), createClosureParameters(newestItem), false);
            }

            String newerThanOperator = orderDirection.equals("DESC") ? ">" : "<";
            String oldestFirstDirection = orderDirection.equals("DESC") ? "ASC" : "DESC";

            String queryStatement;
            Map<String, Object> queryParams;

            if (lastItem == null) {
                queryStatement = "SELECT * FROM %s.%s WHERE %s IS NOT NULL ORDER BY %s %s".formatted(
                    quotedSchema, quotedTable, quotedOrderBy, quotedOrderBy, oldestFirstDirection);
                queryParams = Map.of();
            } else {
                queryStatement = "SELECT * FROM %s.%s WHERE %s %s :lastItem ORDER BY %s %s".formatted(
                    quotedSchema, quotedTable, quotedOrderBy, newerThanOperator, quotedOrderBy,
                    oldestFirstDirection);
                queryParams = Map.of(LAST_ITEM, lastItem);
            }

            List<Map<String, Object>> rows = JdbcExecutor.query(
                queryStatement, queryParams, JdbcComponentHandlerImpl::mapRow, POLL_BATCH_SIZE + 1, dataSource);

            boolean capped = rows.size() > POLL_BATCH_SIZE;

            List<Map<String, Object>> newRows = capped ? getCompleteBatch(rows, orderBy) : rows;

            if (newRows.isEmpty()) {
                return new PollOutput(List.of(), createClosureParameters(lastItem), false);
            }

            Map<String, Object> lastRow = newRows.getLast();

            return new PollOutput(newRows, createClosureParameters(lastRow.get(orderBy)), capped);
        }
    }

    private static Map<String, Object> createClosureParameters(Object lastItem) {
        Map<String, Object> closureParameters = new HashMap<>();

        closureParameters.put(INITIALIZED, true);

        if (lastItem != null) {
            closureParameters.put(LAST_ITEM, lastItem);
        }

        return closureParameters;
    }

    private static List<Map<String, Object>> getCompleteBatch(List<Map<String, Object>> rows, String orderBy) {
        Map<String, Object> firstExcludedRow = rows.get(POLL_BATCH_SIZE);

        Object boundaryValue = firstExcludedRow.get(orderBy);

        int endIndex = POLL_BATCH_SIZE;

        while (endIndex > 0) {
            Map<String, Object> row = rows.get(endIndex - 1);

            if (!Objects.equals(row.get(orderBy), boundaryValue)) {
                break;
            }

            endIndex--;
        }

        if (endIndex == 0) {
            throw new ConfigurationException(
                "More than " + POLL_BATCH_SIZE + " new rows share the " + orderBy + " value " + boundaryValue +
                    ". Choose an Order By column with more distinct values, such as a primary key.",
                ComponentErrorType.POLL_ORDER_VALUE_GROUP_TOO_LARGE);
        }

        return rows.subList(0, endIndex);
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private static Map<String, Object> mapRow(ResultSet resultSet, int rowNum) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        ResultSetMetaData resultSetMetaData = resultSet.getMetaData();

        int columnCount = resultSetMetaData.getColumnCount();

        for (int i = 1; i <= columnCount; i++) {
            String columnName = resultSetMetaData.getColumnName(i);

            row.put(columnName, resultSet.getObject(i));
        }

        return row;
    }

    private SingleConnectionDataSource getDataSource(Map<String, ?> connectionParameters) {
        return DataSourceFactory.getDataSource(connectionParameters, urlTemplate, jdbcDriverClassName);
    }

    public static List<ValueProperty<?>> createProperties(
        Parameters inputParameters, Parameters connectionParameters, Map<String, String> dependencyPaths,
        ActionContext actionContext) {

        if (!inputParameters.containsPath(COLUMNS)) {
            return List.of();
        }

        List<Column> columns = inputParameters.getRequiredList(COLUMNS, Column.class);
        List<ValueProperty<?>> properties = new ArrayList<>();

        for (Column column : columns) {
            String name = column.name();

            if (name != null) {
                switch (Type.valueOf(column.type())) {
                    case ARRAY -> properties.add(
                        array(name)
                            .label(name)
                            .required(true));
                    case BOOLEAN -> properties.add(
                        bool(name)
                            .label(name)
                            .required(true));
                    case DATE -> properties.add(
                        date(name)
                            .label(name)
                            .required(true));
                    case DATE_TIME -> properties.add(
                        dateTime(name)
                            .label(name)
                            .required(true));
                    case INTEGER -> properties.add(
                        integer(name)
                            .label(name)
                            .required(true));
                    case NUMBER -> properties.add(
                        number(name)
                            .label(name)
                            .required(true));
                    case OBJECT -> properties.add(
                        object(name)
                            .label(name)
                            .required(true));
                    case STRING -> properties.add(
                        string(name)
                            .label(name)
                            .required(true));
                    case TIME -> properties.add(
                        time(name)
                            .label(name)
                            .required(true));
                    default -> throw new RuntimeException("");
                }
            }
        }

        return List.of(
            array(ROWS)
                .label("Values")
                .description("List of field values for corresponding field names.")
                .items(
                    object()
                        .properties(properties)));
    }

    private static List<Option<String>> getOutputParameterTypeOptions() {
        return CallJdbcOperation.OUTPUT_PARAMETER_TYPES.stream()
            .map(JDBCType::getName)
            .<Option<String>>map(typeName -> option(typeName, typeName))
            .toList();
    }

    private record Column(String name, String type) {
    }
}

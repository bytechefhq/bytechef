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

package com.bytechef.platform.component.util;

import static com.bytechef.component.definition.ComponentDsl.option;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.definition.Option;
import com.bytechef.component.definition.Property.Type;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.exception.ComponentErrorType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.JDBCType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.SqlParameterValue;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.jdbc.support.JdbcUtils;
import org.springframework.jdbc.support.MetaDataAccessException;

/**
 * @author Ivica Cardic
 */
public class SqlUtils {

    private static final Logger log = LoggerFactory.getLogger(SqlUtils.class);

    private static final List<DateTimeFormatter> DATE_TIME_FORMATTERS = Arrays.asList(
        DateTimeFormatter.ISO_OFFSET_DATE_TIME,
        DateTimeFormatter.ISO_DATE_TIME,
        DateTimeFormatter.ISO_DATE,
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss"),
        DateTimeFormatter.ofPattern("MM/dd/yyyy HH:mm:ss"),
        DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss"),
        DateTimeFormatter.ofPattern("MM-dd-yyyy"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd"),
        DateTimeFormatter.ofPattern("yyyy/MM/dd"),
        DateTimeFormatter.ofPattern("MM/dd/yyyy"),
        DateTimeFormatter.ofPattern("dd/MM/yy"),
        DateTimeFormatter.ofPattern("MM/dd/yy"),
        DateTimeFormatter.ofPattern("dd.MM.yyyy"),
        DateTimeFormatter.ofPattern("dd-MM-yyyy"),
        DateTimeFormatter.ofPattern("EEE MMM dd yyyy HH:mm:ss"),
        DateTimeFormatter.ofPattern("EEE MMM dd HH:mm:ss yyyy"),
        DateTimeFormatter.ofPattern("MMMM dd yyyy HH:mm:ss"),
        DateTimeFormatter.ofPattern("MMMM dd yyyy"),
        DateTimeFormatter.ofPattern("MMM dd yyyy"));

    /**
     * Quotes a SQL identifier (table, column, schema name) with the quote string of its database, for example a
     * backtick in MySQL, to prevent SQL injection. Any embedded quote string is escaped by doubling it.
     */
    public static String quoteIdentifier(String identifier, String identifierQuoteString) {
        return identifierQuoteString +
            identifier.replace(identifierQuoteString, identifierQuoteString + identifierQuoteString) +
            identifierQuoteString;
    }

    public static String getIdentifierQuoteString(DataSource dataSource) {
        try {
            return JdbcUtils.extractDatabaseMetaData(dataSource, DatabaseMetaData::getIdentifierQuoteString);
        } catch (MetaDataAccessException metaDataAccessException) {
            throw new RuntimeException(metaDataAccessException);
        }
    }

    @SuppressFBWarnings("ODR")
    public static void checkColumnTypes(
        String schema, String table, List<Map<String, Object>> rows, DataSource dataSource) {

        Connection connection = DataSourceUtils.getConnection(dataSource);

        try (ResultSet resultSet = getColumns(connection, schema, table)) {

            while (resultSet.next()) {
                if (!isColumnOfTable(resultSet, schema, table)) {
                    continue;
                }

                String columnName = resultSet.getString("COLUMN_NAME");
                int columnDataType = resultSet.getInt("DATA_TYPE");

                JDBCType jdbcType = JDBCType.valueOf(columnDataType);

                if (jdbcType == JDBCType.DATE) {
                    for (Map<String, Object> row : rows) {
                        if (row.containsKey(columnName)) {
                            Object value = row.get(columnName);

                            if (value instanceof String string) {
                                row.put(columnName, parseUnknownFormat(string));
                            } else if (value instanceof Number number) {
                                row.put(columnName, new Date(number.longValue()));
                            }
                        }
                    }
                } else if (jdbcType == JDBCType.TIMESTAMP || jdbcType == JDBCType.TIMESTAMP_WITH_TIMEZONE) {
                    for (Map<String, Object> row : rows) {
                        if (row.containsKey(columnName)) {
                            Object value = row.get(columnName);

                            if (value instanceof String string) {
                                row.put(columnName, parseDateTime(string));
                            } else if (value instanceof Number number) {
                                row.put(columnName, new Timestamp(number.longValue()));
                            }
                        }
                    }
                } else {
                    for (Map<String, Object> row : rows) {
                        if (row.containsKey(columnName)) {
                            row.put(columnName, toColumnValue(row.get(columnName), columnDataType));
                        }
                    }
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        } finally {
            DataSourceUtils.releaseConnection(connection, dataSource);
        }
    }

    public static List<Option<String>> getTypeOptions() {
        List<Type> types = List.of(
            Type.ARRAY, Type.BOOLEAN, Type.DATE, Type.DATE_TIME, Type.INTEGER, Type.NUMBER, Type.OBJECT, Type.STRING,
            Type.TIME);

        return types.stream()
            .map(type -> option(type.name(), type.name()))
            .collect(Collectors.toList());
    }

    private static ResultSet getColumns(Connection connection, String schema, String table) throws SQLException {
        DatabaseMetaData databaseMetaData = connection.getMetaData();

        return databaseMetaData.getColumns(null, schema, table, null);
    }

    private static boolean isColumnOfTable(ResultSet resultSet, String schema, String table) throws SQLException {
        if (!table.equalsIgnoreCase(resultSet.getString("TABLE_NAME"))) {
            return false;
        }

        String tableSchema = resultSet.getString("TABLE_SCHEM");

        if (tableSchema == null) {
            tableSchema = resultSet.getString("TABLE_CAT");
        }

        return tableSchema == null || tableSchema.equalsIgnoreCase(schema);
    }

    private static @Nullable Object toColumnValue(@Nullable Object value, int columnDataType) {
        Object columnValue = value instanceof Map || value instanceof Collection ? JsonUtils.write(value) : value;

        if (!(columnValue instanceof String string)) {
            return columnValue;
        }

        return switch (columnDataType) {
            case Types.BIGINT, Types.BIT, Types.BOOLEAN, Types.DECIMAL, Types.DOUBLE, Types.FLOAT, Types.INTEGER,
                Types.NUMERIC, Types.REAL, Types.SMALLINT, Types.TIME, Types.TINYINT -> string.isBlank()
                    ? null : new SqlParameterValue(columnDataType, string.trim());
            case Types.OTHER -> new SqlParameterValue(columnDataType, string);
            default -> string;
        };
    }

    private static Object parseDateTime(String dateTimeString) {
        try {
            return OffsetDateTime.parse(dateTimeString, DateTimeFormatter.ISO_OFFSET_DATE_TIME);
        } catch (DateTimeParseException dateTimeParseException) {
            return parseUnknownFormat(dateTimeString);
        }
    }

    /**
     * Attempts to parse a date/time string using a list of predefined formats. Tries to parse as LocalDateTime first,
     * then LocalDate.
     *
     * @param dateString The string to parse.
     * @return A LocalDateTime or LocalDate object, or null if parsing fails with all formats.
     */
    private static Object parseUnknownFormat(String dateString) {
        Objects.requireNonNull(dateString, "Date string cannot be null");

        for (DateTimeFormatter formatter : DATE_TIME_FORMATTERS) {
            try {
                return LocalDateTime.parse(dateString, formatter);
            } catch (DateTimeParseException e1) {
                try {
                    return LocalDate.parse(dateString, formatter);
                } catch (DateTimeParseException e2) {
                    if (log.isTraceEnabled()) {
                        log.trace("Unable to parse date string: {} with formatter: {}", dateString, formatter);
                    }
                }
            }
        }

        throw new ConfigurationException(
            "Unable to parse date string: " + dateString, ComponentErrorType.INVALID_DATE_STRING);
    }
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.tenant.repository;

import com.bytechef.ee.tenant.util.TenantUtils;
import com.bytechef.platform.user.util.UserIdentifierUtils;
import com.bytechef.tenant.TenantIdValidator;
import com.bytechef.tenant.constant.TenantConstants;
import com.bytechef.tenant.domain.Tenant;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.stereotype.Repository;

/**
 * Repository for multi-tenant operations. Uses parameterized queries for user input to prevent SQL injection. Schema
 * names cannot be parameterized in PostgreSQL, so tenant ID validation is used for DDL operations.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Repository
public class TenantRepository {

    private static final String USER_IDENTITY_LOCK_PREFIX = "user-identity:";

    private final DataSource dataSource;

    @SuppressFBWarnings("EI")
    public TenantRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public String findTenantIdByOrganizationName(String organizationName) {
        List<String[]> tenantIds = findTenantIdsByQueryWithParam(
            "organization",
            tenantId -> "SELECT '%s' FROM %s.organization c WHERE UPPER(c.name) = UPPER(?)".formatted(
                tenantId, TenantUtils.getDatabaseSchema(tenantId)),
            organizationName,
            1);

        if (tenantIds.size() > 1) {
            throw new RuntimeException(
                "More than one row with the given identifier organizationName=" + organizationName);
        }

        if (!tenantIds.isEmpty()) {
            return tenantIds.getFirst()[0];
        }

        return null;
    }

    /**
     * Retrieves all tenant schema names from the database.
     *
     * <p>
     * <b>Security Note:</b> The SQL_INJECTION_JDBC suppression is safe because the query uses only a constant prefix
     * ({@code TenantConstants.TENANT_PREFIX}) with no user input. The LIKE pattern is hardcoded.
     */
    @SuppressFBWarnings("SQL_INJECTION_JDBC")
    public List<String> findTenantIds() {
        List<String> tenants = new ArrayList<>();

        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            ResultSet resultSet =
                statement.executeQuery(
                    "SELECT schema_name FROM information_schema.schemata WHERE schema_name LIKE '%s'".formatted(
                        TenantConstants.TENANT_PREFIX + '%'));

            while (resultSet.next()) {
                String schemaName = resultSet.getString(1);

                if (schemaName.equals(TenantConstants.TENANT_PREFIX)) {
                    continue;
                }

                tenants.add(getTenantId(schemaName));
            }
        } catch (SQLException sqle) {
            throw new RuntimeException(sqle.getMessage(), sqle);
        }

        return tenants;
    }

    public List<String> findTenantIdsBySimilarUserEmail(String email) {
        return getTenantIds(findUsersBySimilarEmail(email));
    }

    public List<String> findTenantIdsBySimilarUserLogin(String login) {
        return getTenantIds(findUsersBySimilarLogin(login));
    }

    public List<String> findTenantIdsByUserEmail(String email) {
        return getTenantIds(filterSameIdentifier(findUsersBySimilarEmail(email), email));
    }

    public List<String> findTenantIdsByUserLogin(String login) {
        return getTenantIds(filterSameIdentifier(findUsersBySimilarLogin(login), login));
    }

    public List<String> findTenantIdsByUserProvider(String authProvider, String providerId) {
        List<String[]> rows = findTenantIdsByQueryWithParam(
            findTenantIdsWithColumn("user", "provider_id"),
            tenantId -> "SELECT '%s', u.auth_provider FROM %s.user u WHERE u.provider_id = ?".formatted(
                tenantId, TenantUtils.getDatabaseSchema(tenantId)),
            providerId,
            2);

        return getTenantIds(
            rows.stream()
                .filter(row -> authProvider.equals(row[1]))
                .toList());
    }

    public List<Tenant> findTenants() {
        List<String[]> rows =
            findTenantIdsByColumnNames(
                "company",
                tenantId -> "SELECT '%s', c.id, c.name FROM %s.company c".formatted(
                    tenantId, TenantUtils.getDatabaseSchema(tenantId)),
                3);

        return rows.stream()
            .map(row -> {
                Tenant tenant = new Tenant();

                tenant.setTenantId(row[0]);
                tenant.setCompanyId(row[1]);
                tenant.setCompanyName(row[2]);

                return tenant;
            })
            .collect(Collectors.toList());
    }

    /**
     * Creates a new tenant schema. Tenant ID is validated to prevent SQL injection.
     *
     * @param tenantId the tenant identifier (must match pattern: alphanumeric, underscore, hyphen)
     * @throws IllegalArgumentException if tenantId contains invalid characters
     */
    @SuppressFBWarnings("SQL_INJECTION_JDBC")
    public void createTenant(String tenantId) {
        validateTenantId(tenantId);

        String schema = TenantUtils.getDatabaseSchema(tenantId);

        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA %s".formatted(schema));
        } catch (SQLException e) {
            throw new RuntimeException(e.getMessage(), e);
        }
    }

    /**
     * Retrieves the maximum tenant ID from existing schemas.
     *
     * <p>
     * <b>Security Note:</b> The SQL_INJECTION_JDBC suppression is safe because the query uses only a constant prefix
     * ({@code TenantConstants.TENANT_PREFIX}) with no user input. The LIKE pattern is hardcoded.
     */
    @SuppressFBWarnings("SQL_INJECTION_JDBC")
    public String findMaxTenantId() {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            ResultSet resultSet =
                statement.executeQuery(
                    "SELECT MAX(schema_name) FROM information_schema.schemata WHERE schema_name LIKE '%s'".formatted(
                        TenantConstants.TENANT_PREFIX + '%'));

            if (resultSet.next()) {
                String schemaName = resultSet.getString(1);

                return getTenantId(schemaName);
            }
        } catch (SQLException e) {
            throw new RuntimeException(e.getMessage(), e);
        }

        return "000000";
    }

    /**
     * Deletes a tenant schema. Tenant ID is validated to prevent SQL injection.
     *
     * @param tenantId the tenant identifier (must match pattern: alphanumeric, underscore, hyphen)
     * @throws IllegalArgumentException if tenantId contains invalid characters
     */
    @SuppressFBWarnings("SQL_INJECTION_JDBC")
    public void deleteTenant(String tenantId) {
        validateTenantId(tenantId);

        String schema = TenantUtils.getDatabaseSchema(tenantId);

        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA %s CASCADE".formatted(schema));
        } catch (SQLException e) {
            throw new RuntimeException(e.getMessage(), e);
        }
    }

    public void lockUserIdentity(String identity) {
        Connection connection = DataSourceUtils.getConnection(dataSource);

        try (PreparedStatement preparedStatement = connection.prepareStatement(
            "SELECT pg_advisory_xact_lock(hashtextextended(?, 0))")) {

            preparedStatement.setString(1, USER_IDENTITY_LOCK_PREFIX + identity.toLowerCase(Locale.ROOT));

            preparedStatement.execute();
        } catch (SQLException e) {
            throw new RuntimeException(e.getMessage(), e);
        } finally {
            DataSourceUtils.releaseConnection(connection, dataSource);
        }
    }

    public String findTenantIdByUserActivationKey(String activationKey) {
        List<String[]> tenantIds = findTenantIdsByQueryWithParam(
            "user",
            tenantId -> "SELECT '%s' FROM %s.user u WHERE UPPER(u.activation_key) = UPPER(?)".formatted(
                tenantId, TenantUtils.getDatabaseSchema(tenantId)),
            activationKey,
            1);

        if (tenantIds.size() > 1) {
            throw new RuntimeException(
                "More than one row with the given identifier activationKey=" + activationKey);
        }

        if (!tenantIds.isEmpty()) {
            return tenantIds.getFirst()[0];
        }

        return null;
    }

    public String findTenantIdByUserResetKey(String resetKey) {
        List<String[]> tenantIds = findTenantIdsByQueryWithParam(
            "user",
            tenantId -> "SELECT '%s' FROM %s.user u WHERE UPPER(u.reset_key) = UPPER(?)".formatted(
                tenantId, TenantUtils.getDatabaseSchema(tenantId)),
            resetKey,
            1);

        if (tenantIds.size() > 1) {
            throw new RuntimeException(
                "More than one row with the given identifier resetKey=" + resetKey);
        }

        if (!tenantIds.isEmpty()) {
            return tenantIds.getFirst()[0];
        }

        return null;
    }

    protected List<String[]> findTenantIdsByQueryWithParam(
        String tableName, Function<String, String> query, String param, int columns) {

        return findTenantIdsByQueryWithParam(findTenantIdsWithTable(tableName), query, param, columns);
    }

    /**
     * Executes a parameterized query across all tenant schemas using PreparedStatement. This method prevents SQL
     * injection by using parameter binding for user input.
     *
     * <p>
     * <b>Security Note:</b> The SQL_INJECTION_JDBC suppression is safe because: (1) User input is bound via
     * PreparedStatement parameter, (2) Schema names are derived from system-controlled tenant IDs that are validated by
     * {@link #validateTenantId(String)}, and (3) PostgreSQL does not support parameterized schema names in queries.
     *
     * @param queryTemplate function that generates a query template with ? placeholder for each tenant
     * @param parameter     the parameter value to bind (user input)
     * @param columns       number of columns to retrieve
     * @return list of result rows
     */
    @SuppressFBWarnings("SQL_INJECTION_JDBC")
    private List<String[]> findTenantIdsByQueryWithParam(
        List<String> tenantIds, Function<String, String> queryTemplate, String parameter, int columns) {

        List<String[]> rows = new ArrayList<>();

        if (tenantIds.isEmpty()) {
            return Collections.emptyList();
        }

        try (Connection connection = dataSource.getConnection()) {
            for (String tenantId : tenantIds) {
                String query = queryTemplate.apply(tenantId);

                try (PreparedStatement preparedStatement = connection.prepareStatement(query)) {
                    preparedStatement.setString(1, parameter);

                    try (ResultSet resultSet = preparedStatement.executeQuery()) {
                        while (resultSet.next()) {
                            String[] row = new String[columns];

                            for (int i = 1; i <= columns; i++) {
                                row[i - 1] = resultSet.getString(i);
                            }

                            rows.add(row);
                        }
                    }
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException(e.getMessage(), e);
        }

        return rows;
    }

    /**
     * Executes a query across all tenant schemas without user input parameters. Used for queries that don't accept
     * user-provided values (e.g., findTenants).
     *
     * <p>
     * <b>Security Note:</b> The SQL_INJECTION_JDBC suppression is safe because: (1) This method accepts no user input,
     * (2) Schema names are derived from system-controlled tenant IDs retrieved from the database, and (3) PostgreSQL
     * does not support parameterized schema names in queries.
     */
    @SuppressFBWarnings("SQL_INJECTION_JDBC")
    protected List<String[]> findTenantIdsByColumnNames(
        String tableName, Function<String, String> query, int columns) {

        List<String[]> rows = new ArrayList<>();

        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            List<String> tenantIds = findTenantIdsWithTable(tableName);

            if (tenantIds.isEmpty()) {
                return Collections.emptyList();
            }

            StringBuilder sb = new StringBuilder();

            for (int i = 0; i < tenantIds.size(); i++) {
                String tenantId = tenantIds.get(i);

                sb.append(query.apply(tenantId));

                if (i < tenantIds.size() - 1) {
                    sb.append(" UNION ");
                }
            }

            ResultSet resultSet = statement.executeQuery(sb.toString());

            while (resultSet.next()) {
                String[] row = new String[columns];

                for (int i = 1; i <= columns; i++) {
                    row[i - 1] = resultSet.getString(i);
                }

                rows.add(row);
            }
        } catch (SQLException e) {
            throw new RuntimeException(e.getMessage(), e);
        }

        return rows;
    }

    private static List<String[]> filterSameIdentifier(List<String[]> rows, String identifier) {
        return rows.stream()
            .filter(row -> UserIdentifierUtils.isSame(row[1], identifier))
            .toList();
    }

    private List<String[]> findUsersBySimilarEmail(String email) {
        if (email == null) {
            return List.of();
        }

        return findTenantIdsByQueryWithParam(
            "user",
            tenantId -> "SELECT '%s', u.email FROM %s.user u WHERE UPPER(u.email) = UPPER(?)".formatted(
                tenantId, TenantUtils.getDatabaseSchema(tenantId)),
            UserIdentifierUtils.normalize(email),
            2);
    }

    private List<String[]> findUsersBySimilarLogin(String login) {
        if (login == null) {
            return List.of();
        }

        return findTenantIdsByQueryWithParam(
            "user",
            tenantId -> "SELECT '%s', u.login FROM %s.user u WHERE UPPER(u.login) = UPPER(?)".formatted(
                tenantId, TenantUtils.getDatabaseSchema(tenantId)),
            UserIdentifierUtils.normalize(login),
            2);
    }

    private static List<String> getTenantIds(List<String[]> rows) {
        return rows.stream()
            .map(row -> row[0])
            .collect(Collectors.toList());
    }

    private List<String> findTenantIdsWithColumn(String tableName, String columnName) {
        return findTenantIdsBySchemaQuery(
            "SELECT table_schema FROM information_schema.columns WHERE table_schema = ANY (?) AND table_name = ? AND " +
                "column_name = ?",
            tableName, columnName);
    }

    private List<String> findTenantIdsWithTable(String tableName) {
        return findTenantIdsBySchemaQuery(
            "SELECT table_schema FROM information_schema.tables WHERE table_schema = ANY (?) AND table_name = ?",
            tableName);
    }

    @SuppressFBWarnings("SQL_INJECTION_JDBC")
    private List<String> findTenantIdsBySchemaQuery(String query, String... params) {
        List<String> tenantIds = new ArrayList<>();
        List<String> schemaNames = findTenantIds().stream()
            .map(TenantUtils::getDatabaseSchema)
            .toList();

        if (schemaNames.isEmpty()) {
            return tenantIds;
        }

        try (Connection connection = dataSource.getConnection();
            PreparedStatement preparedStatement = connection.prepareStatement(query)) {

            preparedStatement.setArray(1, connection.createArrayOf("varchar", schemaNames.toArray()));

            for (int i = 0; i < params.length; i++) {
                preparedStatement.setString(i + 2, params[i]);
            }

            try (ResultSet resultSet = preparedStatement.executeQuery()) {
                Set<String> readySchemaNames = new HashSet<>();

                while (resultSet.next()) {
                    readySchemaNames.add(resultSet.getString(1));
                }

                for (String schemaName : schemaNames) {
                    if (readySchemaNames.contains(schemaName)) {
                        tenantIds.add(getTenantId(schemaName));
                    }
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException(e.getMessage(), e);
        }

        return tenantIds;
    }

    private static String getTenantId(String schemaName) {
        if (schemaName == null) {
            return "000000";
        } else {
            return schemaName.replace(TenantConstants.TENANT_PREFIX + "_", "");
        }
    }

    /**
     * Validates that tenantId contains only safe characters to prevent SQL injection in DDL statements. Schema names
     * cannot be parameterized in PostgreSQL, so validation is required.
     *
     * @param tenantId the tenant identifier to validate
     * @throws IllegalArgumentException if tenantId contains invalid characters
     */
    private static void validateTenantId(String tenantId) {
        TenantIdValidator.validate(tenantId);
    }
}

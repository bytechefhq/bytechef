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

package com.bytechef.tenant.sql;

import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.access.TenantAccessGuard;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.PrintWriter;
import java.sql.Connection;
import java.sql.ConnectionBuilder;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.util.Locale;
import java.util.Objects;
import javax.sql.DataSource;
import org.apache.commons.lang3.StringUtils;

/**
 * @author Igor Beslic
 */
public abstract class BaseDataSource implements DataSource {

    private static final String SET_SEARCH_PATH_STATEMENT = "SET search_path TO ";

    private final DataSource dataSource;
    private final TenantAccessGuard tenantAccessGuard;

    /**
     * Creates a data source that treats every tenant as active.
     */
    @SuppressFBWarnings("EI")
    public BaseDataSource(DataSource dataSource) {
        this(dataSource, new TenantAccessGuard(() -> null));
    }

    /**
     * Creates a data source that opens no connection for a tenant refused by the guard.
     */
    @SuppressFBWarnings("EI")
    public BaseDataSource(DataSource dataSource, TenantAccessGuard tenantAccessGuard) {
        this.dataSource = dataSource;
        this.tenantAccessGuard = tenantAccessGuard;
    }

    @Override
    public boolean isWrapperFor(Class<?> iface) throws SQLException {
        return dataSource.isWrapperFor(iface);
    }

    @Override
    public <T> T unwrap(Class<T> iface) throws SQLException {
        return dataSource.unwrap(iface);
    }

    @Override
    public java.util.logging.Logger getParentLogger() throws SQLFeatureNotSupportedException {
        return dataSource.getParentLogger();
    }

    protected DataSource getDataSource() {
        return dataSource;
    }

    @Override
    public int getLoginTimeout() throws SQLException {
        return dataSource.getLoginTimeout();
    }

    @Override
    public void setLoginTimeout(int seconds) throws SQLException {
        dataSource.setLoginTimeout(seconds);
    }

    @Override
    public PrintWriter getLogWriter() throws SQLException {
        return dataSource.getLogWriter();
    }

    @Override
    public void setLogWriter(PrintWriter out) throws SQLException {
        dataSource.setLogWriter(out);
    }

    @Override
    public ConnectionBuilder createConnectionBuilder() throws SQLException {
        return dataSource.createConnectionBuilder();
    }

    @Override
    public Connection getConnection() throws SQLException {
        tenantAccessGuard.checkCurrentTenant();

        Connection connection = dataSource.getConnection();

        setSearchPath(connection);

        return connection;
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        tenantAccessGuard.checkCurrentTenant();

        Connection connection = dataSource.getConnection(username, password);

        setSearchPath(connection);

        return connection;
    }

    /**
     * Sets the search_path to the current tenant's schema. Method handles setting the search path for both vector and
     * classic schema.
     *
     * <p>
     * <b>Note:</b> This method is responsible for setting the database tenant in multitenant environments. If one
     * relies on this API class and does not depend on the multitenant database, this method can be safely ignored.
     * </p>
     * <p>
     * <b>Security Note:</b> PostgreSQL does not accept bind parameters for identifiers, so the statement is built from
     * the constant prefix and schema names quoted by {@link SqlIdentifierUtils#quoteIdentifier(String)}. The tenant id
     * those names derive from is validated by {@link TenantContext} when it is set.
     * </p>
     * <p>
     * The {@code public} schema is always appended as a fallback so that objects installed there (e.g. the pgvector
     * extension's {@code vector} type and its operators such as {@code <=>}) remain resolvable without explicit schema
     * qualification, even when the tenant schema is searched first. The exception is the teardown of a deleted tenant,
     * see {@link TenantAccessGuard#runAsTeardown}, which must never reach the rows of {@code public}.
     * </p>
     */
    @SuppressFBWarnings({
        "SQL_INJECTION_JDBC", "SQL_PREPARED_STATEMENT_GENERATED_FROM_NONCONSTANT_STRING"
    })
    protected void setSearchPath(Connection connection) throws SQLException {
        // Tenant schemas are created with unquoted names, which PostgreSQL stores in lower case

        String currentDatabaseSchema = StringUtils.lowerCase(
            TenantContext.getCurrentDatabaseSchema(getVectorSchemaSuffix()), Locale.ROOT);

        boolean tenantSchemaOnly = Objects.equals(currentDatabaseSchema, TenantContext.DEFAULT_TENANT_ID) ||
            TenantAccessGuard.isTeardown();

        String searchPath = tenantSchemaOnly
            ? SqlIdentifierUtils.quoteIdentifier(currentDatabaseSchema)
            : SqlIdentifierUtils.quoteIdentifier(currentDatabaseSchema) + ", " +
                SqlIdentifierUtils.quoteIdentifier(TenantContext.DEFAULT_TENANT_ID);

        try (PreparedStatement statement =
            connection.prepareStatement(SET_SEARCH_PATH_STATEMENT + searchPath)) {

            statement.execute();
        }
    }

    /**
     * Each tenant might have both vector and classic schema. Vector schema suffix designates the schema where vector
     * data is stored.
     *
     * @return prefix for vector schema
     */
    protected String getVectorSchemaSuffix() {
        return null;
    }
}

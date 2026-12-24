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

package com.bytechef.atlas.execution.repository.jdbc.migration;

import java.sql.Connection;
import liquibase.change.custom.CustomTaskChange;
import liquibase.database.Database;
import liquibase.database.jvm.JdbcConnection;
import liquibase.exception.CustomChangeException;
import liquibase.exception.ValidationErrors;
import liquibase.resource.ResourceAccessor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

/**
 * @author Ivica Cardic
 */
public class WaitingJobStatusChange implements CustomTaskChange {

    private int movedJobCount;

    @Override
    public void execute(Database database) throws CustomChangeException {
        if (!(database.getConnection() instanceof JdbcConnection jdbcConnection)) {
            throw new CustomChangeException("Expected a JDBC connection, got " + database.getConnection());
        }

        Connection connection = jdbcConnection.getUnderlyingConnection();

        SingleConnectionDataSource dataSource = new SingleConnectionDataSource(connection, true);

        WaitingJobStatusMigrator waitingJobStatusMigrator = new WaitingJobStatusMigrator(new JdbcTemplate(dataSource));

        movedJobCount = waitingJobStatusMigrator.migrate();
    }

    @Override
    public String getConfirmationMessage() {
        return "Moved " + movedJobCount + " waiting jobs to the status WAITING";
    }

    @Override
    public void setFileOpener(ResourceAccessor resourceAccessor) {
        movedJobCount = 0;
    }

    @Override
    public void setUp() {
        movedJobCount = 0;
    }

    @Override
    public ValidationErrors validate(Database database) {
        return new ValidationErrors();
    }
}

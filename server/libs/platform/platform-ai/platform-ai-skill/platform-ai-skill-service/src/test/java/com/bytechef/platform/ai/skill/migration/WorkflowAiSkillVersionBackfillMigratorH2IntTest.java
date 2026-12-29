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

package com.bytechef.platform.ai.skill.migration;

import com.bytechef.test.config.h2.H2DataSourceConfiguration;
import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;

/**
 * @author Ivica Cardic
 */
class WorkflowAiSkillVersionBackfillMigratorH2IntTest extends AbstractWorkflowAiSkillVersionBackfillMigratorIntTest {

    @Override
    protected Connection openConnection() throws SQLException {
        DataSource dataSource = new H2DataSourceConfiguration().dataSource();

        return dataSource.getConnection();
    }
}

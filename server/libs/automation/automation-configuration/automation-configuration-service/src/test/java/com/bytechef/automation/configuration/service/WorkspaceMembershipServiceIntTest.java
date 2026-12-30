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

package com.bytechef.automation.configuration.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.automation.configuration.config.ProjectIntTestConfiguration;
import com.bytechef.automation.configuration.config.ProjectIntTestConfigurationSharedMocks;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.event.WorkspaceMembershipUserDeletionListener;
import com.bytechef.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.platform.user.event.UserDeletingEvent;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = ProjectIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
@ProjectIntTestConfigurationSharedMocks
class WorkspaceMembershipServiceIntTest {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    @Autowired
    private WorkspaceMembershipService workspaceMembershipService;

    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void beforeEach() {
        jdbcTemplate = new JdbcTemplate(dataSource);

        Workspace workspace = workspaceRepository.save(new Workspace("test"));

        insertWorkspaceUser(workspace.getId(), 1L);
        insertWorkspaceUser(workspace.getId(), 2L);
    }

    @AfterEach
    void afterEach() {
        jdbcTemplate.update("DELETE FROM workspace_user");

        workspaceRepository.deleteAll();
    }

    @Test
    void testRemoveUserFromWorkspacesRemovesOnlyTheMembershipsOfThatUser() {
        workspaceMembershipService.removeUserFromWorkspaces(1L);

        assertThat(getWorkspaceUserUserIds()).containsExactly(2L);
    }

    @Test
    void testUserDeletingEventRemovesTheMembershipsOfTheUser() {
        WorkspaceMembershipUserDeletionListener workspaceMembershipUserDeletionListener =
            new WorkspaceMembershipUserDeletionListener(workspaceMembershipService);

        workspaceMembershipUserDeletionListener.onUserDeleting(new UserDeletingEvent(2L));

        assertThat(getWorkspaceUserUserIds()).containsExactly(1L);
    }

    private List<Long> getWorkspaceUserUserIds() {
        return jdbcTemplate.queryForList("SELECT user_id FROM workspace_user", Long.class);
    }

    private void insertWorkspaceUser(long workspaceId, long userId) {
        jdbcTemplate.update(
            "INSERT INTO workspace_user (workspace_id, user_id, created_date, created_by, last_modified_date, " +
                "last_modified_by, version) VALUES (?, ?, now(), 'test', now(), 'test', 0)",
            workspaceId, userId);
    }
}

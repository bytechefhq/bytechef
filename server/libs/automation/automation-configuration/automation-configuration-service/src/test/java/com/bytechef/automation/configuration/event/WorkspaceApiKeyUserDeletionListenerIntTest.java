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

package com.bytechef.automation.configuration.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

import com.bytechef.automation.configuration.config.ProjectIntTestConfiguration;
import com.bytechef.automation.configuration.config.ProjectIntTestConfigurationSharedMocks;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.domain.WorkspaceApiKey;
import com.bytechef.automation.configuration.repository.WorkspaceApiKeyRepository;
import com.bytechef.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import com.bytechef.platform.user.event.UserDeletingEvent;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.Objects;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = ProjectIntTestConfiguration.class)
@Import({
    PostgreSQLContainerConfiguration.class, WorkspaceApiKeyUserDeletionListener.class
})
@ProjectIntTestConfigurationSharedMocks
class WorkspaceApiKeyUserDeletionListenerIntTest {

    private static final long OTHER_USER_ID = 2L;
    private static final long USER_ID = 1L;

    @Autowired
    private ApplicationEventPublisher applicationEventPublisher;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private WorkspaceApiKeyRepository workspaceApiKeyRepository;

    @MockitoSpyBean
    private WorkspaceApiKeyService workspaceApiKeyService;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    private long workspaceId;

    @BeforeEach
    void beforeEach() {
        Workspace workspace = workspaceRepository.save(new Workspace("test"));

        workspaceId = workspace.getId();
    }

    @AfterEach
    void afterEach() {
        workspaceApiKeyRepository.deleteAll();
        workspaceRepository.deleteAll();

        jdbcTemplate.update("DELETE FROM api_key");
    }

    @Test
    void testOnUserDeletingDeletesEachBindingThroughTheAuditedMethod() {
        WorkspaceApiKey firstWorkspaceApiKey = saveWorkspaceApiKey("first", USER_ID);
        WorkspaceApiKey secondWorkspaceApiKey = saveWorkspaceApiKey("second", USER_ID);
        WorkspaceApiKey otherWorkspaceApiKey = saveWorkspaceApiKey("other", OTHER_USER_ID);

        applicationEventPublisher.publishEvent(new UserDeletingEvent(USER_ID));

        assertThat(workspaceApiKeyRepository.findAll()).extracting(WorkspaceApiKey::getId)
            .containsExactly(otherWorkspaceApiKey.getId());

        verify(workspaceApiKeyService).deleteWorkspaceApiKey(firstWorkspaceApiKey.getApiKeyId());
        verify(workspaceApiKeyService).deleteWorkspaceApiKey(secondWorkspaceApiKey.getApiKeyId());
    }

    private WorkspaceApiKey saveWorkspaceApiKey(String name, long userId) {
        Long apiKeyId = Objects.requireNonNull(
            jdbcTemplate.queryForObject(
                """
                    INSERT INTO api_key (name, secret_key, user_id, type, environment, created_date, created_by,
                        last_modified_date, last_modified_by)
                    VALUES (?, ?, ?, 0, 0, now(), 'test', now(), 'test')
                    RETURNING id
                    """,
                Long.class, name, name, userId));

        return workspaceApiKeyRepository.save(new WorkspaceApiKey(apiKeyId, workspaceId));
    }
}

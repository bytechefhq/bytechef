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

package com.bytechef.automation.datasync.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.repository.WorkflowCrudRepository;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.ProjectWorkflowRepository;
import com.bytechef.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.automation.configuration.security.ResourceOwnershipResolver.ResourceOwner;
import com.bytechef.automation.datasync.config.AutomationDataSyncIntTestConfiguration;
import com.bytechef.automation.datasync.config.AutomationDataSyncIntTestConfiguration.WorkspaceConnectionFixture;
import com.bytechef.automation.datasync.domain.DataSyncElement;
import com.bytechef.automation.datasync.domain.DataSyncElement.Kind;
import com.bytechef.automation.datasync.facade.DataSyncFacade;
import com.bytechef.automation.datasync.repository.DataSyncElementRepository;
import com.bytechef.automation.datasync.repository.DataSyncRepository;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = AutomationDataSyncIntTestConfiguration.class,
    properties = "bytechef.workflow.repository.jdbc.enabled=true")
@Import(PostgreSQLContainerConfiguration.class)
class DataSyncOwnershipResolverIntTest {

    @Autowired
    private DataSyncElementOwnershipResolver dataSyncElementOwnershipResolver;

    @Autowired
    private DataSyncElementRepository dataSyncElementRepository;

    @Autowired
    private DataSyncFacade dataSyncFacade;

    @Autowired
    private DataSyncOwnershipResolver dataSyncOwnershipResolver;

    @Autowired
    private DataSyncRepository dataSyncRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectWorkflowRepository projectWorkflowRepository;

    @Autowired
    private WorkflowCrudRepository workflowCrudRepository;

    @Autowired
    private WorkspaceConnectionFixture workspaceConnectionFixture;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    private long workspaceId;

    @BeforeEach
    void beforeEach() {
        Workspace workspace = workspaceRepository.save(new Workspace("ownership-workspace"));

        workspaceId = workspace.getId();

        workspaceConnectionFixture.create(workspaceId);
    }

    @AfterEach
    void afterEach() {
        dataSyncElementRepository.deleteAll();
        dataSyncRepository.deleteAll();
        projectWorkflowRepository.deleteAll();

        for (Workflow workflow : workflowCrudRepository.findAll()) {
            workflowCrudRepository.deleteById(workflow.getId());
        }

        projectRepository.deleteAll();
        workspaceConnectionFixture.deleteAll();
        workspaceRepository.deleteAll();
    }

    @Test
    void testDataSyncResolvesToItsWorkspace() {
        long id = createDataSync();

        assertThat(dataSyncOwnershipResolver.resourceType()).isEqualTo("DataSync");
        assertThat(dataSyncOwnershipResolver.resolveOwner(id)).isEqualTo(ResourceOwner.ofWorkspace(workspaceId));
        assertThat(dataSyncOwnershipResolver.resolveOwner(id + 1)).isEqualTo(ResourceOwner.unknown());
    }

    @Test
    void testElementResolvesThroughItsDataSync() {
        long id = createDataSync();

        DataSyncElement dataSyncElement = dataSyncFacade.setDataSyncElement(
            id, Kind.SOURCE, "csvFile", 1, "read", Map.of(), 1L);

        long elementId = dataSyncElement.getId();

        assertThat(dataSyncElementOwnershipResolver.resourceType()).isEqualTo("DataSyncElement");
        assertThat(dataSyncElementOwnershipResolver.resolveOwner(elementId))
            .isEqualTo(ResourceOwner.ofWorkspace(workspaceId));
        assertThat(dataSyncElementOwnershipResolver.resolveOwner(elementId + 1)).isEqualTo(ResourceOwner.unknown());
    }

    @Test
    void testElementOfADeletedDataSyncResolvesToUnknown() {
        long id = createDataSync();

        DataSyncElement dataSyncElement = dataSyncFacade.setDataSyncElement(
            id, Kind.SOURCE, "csvFile", 1, "read", Map.of(), 1L);

        dataSyncFacade.deleteDataSync(id);

        assertThat(dataSyncOwnershipResolver.resolveOwner(id)).isEqualTo(ResourceOwner.unknown());
        assertThat(dataSyncElementOwnershipResolver.resolveOwner(dataSyncElement.getId()))
            .isEqualTo(ResourceOwner.unknown());
    }

    private long createDataSync() {
        return dataSyncFacade.createDataSync("Sync", null, workspaceId, null)
            .dataSync()
            .getId();
    }
}

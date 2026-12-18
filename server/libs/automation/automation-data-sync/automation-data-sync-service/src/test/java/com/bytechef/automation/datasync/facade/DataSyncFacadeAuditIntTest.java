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

package com.bytechef.automation.datasync.facade;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.repository.WorkflowCrudRepository;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.ProjectWorkflowRepository;
import com.bytechef.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.automation.datasync.audit.DataSyncAuditEvents;
import com.bytechef.automation.datasync.config.AutomationDataSyncIntTestConfiguration;
import com.bytechef.automation.datasync.config.AutomationDataSyncIntTestConfiguration.WorkspaceConnectionFixture;
import com.bytechef.automation.datasync.config.DataSyncAuditIntTestConfiguration;
import com.bytechef.automation.datasync.domain.DataSync;
import com.bytechef.automation.datasync.domain.DataSync.TriggerType;
import com.bytechef.automation.datasync.domain.DataSyncElement;
import com.bytechef.automation.datasync.domain.DataSyncElement.Kind;
import com.bytechef.automation.datasync.dto.DataSyncDTO;
import com.bytechef.automation.datasync.dto.DataSyncElementChangeDTO;
import com.bytechef.automation.datasync.repository.DataSyncElementRepository;
import com.bytechef.automation.datasync.repository.DataSyncRepository;
import com.bytechef.ee.platform.audit.domain.AuditEventFilter;
import com.bytechef.ee.platform.audit.domain.PersistentAuditEvent;
import com.bytechef.ee.platform.audit.repository.PersistenceAuditEventRepository;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = {
        AutomationDataSyncIntTestConfiguration.class, DataSyncAuditIntTestConfiguration.class
    },
    properties = "bytechef.workflow.repository.jdbc.enabled=true")
@Import(PostgreSQLContainerConfiguration.class)
class DataSyncFacadeAuditIntTest {

    @Autowired
    private DataSyncElementRepository dataSyncElementRepository;

    @Autowired
    private DataSyncFacade dataSyncFacade;

    @Autowired
    private DataSyncRepository dataSyncRepository;

    @Autowired
    private PersistenceAuditEventRepository persistenceAuditEventRepository;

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

    private Long workspaceId;

    @BeforeEach
    void beforeEach() {
        Workspace workspace = workspaceRepository.save(new Workspace("data-sync-audit"));

        workspaceId = workspace.getId();

        workspaceConnectionFixture.create(workspaceId);

        persistenceAuditEventRepository.deleteAll();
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
        persistenceAuditEventRepository.deleteAll();
    }

    @Test
    void testCreateDataSyncRecordsTheNewDataSync() {
        DataSyncDTO dataSyncDTO = dataSyncFacade.createDataSync("Contacts", null, workspaceId, null);

        assertThat(findSingleEventData(DataSyncAuditEvents.DATA_SYNC_CREATED))
            .containsEntry("dataSyncId", String.valueOf(getDataSyncId(dataSyncDTO)))
            .containsEntry("projectId", String.valueOf(dataSyncDTO.projectId()))
            .containsEntry("workspaceId", String.valueOf(workspaceId));
    }

    @Test
    void testDeleteDataSyncRecordsTheDeletedDataSync() {
        long dataSyncId = createDataSync();

        dataSyncFacade.deleteDataSync(dataSyncId);

        assertThat(findSingleEventData(DataSyncAuditEvents.DATA_SYNC_DELETED))
            .containsEntry("dataSyncId", String.valueOf(dataSyncId));
    }

    @Test
    void testImportDataSyncRecordsTheImportedDataSync() {
        String exportedDataSync = dataSyncFacade.exportDataSync(createDataSync());

        DataSyncDTO dataSyncDTO = dataSyncFacade.importDataSync(workspaceId, exportedDataSync, null);

        assertThat(findSingleEventData(DataSyncAuditEvents.DATA_SYNC_IMPORTED))
            .containsEntry("dataSyncId", String.valueOf(getDataSyncId(dataSyncDTO)))
            .containsEntry("projectId", String.valueOf(dataSyncDTO.projectId()))
            .containsEntry("workspaceId", String.valueOf(workspaceId));
    }

    @Test
    void testSetAndUpdateDataSyncElementRecordNoParametersOrConnection() {
        long dataSyncId = createDataSync();

        DataSyncElement dataSyncElement = dataSyncFacade.setDataSyncElement(
            dataSyncId, Kind.SOURCE, "csvFile", 1, "read", Map.of("path", "/private/contacts.csv"), 77L);

        String dataSyncElementId = String.valueOf(dataSyncElement.getId());

        assertThat(findSingleEventData(DataSyncAuditEvents.DATA_SYNC_ELEMENT_SET))
            .containsEntry("dataSyncId", String.valueOf(dataSyncId))
            .containsEntry("dataSyncElementId", dataSyncElementId)
            .containsEntry("kind", "SOURCE")
            .doesNotContainKeys("parameters", "connectionId");

        dataSyncFacade.updateDataSyncElement(
            dataSyncElement.getId(), Map.of("path", "/private/customers.csv"), 78L);

        assertThat(findSingleEventData(DataSyncAuditEvents.DATA_SYNC_ELEMENT_UPDATED))
            .containsEntry("dataSyncElementId", dataSyncElementId)
            .doesNotContainKeys("parameters", "connectionId");
    }

    @Test
    void testChangingADataSyncElementRecordsTheElement() {
        long dataSyncId = createDataSync();

        DataSyncElementChangeDTO dataSyncElementChangeDTO = dataSyncFacade.setDataSyncElement(
            dataSyncId, Kind.SOURCE, "csvFile", 1, "read", Map.of("path", "/private/contacts.csv"), 77L, false);

        DataSyncElement dataSyncElement = dataSyncElementChangeDTO.element();

        assertThat(findSingleEventData(DataSyncAuditEvents.DATA_SYNC_ELEMENT_SET))
            .containsEntry("dataSyncId", String.valueOf(dataSyncId))
            .containsEntry("dataSyncElementId", String.valueOf(dataSyncElement.getId()))
            .containsEntry("kind", "SOURCE")
            .doesNotContainKeys("parameters", "connectionId");
    }

    @Test
    void testUpdateDataSyncRecordsTheDataSync() {
        long dataSyncId = createDataSync();

        dataSyncFacade.updateDataSync(dataSyncId, "Customers", null);

        assertThat(findSingleEventData(DataSyncAuditEvents.DATA_SYNC_UPDATED))
            .containsEntry("dataSyncId", String.valueOf(dataSyncId));
    }

    @Test
    void testUpdateDataSyncFromExportRecordsTheDataSync() {
        long dataSyncId = createDataSync();

        dataSyncFacade.updateDataSyncFromExport(dataSyncId, dataSyncFacade.exportDataSync(dataSyncId));

        assertThat(findSingleEventData(DataSyncAuditEvents.DATA_SYNC_UPDATED))
            .containsEntry("dataSyncId", String.valueOf(dataSyncId));
    }

    @Test
    void testUpdateDataSyncTriggerRecordsTheDataSync() {
        long dataSyncId = createDataSync();

        dataSyncFacade.updateDataSyncTrigger(
            dataSyncId, TriggerType.SCHEDULE,
            Map.of("expression", "0 9 * * ?", "timezone", "UTC", "frequencyKind", "DAILY"));

        assertThat(findSingleEventData(DataSyncAuditEvents.DATA_SYNC_UPDATED))
            .containsEntry("dataSyncId", String.valueOf(dataSyncId))
            .doesNotContainKey("triggerParameters");
    }

    private long createDataSync() {
        return getDataSyncId(dataSyncFacade.createDataSync("Contacts", null, workspaceId, null));
    }

    private Map<String, String> findSingleEventData(String eventType) {
        Page<PersistentAuditEvent> page = persistenceAuditEventRepository.findAllFiltered(
            AuditEventFilter.empty(), PageRequest.of(0, 25));

        List<PersistentAuditEvent> persistentAuditEvents = page.getContent()
            .stream()
            .filter(persistentAuditEvent -> eventType.equals(persistentAuditEvent.getEventType()))
            .toList();

        assertThat(persistentAuditEvents).hasSize(1);

        PersistentAuditEvent persistentAuditEvent = persistentAuditEvents.getFirst();

        return persistentAuditEvent.getData();
    }

    private static long getDataSyncId(DataSyncDTO dataSyncDTO) {
        DataSync dataSync = dataSyncDTO.dataSync();

        return dataSync.getId();
    }
}

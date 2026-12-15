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

package com.bytechef.automation.datasync.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.repository.WorkflowCrudRepository;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.ProjectWorkflowRepository;
import com.bytechef.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.automation.datasync.config.AutomationDataSyncIntTestConfiguration;
import com.bytechef.automation.datasync.config.AutomationDataSyncIntTestConfiguration.WorkspaceConnectionFixture;
import com.bytechef.automation.datasync.domain.DataSync;
import com.bytechef.automation.datasync.domain.DataSync.TriggerType;
import com.bytechef.automation.datasync.domain.DataSyncElement;
import com.bytechef.automation.datasync.domain.DataSyncElement.Kind;
import com.bytechef.automation.datasync.dto.DataSyncDTO;
import com.bytechef.automation.datasync.facade.DataSyncFacade;
import com.bytechef.automation.datasync.repository.DataSyncElementRepository;
import com.bytechef.automation.datasync.repository.DataSyncRepository;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.domain.Option;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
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
class DataSyncToolIntTest {

    @Autowired
    private ClusterElementDefinitionFacade clusterElementDefinitionFacade;

    @Autowired
    private ClusterElementDefinitionService clusterElementDefinitionService;

    @Autowired
    private ComponentDefinitionService componentDefinitionService;

    @Autowired
    private DataSyncElementRepository dataSyncElementRepository;

    @Autowired
    private DataSyncFacade dataSyncFacade;

    @Autowired
    private DataSyncRepository dataSyncRepository;

    @Autowired
    private DataSyncToolCallbacksFactory dataSyncToolCallbacksFactory;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectWorkflowRepository projectWorkflowRepository;

    @Autowired
    private WorkflowCrudRepository workflowCrudRepository;

    @Autowired
    private WorkflowService workflowService;

    @Autowired
    private WorkspaceConnectionFixture workspaceConnectionFixture;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    private long workspaceId;

    @BeforeEach
    void beforeEach() {
        Workspace workspace = workspaceRepository.save(new Workspace("ws"));

        workspaceId = workspace.getId();

        workspaceConnectionFixture.create(workspaceId);

        Mockito.when(componentDefinitionService.fetchComponentDefinition(Mockito.anyString(), Mockito.any()))
            .thenReturn(Optional.of(Mockito.mock(ComponentDefinition.class)));

        mockOperations("SOURCE", "csvFile", "jsonFile");
        mockOperations("DESTINATION", "postgresql");
        mockFields("mappings[0].sourceField", "order_no");
        mockFields("mappings[0].destinationField", "number");
    }

    @AfterEach
    void afterEach() {
        Mockito.reset(clusterElementDefinitionFacade, clusterElementDefinitionService, componentDefinitionService);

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
    void testToolsBuildADataSyncThatPassesPublishValidation() {
        Map<String, ?> created = JsonUtils.readMap(call("createDataSync", Map.of("title", "Orders")));

        long dataSyncId = ((Number) created.get("id")).longValue();
        long projectId = ((Number) created.get("projectId")).longValue();

        assertThat(call("listDataSyncs", Map.of())).contains("\"Orders\"");
        assertThatThrownBy(() -> dataSyncFacade.prepareProjectPublish(projectId))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("has no source");

        setElement(dataSyncId, "SOURCE", "csvFile", 1L);
        setElement(dataSyncId, "DESTINATION", "postgresql", 2L);

        assertThat(call("listDataSyncFields", Map.of("dataSyncId", dataSyncId, "kind", "SOURCE")))
            .contains("order_no");
        assertThat(call("listDataSyncFields", Map.of("dataSyncId", dataSyncId, "kind", "DESTINATION")))
            .contains("number");

        call(
            "setDataSyncMapping",
            Map.of(
                "dataSyncId", dataSyncId, "mappings",
                List.of(Map.of("sourceField", "order_no", "destinationField", "number"))));
        call(
            "setDataSyncTrigger",
            Map.of("dataSyncId", dataSyncId, "triggerType", "SCHEDULE", "expression", "0 9 ? * MON-FRI"));

        dataSyncFacade.prepareProjectPublish(projectId);

        assertThat(dataSyncFacade.isProjectPublishable(projectId)).isTrue();

        DataSyncDTO dataSyncDTO = dataSyncFacade.getDataSync(dataSyncId);

        DataSync dataSync = dataSyncDTO.dataSync();

        assertThat(dataSync.getTriggerType()).isEqualTo(TriggerType.SCHEDULE);
        assertThat(dataSyncDTO.elements()).extracting(DataSyncElement::getKind)
            .containsExactlyInAnyOrder(Kind.SOURCE, Kind.DESTINATION, Kind.PROCESSOR);

        Workflow draftWorkflow = workflowService.getWorkflow(dataSyncDTO.draftWorkflowId());

        assertThat(draftWorkflow.getDefinition())
            .contains("csvFile/v1/csvFileOperation", "postgresql/v1/postgresqlOperation", "order_no",
                "0 9 ? * MON-FRI");
    }

    @Test
    void testChangingTheSourceOperationDeletesTheMappingAndSaysSo() {
        Map<String, ?> created = JsonUtils.readMap(call("createDataSync", Map.of("title", "Orders")));

        long dataSyncId = ((Number) created.get("id")).longValue();

        setElement(dataSyncId, "SOURCE", "csvFile", 1L);
        setElement(dataSyncId, "DESTINATION", "postgresql", 2L);
        call(
            "setDataSyncMapping",
            Map.of(
                "dataSyncId", dataSyncId, "mappings",
                List.of(Map.of("sourceField", "order_no", "destinationField", "number"))));

        assertThat(setElement(dataSyncId, "SOURCE", "csvFile", 1L)).contains("\"mappingDeleted\":false");
        assertThat(
            call(
                "setDataSyncElement",
                Map.of(
                    "dataSyncId", dataSyncId, "kind", "SOURCE", "componentName", "jsonFile", "componentVersion", 1,
                    "operationName", "jsonFileOperation", "connectionId", 3L, "deleteMapping", true)))
                        .contains("\"mappingDeleted\":true");
        assertThat(call("getDataSync", Map.of("dataSyncId", dataSyncId))).doesNotContain("PROCESSOR");
    }

    @Test
    void testListDataSyncsLeavesOutTheOnesOfAnotherWorkspace() {
        call("createDataSync", Map.of("title", "Orders"));

        Workspace otherWorkspace = workspaceRepository.save(new Workspace("other"));

        dataSyncFacade.createDataSync("Invoices", null, otherWorkspace.getId(), null);

        assertThat(call("listDataSyncs", Map.of())).contains("Orders")
            .doesNotContain("Invoices");
    }

    @Test
    void testUpdateDataSyncChangesOnlyTheDescription() {
        Map<String, ?> created = JsonUtils.readMap(call("createDataSync", Map.of("title", "Orders")));

        call("updateDataSync", Map.of("dataSyncId", created.get("id"), "description", "Nightly"));

        assertThat(call("getDataSync", Map.of("dataSyncId", created.get("id")))).contains("Orders", "Nightly");
    }

    private String call(String toolName, Map<String, ?> input) {
        ToolCallback toolCallback = dataSyncToolCallbacksFactory.writeToolCallbacks()
            .stream()
            .filter(curToolCallback -> toolName.equals(
                curToolCallback.getToolDefinition()
                    .name()))
            .findFirst()
            .orElseThrow();

        AgentToolInvocationContext invocationContext = AgentToolInvocationContext.builder()
            .workspaceId(workspaceId)
            .build();

        String result = toolCallback.call(JsonUtils.write(input), new ToolContext(invocationContext.toToolContext()));

        assertThat(result).as(toolName)
            .doesNotContain("\"error\"");

        return result;
    }

    private void mockFields(String propertyName, String fieldName) {
        Mockito.when(
            clusterElementDefinitionFacade.executeOptions(
                Mockito.eq("dataStreamProcessor"), Mockito.eq(1), Mockito.eq("fieldMapper"), Mockito.eq(propertyName),
                Mockito.anyMap(), Mockito.anyMap(), Mockito.anyList(), Mockito.any(), Mockito.any(), Mockito.anyMap(),
                Mockito.anyMap(), Mockito.anyString()))
            .thenReturn(List.of(new Option(ComponentDsl.option(fieldName, fieldName))));
    }

    private void mockOperations(String clusterElementTypeName, String... componentNames) {
        List<ClusterElementDefinition> clusterElementDefinitions = List.of(componentNames)
            .stream()
            .map(DataSyncToolIntTest::operation)
            .toList();

        Mockito.when(
            clusterElementDefinitionService.getRootClusterElementDefinitions("dataStream", 1, clusterElementTypeName))
            .thenReturn(clusterElementDefinitions);
    }

    private static ClusterElementDefinition operation(String componentName) {
        ClusterElementDefinition clusterElementDefinition = Mockito.mock(ClusterElementDefinition.class);

        Mockito.when(clusterElementDefinition.getComponentName())
            .thenReturn(componentName);
        Mockito.when(clusterElementDefinition.getComponentVersion())
            .thenReturn(1);
        Mockito.when(clusterElementDefinition.getName())
            .thenReturn(componentName + "Operation");

        return clusterElementDefinition;
    }

    private String setElement(long dataSyncId, String kind, String componentName, long connectionId) {
        return call(
            "setDataSyncElement",
            Map.of(
                "dataSyncId", dataSyncId, "kind", kind, "componentName", componentName, "componentVersion", 1,
                "operationName", componentName + "Operation", "connectionId", connectionId));
    }
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.deployment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.domain.AppDataTable;
import com.bytechef.ee.automation.app.domain.AppDataTableOperation;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppServerSetValue;
import com.bytechef.ee.automation.app.domain.AppServerSetValueType;
import com.bytechef.ee.automation.app.domain.AppWorkflow;
import com.bytechef.ee.automation.app.dto.AppDataTableBindingDTO;
import com.bytechef.ee.automation.app.service.AppDataTableService;
import com.bytechef.ee.automation.app.service.AppWorkflowService;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolver.CallableWorkflow;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ByteChefAppBindingSetsTest {

    private static final long APP_INSTANCE_ID = 30L;
    private static final String INPUT_SCHEMA = """
        {"type": "object", "required": ["item"], "additionalProperties": false,
         "properties": {"item": {"type": "string", "maxLength": 200, "default": null},
                        "price": {"type": "number", "maximum": 1.50}}}""";
    private static final String OUTPUT_SCHEMA = "{\"type\": \"object\"}";
    private static final long PROJECT_DEPLOYMENT_ID = 7L;
    private static final String PROJECT_DEPLOYMENT_UUID = "5c1d2f60-9a53-4c5e-8a41-3f7b8e2d0001";
    private static final String WORKFLOW_UUID = "7b0f0a52-5d0e-4d7e-9a55-0a6c1a3a0001";
    private static final long WORKSPACE_ID = 1L;

    private final AppCallableWorkflowResolver appCallableWorkflowResolver = mock(AppCallableWorkflowResolver.class);
    private final AppDataTableService appDataTableService = mock(AppDataTableService.class);
    private final AppWorkflowService appWorkflowService = mock(AppWorkflowService.class);
    private final ProjectDeploymentService projectDeploymentService = mock(ProjectDeploymentService.class);

    private AppInstance appInstance;
    private ByteChefAppBindingSets byteChefAppBindingSets;

    @BeforeEach
    void beforeEach() {
        byteChefAppBindingSets = new ByteChefAppBindingSetsImpl(
            appCallableWorkflowResolver, appDataTableService, appWorkflowService, projectDeploymentService);

        appInstance = new AppInstance();

        appInstance.setEnvironment(Environment.PRODUCTION);
        appInstance.setId(APP_INSTANCE_ID);
        appInstance.setWorkspaceId(WORKSPACE_ID);

        stubDataTables(requests(List.of("reason", "item")));
        stubWorkflows("create-request");
        stubCallableWorkflow(INPUT_SCHEMA, OUTPUT_SCHEMA);
        stubProjectDeployment(PROJECT_DEPLOYMENT_ID, PROJECT_DEPLOYMENT_UUID);
    }

    @Test
    void testBindingSetHasAStableShape() {
        assertThat(JsonUtils.write(byteChefAppBindingSets.of(appInstance))).isEqualTo(
            """
                {"dataTables":{"requests":{"dataTableId":1050,"operations":["READ","CREATE"],\
                "ownerColumn":"requester","serverSetValues":{"priority":{"type":"CONSTANT","value":3},\
                "submitted":{"type":"NOW"}},"writableColumns":["item","reason"]}},\
                "workflows":{"create-request":{"inputSchema":{"additionalProperties":false,"properties":\
                {"item":{"default":null,"maxLength":200,"type":"string"},"price":{"maximum":1.5,"type":"number"}},\
                "required":["item"],"type":"object"},"outputSchema":{"type":"object"},\
                "projectDeployment":"5c1d2f60-9a53-4c5e-8a41-3f7b8e2d0001",\
                "workflowUuid":"7b0f0a52-5d0e-4d7e-9a55-0a6c1a3a0001"}}}""");
    }

    @Test
    void testBindingSetOfAnInstanceWithoutBindings() {
        stubDataTables();
        stubWorkflows();

        Map<String, Object> bindingSet = byteChefAppBindingSets.of(appInstance);

        assertThat(bindingSet).isEqualTo(Map.of("dataTables", Map.of(), "workflows", Map.of()));
        assertThat(ByteChefAppBindingSets.differences(bindingSet, Map.of())).isEmpty();
    }

    @Test
    void testJsonRoundTripIsNoDifference() {
        Map<String, Object> bindingSet = byteChefAppBindingSets.of(appInstance);

        Map<String, ?> readBindingSet = JsonUtils.readMap(JsonUtils.write(bindingSet));

        assertThat(ByteChefAppBindingSets.differences(readBindingSet, bindingSet)).isEmpty();
        assertThat(ByteChefAppBindingSets.differences(bindingSet, readBindingSet)).isEmpty();
    }

    @Test
    void testDataTableBindingsOfAStoredBindingSetAreTheBoundOnes() {
        Map<String, ?> readBindingSet = JsonUtils.readMap(JsonUtils.write(byteChefAppBindingSets.of(appInstance)));

        List<AppDataTableBindingDTO> dataTableBindings = ByteChefAppBindingSets.getDataTableBindings(readBindingSet);

        assertThat(dataTableBindings).singleElement()
            .satisfies(binding -> {
                assertThat(binding.key()).isEqualTo("requests");
                assertThat(binding.dataTableId()).isEqualTo(1050L);
                assertThat(binding.operations())
                    .containsExactlyInAnyOrder(AppDataTableOperation.READ, AppDataTableOperation.CREATE);
                assertThat(binding.ownerColumn()).isEqualTo("requester");
                assertThat(binding.writableColumns()).containsExactly("item", "reason");
                assertThat(binding.serverSetValues()).isEqualTo(
                    Map.of(
                        "priority", new AppServerSetValue(AppServerSetValueType.CONSTANT, 3),
                        "submitted", new AppServerSetValue(AppServerSetValueType.NOW, null)));
            });
        assertThat(ByteChefAppBindingSets.getDataTableBindings(Map.of())).isEmpty();
    }

    @Test
    void testNumberTypesAndKeyOrderAreNoDifference() {
        Map<String, Object> bindingSet = Map.of(
            "dataTables", Map.of("requests", Map.of("dataTableId", 1050L, "limit", 1.50d)));
        Map<String, Object> otherBindingSet = Map.of(
            "dataTables", Map.of("requests", Map.of("limit", new BigDecimal("1.5"), "dataTableId", 1050)));

        assertThat(ByteChefAppBindingSets.differences(bindingSet, otherBindingSet)).isEmpty();
    }

    @Test
    void testEveryChangedAttributeIsNamedWithoutItsValue() {
        Map<String, Object> bindingSet = byteChefAppBindingSets.of(appInstance);

        stubDataTables(
            new AppDataTable(
                APP_INSTANCE_ID, "requests", 1051L, Set.of(AppDataTableOperation.READ), null, List.of("salary"),
                Map.of("priority", new AppServerSetValue(AppServerSetValueType.CONSTANT, "3"))));
        stubCallableWorkflow(INPUT_SCHEMA.replace("200", "201"), null);

        assertThat(ByteChefAppBindingSets.differences(bindingSet, byteChefAppBindingSets.of(appInstance)))
            .containsExactly(
                "create-request.inputSchema", "create-request.outputSchema", "requests.dataTableId",
                "requests.operations", "requests.ownerColumn", "requests.serverSetValues",
                "requests.writableColumns");
    }

    @Test
    void testMissingAndExtraBindingsAreNamed() {
        Map<String, Object> bindingSet = byteChefAppBindingSets.of(appInstance);

        stubDataTables(requests(List.of("reason", "item")), table("salaries"));
        stubWorkflows("approve-request");

        assertThat(ByteChefAppBindingSets.differences(bindingSet, byteChefAppBindingSets.of(appInstance)))
            .containsExactly("approve-request", "create-request", "salaries");
    }

    @Test
    void testNullAndAbsentInASchemaDiffer() {
        Map<String, Object> bindingSet = byteChefAppBindingSets.of(appInstance);

        stubCallableWorkflow(INPUT_SCHEMA.replace(", \"default\": null", ""), OUTPUT_SCHEMA);

        assertThat(ByteChefAppBindingSets.differences(bindingSet, byteChefAppBindingSets.of(appInstance)))
            .containsExactly("create-request.inputSchema");
    }

    @Test
    void testSchemaKeptAsTextNeverEqualsAParsedSchema() {
        stubCallableWorkflow(INPUT_SCHEMA, "{\"unclosed\": true");

        Map<String, Object> textBindingSet = byteChefAppBindingSets.of(appInstance);
        Map<String, ?> readTextBindingSet = JsonUtils.readMap(JsonUtils.write(textBindingSet));

        assertThat(ByteChefAppBindingSets.differences(readTextBindingSet, textBindingSet)).isEmpty();

        stubCallableWorkflow(INPUT_SCHEMA, "{\"unclosed\": true}");

        assertThat(ByteChefAppBindingSets.differences(readTextBindingSet, byteChefAppBindingSets.of(appInstance)))
            .containsExactly("create-request.outputSchema");
    }

    @Test
    void testCounterpartOfTheProjectDeploymentIsNoDifference() {
        Map<String, Object> bindingSet = byteChefAppBindingSets.of(appInstance);

        bindToOtherProjectDeployment(PROJECT_DEPLOYMENT_UUID);

        assertThat(ByteChefAppBindingSets.differences(bindingSet, byteChefAppBindingSets.of(appInstance))).isEmpty();
    }

    @Test
    void testOtherProjectDeploymentIsADifference() {
        Map<String, Object> bindingSet = byteChefAppBindingSets.of(appInstance);

        bindToOtherProjectDeployment("5c1d2f60-9a53-4c5e-8a41-3f7b8e2d0002");

        assertThat(ByteChefAppBindingSets.differences(bindingSet, byteChefAppBindingSets.of(appInstance)))
            .containsExactly("create-request.projectDeployment");
    }

    @Test
    void testUnknownProjectDeploymentNeverEqualsAnything() {
        Map<String, Object> bindingSet = byteChefAppBindingSets.of(appInstance);

        when(projectDeploymentService.fetchProjectDeployment(PROJECT_DEPLOYMENT_ID)).thenReturn(Optional.empty());

        Map<String, Object> goneBindingSet = byteChefAppBindingSets.of(appInstance);

        stubProjectDeployment(PROJECT_DEPLOYMENT_ID, null);

        Map<String, Object> withoutUuidBindingSet = byteChefAppBindingSets.of(appInstance);

        for (Map<String, Object> unknownBindingSet : List.of(goneBindingSet, withoutUuidBindingSet)) {
            assertThat(ByteChefAppBindingSets.differences(bindingSet, unknownBindingSet))
                .containsExactly("create-request.projectDeployment");
            assertThat(ByteChefAppBindingSets.differences(unknownBindingSet, unknownBindingSet))
                .containsExactly("create-request.projectDeployment");
            assertThat(ByteChefAppBindingSets.getUnavailableWorkflowKeys(unknownBindingSet))
                .containsExactly("create-request");
        }
    }

    @Test
    void testUnavailableWorkflowKeys() {
        assertThat(ByteChefAppBindingSets.getUnavailableWorkflowKeys(byteChefAppBindingSets.of(appInstance))).isEmpty();

        when(
            appCallableWorkflowResolver.resolve(
                WORKSPACE_ID, Environment.PRODUCTION, PROJECT_DEPLOYMENT_ID, WORKFLOW_UUID))
                    .thenReturn(Optional.empty());

        assertThat(ByteChefAppBindingSets.getUnavailableWorkflowKeys(byteChefAppBindingSets.of(appInstance)))
            .containsExactly("create-request");
    }

    private void bindToOtherProjectDeployment(String projectDeploymentUuid) {
        AppWorkflow appWorkflow = workflow("create-request");

        appWorkflow.setProjectDeploymentId(8L);

        when(appWorkflowService.getBindings(APP_INSTANCE_ID)).thenReturn(List.of(appWorkflow));
        when(appCallableWorkflowResolver.resolve(WORKSPACE_ID, Environment.PRODUCTION, 8L, WORKFLOW_UUID))
            .thenReturn(Optional.of(callableWorkflow(INPUT_SCHEMA, OUTPUT_SCHEMA)));
        stubProjectDeployment(8L, projectDeploymentUuid);
    }

    private static CallableWorkflow callableWorkflow(String inputSchema, @Nullable String outputSchema) {
        return new CallableWorkflow(
            "workflow-1", "trigger_1", "Create request", null, inputSchema, outputSchema, Map.of());
    }

    private static AppDataTable requests(List<String> writableColumns) {
        Map<String, AppServerSetValue> serverSetValues = new HashMap<>();

        serverSetValues.put("submitted", new AppServerSetValue(AppServerSetValueType.NOW, null));
        serverSetValues.put("priority", new AppServerSetValue(AppServerSetValueType.CONSTANT, 3));

        return new AppDataTable(
            APP_INSTANCE_ID, "requests", 1050L, Set.of(AppDataTableOperation.CREATE, AppDataTableOperation.READ),
            "requester", writableColumns, serverSetValues);
    }

    private void stubCallableWorkflow(String inputSchema, @Nullable String outputSchema) {
        when(
            appCallableWorkflowResolver.resolve(
                WORKSPACE_ID, Environment.PRODUCTION, PROJECT_DEPLOYMENT_ID, WORKFLOW_UUID))
                    .thenReturn(Optional.of(callableWorkflow(inputSchema, outputSchema)));
    }

    private void stubDataTables(AppDataTable... appDataTables) {
        when(appDataTableService.getBindings(APP_INSTANCE_ID)).thenReturn(List.of(appDataTables));
    }

    private void stubProjectDeployment(long projectDeploymentId, @Nullable String projectDeploymentUuid) {
        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setUuid(projectDeploymentUuid == null ? null : UUID.fromString(projectDeploymentUuid));

        when(projectDeploymentService.fetchProjectDeployment(projectDeploymentId))
            .thenReturn(Optional.of(projectDeployment));
    }

    private void stubWorkflows(String... workflowKeys) {
        List<AppWorkflow> appWorkflows = List.of(workflowKeys)
            .stream()
            .map(ByteChefAppBindingSetsTest::workflow)
            .toList();

        when(appWorkflowService.getBindings(APP_INSTANCE_ID)).thenReturn(appWorkflows);
    }

    private static AppDataTable table(String key) {
        return new AppDataTable(
            APP_INSTANCE_ID, key, 1051L, Set.of(AppDataTableOperation.READ), null, List.of(), Map.of());
    }

    private static AppWorkflow workflow(String workflowKey) {
        AppWorkflow appWorkflow = new AppWorkflow();

        appWorkflow.setAppInstanceId(APP_INSTANCE_ID);
        appWorkflow.setProjectDeploymentId(PROJECT_DEPLOYMENT_ID);
        appWorkflow.setWorkflowKey(workflowKey);
        appWorkflow.setWorkflowUuid(WORKFLOW_UUID);

        return appWorkflow;
    }
}

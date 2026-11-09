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

package com.bytechef.platform.configuration.facade;

import static com.bytechef.component.definition.datastream.ItemReader.SOURCE;
import static com.bytechef.platform.configuration.facade.WorkflowNodeOutputFacade.PREVIOUS_WORKFLOW_NODE_OUTPUTS_CACHE;
import static com.bytechef.platform.configuration.facade.WorkflowNodeOutputFacade.PREVIOUS_WORKFLOW_NODE_SAMPLE_OUTPUTS_CACHE;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.configuration.util.WorkflowTaskUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.definition.ClusterElementDefinition.ClusterElementType;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.PropertyFactory;
import com.bytechef.platform.component.definition.ScriptComponentDefinition;
import com.bytechef.platform.component.domain.ActionDefinition;
import com.bytechef.platform.component.domain.Property;
import com.bytechef.platform.component.domain.TriggerDefinition;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.component.facade.TriggerDefinitionFacade;
import com.bytechef.platform.component.script.ScriptCodeEditorInputProvider;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.component.trigger.TriggerOutput;
import com.bytechef.platform.component.trigger.WebhookRequest;
import com.bytechef.platform.configuration.annotation.WorkflowCacheEvict;
import com.bytechef.platform.configuration.annotation.WorkflowCacheEvict.EnvironmentIdParam;
import com.bytechef.platform.configuration.annotation.WorkflowCacheEvict.WorkflowIdParam;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import com.bytechef.platform.configuration.domain.WorkflowNodeTestOutput;
import com.bytechef.platform.configuration.domain.WorkflowTestConfigurationConnection;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.configuration.output.SampleOutputSchemaMatcher;
import com.bytechef.platform.configuration.service.WorkflowNodeTestOutputService;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.domain.OutputResponse;
import com.bytechef.platform.file.storage.EditorTempFileStorage;
import com.bytechef.platform.util.SchemaUtils;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessor;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.InputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

/**
 * @author Ivica Cardic
 */
@Service
public class WorkflowNodeTestOutputFacadeImpl implements WorkflowNodeTestOutputFacade {

    private static final Logger log = LoggerFactory.getLogger(WorkflowNodeTestOutputFacadeImpl.class);

    private final ActionDefinitionFacade actionDefinitionFacade;
    private final ActionDefinitionService actionDefinitionService;
    private final ClusterElementDefinitionService clusterElementDefinitionService;
    private final List<ScriptCodeEditorInputProvider> scriptCodeEditorInputProviders;
    private final ConnectionService connectionService;
    private final EditorTempFileStorage editorTempFileStorage;
    private final Evaluator evaluator;
    private final JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry;
    private final int maxSampleItems;
    private final TriggerDefinitionFacade triggerDefinitionFacade;
    private final TriggerDefinitionService triggerDefinitionService;
    private final WorkflowNodeOutputFacade workflowNodeOutputFacade;
    private final WorkflowNodeTestOutputService workflowNodeTestOutputService;
    private final WebhookTriggerTestFacade webhookTriggerTestFacade;
    private final WorkflowService workflowService;
    private final WorkflowTestConfigurationService workflowTestConfigurationService;

    @SuppressFBWarnings("EI")
    public WorkflowNodeTestOutputFacadeImpl(
        ActionDefinitionFacade actionDefinitionFacade, ActionDefinitionService actionDefinitionService,
        ApplicationProperties applicationProperties, ClusterElementDefinitionService clusterElementDefinitionService,
        List<ScriptCodeEditorInputProvider> scriptCodeEditorInputProviders, ConnectionService connectionService,
        EditorTempFileStorage editorTempFileStorage, Evaluator evaluator,
        JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry,
        TriggerDefinitionFacade triggerDefinitionFacade, TriggerDefinitionService triggerDefinitionService,
        WorkflowNodeTestOutputService workflowNodeTestOutputService,
        WorkflowNodeOutputFacade workflowNodeOutputFacade, WebhookTriggerTestFacade webhookTriggerTestFacade,
        WorkflowService workflowService, WorkflowTestConfigurationService workflowTestConfigurationService) {

        this.actionDefinitionFacade = actionDefinitionFacade;
        this.actionDefinitionService = actionDefinitionService;
        this.clusterElementDefinitionService = clusterElementDefinitionService;
        this.scriptCodeEditorInputProviders = scriptCodeEditorInputProviders;
        this.connectionService = connectionService;
        this.editorTempFileStorage = editorTempFileStorage;
        this.evaluator = evaluator;
        this.jobPrincipalAccessorRegistry = jobPrincipalAccessorRegistry;

        ApplicationProperties.Workflow workflow = applicationProperties.getWorkflow();

        ApplicationProperties.Workflow.TestOutput testOutput = workflow.getTestOutput();

        this.maxSampleItems = testOutput.getMaxSampleItems();

        this.triggerDefinitionFacade = triggerDefinitionFacade;
        this.triggerDefinitionService = triggerDefinitionService;
        this.workflowNodeOutputFacade = workflowNodeOutputFacade;
        this.workflowNodeTestOutputService = workflowNodeTestOutputService;
        this.webhookTriggerTestFacade = webhookTriggerTestFacade;
        this.workflowService = workflowService;
        this.workflowTestConfigurationService = workflowTestConfigurationService;
    }

    @Override
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId(#workflowId, 'WORKFLOW_VIEW', #environmentId)")
    public boolean checkWorkflowNodeTestOutputExists(
        String workflowId, String workflowNodeName, @Nullable Instant createdDate, long environmentId) {

        return workflowNodeTestOutputService.checkWorkflowNodeTestOutputExists(
            workflowId, workflowNodeName, createdDate, environmentId);
    }

    @Override
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId(#workflowId, 'WORKFLOW_EDIT', #environmentId)")
    public void deleteWorkflowNodeTestOutput(String workflowId, String workflowNodeName, long environmentId) {
        workflowNodeTestOutputService.deleteWorkflowNodeTestOutput(workflowId, workflowNodeName, environmentId);
    }

    @Override
    @WorkflowCacheEvict(cacheNames = {
        PREVIOUS_WORKFLOW_NODE_OUTPUTS_CACHE, PREVIOUS_WORKFLOW_NODE_SAMPLE_OUTPUTS_CACHE
    })
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId(#workflowId, 'WORKFLOW_EDIT', #environmentId)")
    public WorkflowNodeTestOutput saveClusterElementTestOutput(
        @WorkflowIdParam String workflowId, String workflowNodeName, String clusterElementTypeName,
        String clusterElementWorkflowNodeName, @EnvironmentIdParam long environmentId) {

        ClusterElementTestContext clusterElementTestContext = getClusterElementTestContext(
            workflowId, workflowNodeName, clusterElementTypeName, clusterElementWorkflowNodeName, environmentId);

        Map<String, Object> inputParameters = clusterElementTestContext.inputParameters();

        Map<String, Object> scriptInputParameters = getScriptInputParametersFromSource(
            workflowId, workflowNodeName, clusterElementTestContext.workflowNodeType(),
            clusterElementTestContext.clusterElementMap(), clusterElementTestContext.outputs(), environmentId);

        inputParameters = MapUtils.concat(inputParameters, Map.of("input", scriptInputParameters));

        ClusterElement clusterElement = clusterElementTestContext.clusterElement();

        Map<String, ?> extensions = evaluator.evaluate(
            clusterElement.getExtensions(), clusterElementTestContext.outputs());

        Workflow workflow = clusterElementTestContext.workflow();

        return executeAndSaveTestOutput(
            workflow.getId(), clusterElementWorkflowNodeName,
            clusterElementTestContext.clusterElementWorkflowNodeType(), inputParameters,
            clusterElementTestContext.connectionIds(), extensions, environmentId,
            (
                curWorkflowId, workflowNodeType, curInputParameters, curConnectionIds, curExtensions,
                curEnvironmentId) -> executeClusterElement(
                    curWorkflowId, workflowNodeName, workflowNodeType, clusterElementWorkflowNodeName,
                    curInputParameters, curConnectionIds, curExtensions, curEnvironmentId));
    }

    @Override
    @WorkflowCacheEvict(cacheNames = {
        PREVIOUS_WORKFLOW_NODE_OUTPUTS_CACHE, PREVIOUS_WORKFLOW_NODE_SAMPLE_OUTPUTS_CACHE
    })
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId(#workflowId, 'WORKFLOW_EDIT', #environmentId)")
    public WorkflowNodeTestOutput saveClusterElementTestOutput(
        @WorkflowIdParam String workflowId, String workflowNodeName, String clusterElementTypeName,
        String clusterElementWorkflowNodeName, Map<String, Object> inputParameters,
        @EnvironmentIdParam long environmentId) {

        ClusterElementTestContext context = getClusterElementTestContext(
            workflowId, workflowNodeName, clusterElementTypeName, clusterElementWorkflowNodeName, environmentId);

        ClusterElement clusterElement = context.clusterElement();

        Map<String, Object> mergedParameters = MapUtils.concat(context.inputParameters(), inputParameters);

        Map<String, ?> extensions = evaluator.evaluate(clusterElement.getExtensions(), context.outputs());

        Workflow workflow = context.workflow();

        return executeAndSaveTestOutput(
            workflow.getId(), clusterElementWorkflowNodeName, context.clusterElementWorkflowNodeType(),
            mergedParameters, context.connectionIds(), extensions, environmentId,
            (
                curWorkflowId, workflowNodeType, curInputParameters, curConnectionIds, curExtensions,
                curEnvironmentId) -> executeClusterElement(
                    curWorkflowId, workflowNodeName, workflowNodeType, clusterElementWorkflowNodeName,
                    curInputParameters, curConnectionIds, curExtensions, curEnvironmentId));
    }

    @Override
    @WorkflowCacheEvict(cacheNames = {
        PREVIOUS_WORKFLOW_NODE_OUTPUTS_CACHE, PREVIOUS_WORKFLOW_NODE_SAMPLE_OUTPUTS_CACHE
    })
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId(#workflowId, 'WORKFLOW_EDIT', #environmentId)")
    public WorkflowNodeTestOutput saveWorkflowNodeSampleFile(
        @WorkflowIdParam String workflowId, String workflowNodeName, String filename, InputStream inputStream,
        @EnvironmentIdParam long environmentId) {

        FileEntry fileEntry = editorTempFileStorage.storeFileContent(filename, inputStream);

        Map<String, Object> sampleOutput = new HashMap<>();

        sampleOutput.put("extension", fileEntry.getExtension());
        sampleOutput.put("mimeType", fileEntry.getMimeType());
        sampleOutput.put("name", fileEntry.getName());
        sampleOutput.put("url", fileEntry.getUrl());

        return saveWorkflowNodeSampleOutput(workflowId, workflowNodeName, sampleOutput, environmentId);
    }

    @Override
    @WorkflowCacheEvict(cacheNames = {
        PREVIOUS_WORKFLOW_NODE_OUTPUTS_CACHE, PREVIOUS_WORKFLOW_NODE_SAMPLE_OUTPUTS_CACHE
    })
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId(#workflowId, 'WORKFLOW_EDIT', #environmentId)")
    public WorkflowNodeTestOutput saveWorkflowNodeSampleOutput(
        @WorkflowIdParam String workflowId, String workflowNodeName, Object sampleOutput,
        @EnvironmentIdParam long environmentId) {

        Workflow workflow = workflowService.getWorkflow(workflowId);

        WorkflowNodeType workflowNodeType = getWorkflowNodeType(workflow, workflowNodeName);

        SampleOutput truncatedSampleOutput = truncateSampleOutput(sampleOutput);

        return workflowNodeTestOutputService.save(
            workflowId, workflowNodeName, workflowNodeType, toSampleOutputResponse(truncatedSampleOutput),
            truncatedSampleOutput.truncated(), environmentId);
    }

    @Override
    @WorkflowCacheEvict(cacheNames = {
        PREVIOUS_WORKFLOW_NODE_OUTPUTS_CACHE, PREVIOUS_WORKFLOW_NODE_SAMPLE_OUTPUTS_CACHE
    })
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId(#workflowId, 'WORKFLOW_EDIT', #environmentId)")
    public SampleOutputSaveResult saveWorkflowNodeSampleOutputIfSupported(
        @WorkflowIdParam String workflowId, String workflowNodeName, Object sampleOutput,
        @EnvironmentIdParam long environmentId) {

        Workflow workflow = workflowService.getWorkflow(workflowId);

        Optional<WorkflowTrigger> workflowTrigger = WorkflowTrigger.fetch(workflow, workflowNodeName);

        String type = workflowTrigger.map(WorkflowTrigger::getType)
            .orElseGet(() -> fetchWorkflowTaskType(workflow, workflowNodeName));

        if (type == null) {
            return new SampleOutputSaveResult(SampleOutputSaveStatus.NODE_NOT_FOUND);
        }

        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(type);

        String operation = workflowNodeType.operation();

        if (operation == null) {
            return new SampleOutputSaveResult(SampleOutputSaveStatus.UNSUPPORTED_NODE);
        }

        boolean outputDefined;
        boolean outputSchemaDefined;
        boolean outputFunctionDefined;
        OutputResponse definitionOutputResponse;

        if (workflowTrigger.isPresent()) {
            TriggerDefinition triggerDefinition = triggerDefinitionService.getTriggerDefinition(
                workflowNodeType.name(), workflowNodeType.version(), operation);

            outputDefined = triggerDefinition.isOutputDefined();
            outputSchemaDefined = triggerDefinition.isOutputSchemaDefined();
            outputFunctionDefined = triggerDefinition.isOutputFunctionDefined();
            definitionOutputResponse = triggerDefinition.getOutputResponse();
        } else {
            ActionDefinition actionDefinition = actionDefinitionService.getActionDefinition(
                workflowNodeType.name(), workflowNodeType.version(), operation);

            outputDefined = actionDefinition.isOutputDefined();
            outputSchemaDefined = actionDefinition.isOutputSchemaDefined();
            outputFunctionDefined = actionDefinition.isOutputFunctionDefined();
            definitionOutputResponse = actionDefinition.getOutputResponse();
        }

        if (!outputDefined) {
            return new SampleOutputSaveResult(SampleOutputSaveStatus.OUTPUT_NOT_DEFINED);
        }

        if (outputFunctionDefined) {
            return new SampleOutputSaveResult(SampleOutputSaveStatus.OUTPUT_FUNCTION_DEFINED);
        }

        SampleOutput truncatedSampleOutput = truncateSampleOutput(sampleOutput);

        OutputResponse sampleOutputResponse = toSampleOutputResponse(truncatedSampleOutput);

        if (outputSchemaDefined && definitionOutputResponse != null &&
            definitionOutputResponse.outputSchema() instanceof Property definitionOutputSchema) {

            List<String> mismatches = SampleOutputSchemaMatcher.findMismatches(
                definitionOutputSchema, truncatedSampleOutput.value());

            if (!mismatches.isEmpty()) {
                return new SampleOutputSaveResult(
                    SampleOutputSaveStatus.SAMPLE_DOES_NOT_MATCH_OUTPUT_SCHEMA, mismatches);
            }

            sampleOutputResponse = new OutputResponse(definitionOutputSchema, truncatedSampleOutput.value());
        }

        Optional<WorkflowNodeTestOutput> existingWorkflowNodeTestOutput =
            workflowNodeTestOutputService.fetchWorkflowTestNodeOutput(workflowId, workflowNodeName, environmentId);

        workflowNodeTestOutputService.save(
            workflowId, workflowNodeName, workflowNodeType, sampleOutputResponse, truncatedSampleOutput.truncated(),
            environmentId);

        if (existingWorkflowNodeTestOutput.isPresent()) {
            return new SampleOutputSaveResult(SampleOutputSaveStatus.REPLACED_EXISTING_OUTPUT);
        }

        return new SampleOutputSaveResult(SampleOutputSaveStatus.SAVED);
    }

    @Override
    @WorkflowCacheEvict(cacheNames = {
        PREVIOUS_WORKFLOW_NODE_OUTPUTS_CACHE, PREVIOUS_WORKFLOW_NODE_SAMPLE_OUTPUTS_CACHE
    })
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId(#workflowId, 'WORKFLOW_EDIT', #environmentId)")
    public WorkflowNodeTestOutput saveWorkflowNodeTestOutput(
        @WorkflowIdParam String workflowId, String workflowNodeName, @EnvironmentIdParam long environmentId) {

        Workflow workflow = workflowService.getWorkflow(workflowId);

        Optional<WorkflowTrigger> workflowTrigger = WorkflowTrigger.fetch(workflow, workflowNodeName);

        if (workflowTrigger.isPresent()) {
            Long connectionId = workflowTestConfigurationService
                .fetchWorkflowTestConfigurationConnectionId(workflowId, workflowNodeName, environmentId)
                .orElse(null);

            return saveTriggerWorkflowNodeTestOutput(
                workflowId, workflowNodeName, workflowTrigger.get(), connectionId, environmentId);
        } else {
            List<WorkflowTestConfigurationConnection> workflowTestConfigurationConnections =
                workflowTestConfigurationService.getWorkflowTestConfigurationConnections(
                    workflowId, workflowNodeName, environmentId);

            Map<String, Long> connectionIds = MapUtils.toMap(
                workflowTestConfigurationConnections,
                WorkflowTestConfigurationConnection::getWorkflowConnectionKey,
                WorkflowTestConfigurationConnection::getConnectionId);

            return saveActionWorkflowNodeTestOutput(workflowNodeName, workflow, connectionIds, environmentId);
        }
    }

    @Override
    @WorkflowCacheEvict(cacheNames = {
        PREVIOUS_WORKFLOW_NODE_OUTPUTS_CACHE, PREVIOUS_WORKFLOW_NODE_SAMPLE_OUTPUTS_CACHE
    })
    @SuppressWarnings("unchecked")
    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId(#workflowId, 'WORKFLOW_EDIT', #environmentId)")
    public WorkflowNodeTestOutput saveWorkflowNodeTestOutput(
        @WorkflowIdParam String workflowId, String workflowNodeName, Map<String, Object> inputParameters,
        @EnvironmentIdParam long environmentId) {

        Workflow workflow = workflowService.getWorkflow(workflowId);

        WorkflowTask workflowTask = workflow.getTask(workflowNodeName);

        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTask.getType());

        List<WorkflowTestConfigurationConnection> workflowTestConfigurationConnections =
            workflowTestConfigurationService.getWorkflowTestConfigurationConnections(
                workflowId, workflowNodeName, environmentId);

        Map<String, Long> connectionIds = MapUtils.toMap(
            workflowTestConfigurationConnections, WorkflowTestConfigurationConnection::getWorkflowConnectionKey,
            WorkflowTestConfigurationConnection::getConnectionId);

        Map<String, ?> inputs = workflowTestConfigurationService.getWorkflowTestConfigurationInputs(
            workflowId, environmentId);

        Map<String, ?> outputs = workflowNodeOutputFacade.getPreviousWorkflowNodeSampleOutputs(
            workflowId, workflowTask.getName(), environmentId);

        Map<String, Object> evaluatedParameters = (Map<String, Object>) workflowTask.evaluateParameters(
            MapUtils.concat((Map<String, Object>) inputs, (Map<String, Object>) outputs), evaluator);

        Map<String, Object> mergedParameters = MapUtils.concat(evaluatedParameters, inputParameters);

        Map<String, ?> extensions = evaluator.evaluate(workflowTask.getExtensions(), outputs);

        return executeAndSaveTestOutput(
            workflow.getId(), workflowNodeName, workflowNodeType, mergedParameters, connectionIds, extensions,
            environmentId, this::executeActionPerform, this::executeActionOutput);
    }

    @Override
    public void saveWorkflowNodeTestOutput(
        WorkflowExecutionId workflowExecutionId, long environmentId, WebhookRequest webhookRequest) {

        JobPrincipalAccessor jobPrincipalAccessor = jobPrincipalAccessorRegistry.getJobPrincipalAccessor(
            workflowExecutionId.getType());

        String workflowId = jobPrincipalAccessor.getLastWorkflowId(workflowExecutionId.getWorkflowUuid());

        Workflow workflow = workflowService.getWorkflow(workflowId);

        WorkflowTrigger workflowTrigger = WorkflowTrigger.of(workflowExecutionId.getTriggerName(), workflow);

        WorkflowNodeType triggerWorkflowNodeType = WorkflowNodeType.ofType(workflowTrigger.getType());

        Map<String, ?> triggerParameters = workflowTrigger.evaluateParameters(
            workflowTestConfigurationService.getWorkflowTestConfigurationInputs(workflowId, environmentId),
            evaluator);

        Long connectionId = null;

        List<WorkflowTestConfigurationConnection> workflowTestConfigurationConnections =
            workflowTestConfigurationService.getWorkflowTestConfigurationConnections(
                workflowId, workflowTrigger.getName(), environmentId);

        if (!workflowTestConfigurationConnections.isEmpty()) {
            WorkflowTestConfigurationConnection workflowTestConfigurationConnection =
                workflowTestConfigurationConnections.getFirst();

            connectionId = workflowTestConfigurationConnection.getConnectionId();
        }

        TriggerOutput triggerOutput = triggerDefinitionFacade.executeTrigger(
            triggerWorkflowNodeType.name(), triggerWorkflowNodeType.version(),
            triggerWorkflowNodeType.operation(), null, workflowExecutionId.getWorkflowUuid(), null,
            triggerParameters, Map.of(), webhookRequest, connectionId, environmentId, workflowExecutionId.getType(),
            true);

        if (hasEvent(triggerOutput)) {
            saveWorkflowNodeSampleOutput(
                workflowId, workflowTrigger.getName(), triggerOutput.value(), environmentId);

            webhookTriggerTestFacade.disableTrigger(
                workflowId, workflowTrigger.getName(), environmentId, workflowExecutionId.getType());
        }
    }

    private Object executeClusterElement(
        String workflowId, String workflowNodeName, WorkflowNodeType workflowNodeType,
        String clusterElementWorkflowNodeName, Map<String, ?> inputParameters, Map<String, Long> connectionIds,
        Map<String, ?> extensions, long environmentId) {

        if (Objects.equals(workflowNodeType.name(), ScriptComponentDefinition.SCRIPT)) {
            return actionDefinitionFacade.executePerform(
                workflowNodeType.name(), workflowNodeType.version(), workflowNodeType.operation(), null, null,
                null, null, null, inputParameters, connectionIds, extensions, environmentId, null, true,
                null, null, null);
        } else {
            ComponentConnection componentConnection = getClusterElementComponentConnection(
                workflowId, workflowNodeName, clusterElementWorkflowNodeName, environmentId);

            return clusterElementDefinitionService.executeTool(
                workflowNodeType.name(), workflowNodeType.version(),
                Objects.requireNonNull(workflowNodeType.operation()), inputParameters, componentConnection,
                environmentId, null, true);
        }
    }

    private Object executeActionPerform(
        String workflowId, WorkflowNodeType workflowNodeType, Map<String, ?> inputParameters,
        Map<String, Long> connectionIds, Map<String, ?> extensions, long environmentId) {

        return actionDefinitionFacade.executePerform(
            workflowNodeType.name(), workflowNodeType.version(), workflowNodeType.operation(), null, null, null, null,
            workflowId, inputParameters, connectionIds, extensions, environmentId, null, true, Map.of(), null, null);
    }

    private WorkflowNodeTestOutput executeAndSaveTestOutput(
        String workflowId, String workflowNodeName, WorkflowNodeType workflowNodeType, Map<String, ?> inputParameters,
        Map<String, Long> connectionIds, Map<String, ?> extensions, long environmentId,
        TestPerformFunction performFunction) {

        return executeAndSaveTestOutput(
            workflowId, workflowNodeName, workflowNodeType, inputParameters, connectionIds, extensions, environmentId,
            performFunction, null);
    }

    private WorkflowNodeTestOutput executeAndSaveTestOutput(
        String workflowId, String workflowNodeName, WorkflowNodeType workflowNodeType, Map<String, ?> inputParameters,
        Map<String, Long> connectionIds, Map<String, ?> extensions, long environmentId,
        TestPerformFunction performFunction, @Nullable TestOutputFunction outputFunction) {

        Object value = performFunction.execute(
            workflowId, workflowNodeType, inputParameters, connectionIds, extensions, environmentId);

        if (value == null) {
            return null;
        }

        SampleOutput sampleOutput = truncateSampleOutput(value);

        OutputResponse outputResponse = SchemaUtils.toOutput(
            sampleOutput.value(), PropertyFactory.OUTPUT_FACTORY_FUNCTION, PropertyFactory.PROPERTY_FACTORY);

        if (outputResponse == null) {
            return null;
        }

        if (outputFunction != null && value instanceof List<?> list && list.isEmpty()) {
            outputResponse = withOutputFunctionSchema(
                workflowId, outputResponse, workflowNodeType, inputParameters, connectionIds, outputFunction);
        }

        return workflowNodeTestOutputService.save(
            Validate.notNull(workflowId, "workflowId"), workflowNodeName, workflowNodeType, outputResponse,
            sampleOutput.truncated(), environmentId);
    }

    @Nullable
    private ComponentConnection getClusterElementComponentConnection(
        String workflowId, String workflowNodeName, String clusterElementWorkflowNodeName, long environmentId) {

        List<WorkflowTestConfigurationConnection> connections =
            workflowTestConfigurationService.getWorkflowTestConfigurationConnections(
                workflowId, workflowNodeName, environmentId);

        if (connections.isEmpty()) {
            return null;
        }

        WorkflowTestConfigurationConnection workflowTestConfigurationConnection = connections.stream()
            .filter(connection -> Objects.equals(connection.getWorkflowConnectionKey(), clusterElementWorkflowNodeName))
            .findFirst()
            .orElse(null);

        if (workflowTestConfigurationConnection == null) {
            return null;
        }

        Connection connection = connectionService.getConnection(workflowTestConfigurationConnection.getConnectionId());

        return new ComponentConnection(
            connection.getComponentName(), connection.getConnectionVersion(), connection.getId(),
            connection.getParameters(), connection.getAuthorizationType());
    }

    @SuppressWarnings("unchecked")
    private ClusterElementTestContext getClusterElementTestContext(
        String workflowId, String workflowNodeName, String clusterElementTypeName,
        String clusterElementWorkflowNodeName, long environmentId) {

        Workflow workflow = workflowService.getWorkflow(workflowId);

        WorkflowTask workflowTask = workflow.getTask(workflowNodeName);

        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTask.getType());

        ClusterElementMap clusterElementMap = ClusterElementMap.of(workflowTask.getExtensions());

        ClusterElementType clusterElementType = clusterElementDefinitionService.getClusterElementType(
            workflowNodeType.name(), workflowNodeType.version(), clusterElementTypeName);

        ClusterElement clusterElement = clusterElementMap.getClusterElement(
            clusterElementType, clusterElementWorkflowNodeName);

        WorkflowNodeType clusterElementWorkflowNodeType = WorkflowNodeType.ofType(clusterElement.getType());

        List<WorkflowTestConfigurationConnection> workflowTestConfigurationConnections =
            workflowTestConfigurationService.getWorkflowTestConfigurationConnections(
                workflowId, workflowNodeName, environmentId);

        Map<String, Long> connectionIds = MapUtils.toMap(
            workflowTestConfigurationConnections, WorkflowTestConfigurationConnection::getWorkflowConnectionKey,
            WorkflowTestConfigurationConnection::getConnectionId);

        Map<String, ?> inputs = workflowTestConfigurationService.getWorkflowTestConfigurationInputs(
            workflowId, environmentId);

        Map<String, ?> outputs = workflowNodeOutputFacade.getPreviousWorkflowNodeSampleOutputs(
            workflowId, workflowTask.getName(), environmentId);

        Map<String, Object> inputParameters = (Map<String, Object>) workflowTask.evaluateParameters(
            MapUtils.concat((Map<String, Object>) inputs, (Map<String, Object>) outputs), evaluator);

        Map<String, Object> clusterElementInputParameters = evaluator.evaluate(
            clusterElement.getParameters(), outputs);

        inputParameters = MapUtils.concat(inputParameters, clusterElementInputParameters);

        return new ClusterElementTestContext(
            workflow, workflowNodeType, clusterElementMap, clusterElement, clusterElementWorkflowNodeType,
            inputParameters, connectionIds, outputs);
    }

    private Map<String, Object> getScriptInputParametersFromSource(
        String workflowId, String workflowNodeName, WorkflowNodeType workflowNodeType,
        ClusterElementMap clusterElementMap, Map<String, ?> outputs, long environmentId) {

        Optional<ClusterElement> sourceClusterElementOptional = clusterElementMap.fetchClusterElement(SOURCE);

        if (sourceClusterElementOptional.isEmpty()) {
            return Map.of();
        }

        ScriptCodeEditorInputProvider scriptCodeEditorInputProvider = scriptCodeEditorInputProviders.stream()
            .filter(inputProvider -> Objects.equals(inputProvider.getRootComponentName(), workflowNodeType.name()))
            .findFirst()
            .orElse(null);

        if (scriptCodeEditorInputProvider == null) {
            return Map.of();
        }

        ClusterElement sourceClusterElement = sourceClusterElementOptional.get();

        Map<String, ?> sourceInputParameters = evaluator.evaluate(sourceClusterElement.getParameters(), outputs);

        ComponentConnection sourceComponentConnection = getClusterElementComponentConnection(
            workflowId, workflowNodeName, sourceClusterElement.getWorkflowNodeName(), environmentId);

        return scriptCodeEditorInputProvider.getScriptInputParameters(
            workflowNodeType.version(), sourceClusterElement.getComponentName(),
            sourceClusterElement.getComponentVersion(), sourceClusterElement.getClusterElementName(),
            sourceInputParameters, sourceComponentConnection);
    }

    private static boolean hasEvent(@Nullable TriggerOutput triggerOutput) {
        if (triggerOutput == null || triggerOutput.value() == null) {
            return false;
        }

        return triggerOutput.batch() || !(triggerOutput.value() instanceof Collection<?> values) || !values.isEmpty();
    }

    @SuppressWarnings("unchecked")
    private WorkflowNodeTestOutput saveActionWorkflowNodeTestOutput(
        String workflowNodeName, Workflow workflow, Map<String, Long> connectionIds, long environmentId) {

        WorkflowTask workflowTask = workflow.getTask(workflowNodeName);

        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTask.getType());

        Map<String, ?> inputs = workflowTestConfigurationService.getWorkflowTestConfigurationInputs(
            workflow.getId(), environmentId);
        Map<String, ?> outputs = workflowNodeOutputFacade.getPreviousWorkflowNodeSampleOutputs(
            workflow.getId(), workflowTask.getName(), environmentId);

        Map<String, ?> inputParameters = workflowTask.evaluateParameters(
            MapUtils.concat((Map<String, Object>) inputs, (Map<String, Object>) outputs), evaluator);

        Map<String, ?> extensions = evaluator.evaluate(workflowTask.getExtensions(), outputs);

        return executeAndSaveTestOutput(
            workflow.getId(), workflowNodeName, workflowNodeType, inputParameters, connectionIds, extensions,
            environmentId, this::executeActionPerform, this::executeActionOutput);
    }

    private WorkflowNodeTestOutput saveTriggerWorkflowNodeTestOutput(
        String workflowId, String workflowNodeName, WorkflowTrigger workflowTrigger, Long connectionId,
        long environmentId) {

        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTrigger.getType());

        Map<String, ?> inputs = workflowTestConfigurationService.getWorkflowTestConfigurationInputs(
            workflowId, environmentId);

        TriggerOutput triggerOutput = triggerDefinitionFacade.executeTrigger(
            workflowNodeType.name(), workflowNodeType.version(), workflowNodeType.operation(), null, null, null,
            workflowTrigger.evaluateParameters(inputs, evaluator), null, null, connectionId, environmentId, null, true);

        Object value = triggerOutput.value();

        if (!triggerOutput.batch() && triggerOutput.value() instanceof Collection<?> triggerOutputValues) {
            List<Object> outputsList = new ArrayList<>(triggerOutputValues);

            if (!outputsList.isEmpty()) {
                value = outputsList.getLast();
            }
        }

        SampleOutput sampleOutput = truncateSampleOutput(value);

        OutputResponse outputResponse = SchemaUtils.toOutput(
            sampleOutput.value(), PropertyFactory.OUTPUT_FACTORY_FUNCTION, PropertyFactory.PROPERTY_FACTORY);

        if (outputResponse == null) {
            return null;
        }

        return workflowNodeTestOutputService.save(
            workflowId, workflowNodeName, workflowNodeType, outputResponse, sampleOutput.truncated(), environmentId);
    }

    private OutputResponse withOutputFunctionSchema(
        String workflowId, OutputResponse outputResponse, WorkflowNodeType workflowNodeType,
        Map<String, ?> inputParameters, Map<String, Long> connectionIds, TestOutputFunction outputFunction) {

        try {
            OutputResponse functionOutputResponse = outputFunction.execute(
                workflowId, workflowNodeType, inputParameters, connectionIds);

            if (functionOutputResponse != null && functionOutputResponse.outputSchema() != null) {
                return new OutputResponse(functionOutputResponse.outputSchema(), outputResponse.sampleOutput());
            }
        } catch (RuntimeException e) {
            if (log.isDebugEnabled()) {
                log.debug("Output schema of node {} was not resolved: {}", workflowNodeType, e.getMessage());
            }
        }

        return outputResponse;
    }

    private @Nullable OutputResponse executeActionOutput(
        String workflowId, WorkflowNodeType workflowNodeType, Map<String, ?> inputParameters,
        Map<String, Long> connectionIds) {

        return actionDefinitionFacade.executeOutput(
            workflowNodeType.name(), workflowNodeType.version(), workflowNodeType.operation(), inputParameters,
            connectionIds, workflowId);
    }

    private static @Nullable String fetchWorkflowTaskType(Workflow workflow, String workflowNodeName) {
        for (WorkflowTask workflowTask : WorkflowTaskUtils.getTasks(workflow.getTasks(), null)) {
            if (Objects.equals(workflowTask.getName(), workflowNodeName)) {
                return workflowTask.getType();
            }
        }

        return null;
    }

    private static WorkflowNodeType getWorkflowNodeType(Workflow workflow, String workflowNodeName) {
        String type = WorkflowTrigger.fetch(workflow, workflowNodeName)
            .map(WorkflowTrigger::getType)
            .orElseGet(() -> {
                WorkflowTask workflowTask = workflow.getTask(workflowNodeName);

                return workflowTask.getType();
            });

        return WorkflowNodeType.ofType(type);
    }

    private static OutputResponse toSampleOutputResponse(SampleOutput sampleOutput) {
        Property outputSchema = Property.toProperty(
            (com.bytechef.component.definition.Property) SchemaUtils.getOutputSchema(
                sampleOutput.value(), PropertyFactory.PROPERTY_FACTORY));

        return new OutputResponse(outputSchema, sampleOutput.value());
    }

    private SampleOutput truncateSampleOutput(Object value) {
        AtomicBoolean truncated = new AtomicBoolean();

        Object sampleOutput = truncateSampleOutput(value, truncated);

        return new SampleOutput(sampleOutput, truncated.get());
    }

    private Object truncateSampleOutput(Object value, AtomicBoolean truncated) {
        if (value instanceof Map<?, ?> map) {
            Map<Object, Object> truncatedMap = new LinkedHashMap<>();

            for (Map.Entry<?, ?> entry : map.entrySet()) {
                truncatedMap.put(entry.getKey(), truncateSampleOutput(entry.getValue(), truncated));
            }

            return truncatedMap;
        }

        if (value instanceof Collection<?> collection) {
            if (collection.size() > maxSampleItems) {
                truncated.set(true);
            }

            return collection.stream()
                .limit(maxSampleItems)
                .map(item -> truncateSampleOutput(item, truncated))
                .collect(Collectors.toCollection(ArrayList::new));
        }

        if (value instanceof Object[] array && array.length > maxSampleItems) {
            return truncateSampleOutput(Arrays.asList(array), truncated);
        }

        return value;
    }

    @FunctionalInterface
    private interface TestOutputFunction {

        @Nullable
        OutputResponse execute(
            String workflowId, WorkflowNodeType workflowNodeType, Map<String, ?> inputParameters,
            Map<String, Long> connectionIds);
    }

    @FunctionalInterface
    private interface TestPerformFunction {

        Object execute(
            String workflowId, WorkflowNodeType workflowNodeType, Map<String, ?> inputParameters,
            Map<String, Long> connectionIds, Map<String, ?> extensions, long environmentId);
    }

    private record SampleOutput(Object value, boolean truncated) {
    }

    private record ClusterElementTestContext(
        Workflow workflow, WorkflowNodeType workflowNodeType, ClusterElementMap clusterElementMap,
        ClusterElement clusterElement, WorkflowNodeType clusterElementWorkflowNodeType,
        Map<String, Object> inputParameters, Map<String, Long> connectionIds, Map<String, ?> outputs) {
    }
}

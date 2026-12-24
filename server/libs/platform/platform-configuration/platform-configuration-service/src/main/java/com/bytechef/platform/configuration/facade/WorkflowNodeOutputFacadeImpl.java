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

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.configuration.util.WorkflowTaskUtils;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.platform.component.domain.ActionDefinition;
import com.bytechef.platform.component.domain.ArrayProperty;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.FileEntryProperty;
import com.bytechef.platform.component.domain.TriggerDefinition;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.facade.TriggerDefinitionFacade;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.configuration.cache.WorkflowCacheManager;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import com.bytechef.platform.configuration.domain.WorkflowNodeTestOutput;
import com.bytechef.platform.configuration.domain.WorkflowTestConfigurationConnection;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.configuration.dto.ClusterElementOutputDTO;
import com.bytechef.platform.configuration.dto.WorkflowNodeOutputDTO;
import com.bytechef.platform.configuration.service.WorkflowNodeTestOutputService;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.domain.BaseProperty;
import com.bytechef.platform.domain.OutputResponse;
import com.bytechef.platform.security.web.authentication.PrincipalEnvironment;
import com.bytechef.platform.workflow.task.dispatcher.domain.ObjectProperty;
import com.bytechef.platform.workflow.task.dispatcher.domain.Property;
import com.bytechef.platform.workflow.task.dispatcher.domain.TaskDispatcherDefinition;
import com.bytechef.platform.workflow.task.dispatcher.graph.GraphTransitionUtils;
import com.bytechef.platform.workflow.task.dispatcher.map.MapDataSource;
import com.bytechef.platform.workflow.task.dispatcher.service.TaskDispatcherDefinitionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional
public class WorkflowNodeOutputFacadeImpl implements WorkflowNodeOutputFacade {

    private static final Logger log = LoggerFactory.getLogger(WorkflowNodeOutputFacadeImpl.class);

    private static final ThreadLocal<OutputResolution> CURRENT_OUTPUT_RESOLUTION = new ThreadLocal<>();

    private final ActionDefinitionFacade actionDefinitionFacade;
    private final ActionDefinitionService actionDefinitionService;
    private final ClusterElementDefinitionFacade clusterElementDefinitionFacade;
    private final ClusterElementDefinitionService clusterElementDefinitionService;
    private final Evaluator evaluator;
    private final TaskDispatcherDefinitionService taskDispatcherDefinitionService;
    private final TriggerDefinitionFacade triggerDefinitionFacade;
    private final TriggerDefinitionService triggerDefinitionService;
    private final WorkflowCacheManager workflowCacheManager;
    private final WorkflowService workflowService;
    private final WorkflowNodeTestOutputService workflowNodeTestOutputService;
    private final WorkflowTestConfigurationService workflowTestConfigurationService;

    @SuppressFBWarnings("EI")
    public WorkflowNodeOutputFacadeImpl(
        ActionDefinitionFacade actionDefinitionFacade, ActionDefinitionService actionDefinitionService,
        ClusterElementDefinitionFacade clusterElementDefinitionFacade,
        ClusterElementDefinitionService clusterElementDefinitionService, Evaluator evaluator,
        TaskDispatcherDefinitionService taskDispatcherDefinitionService,
        TriggerDefinitionFacade triggerDefinitionFacade, TriggerDefinitionService triggerDefinitionService,
        WorkflowCacheManager workflowCacheManager, WorkflowService workflowService,
        WorkflowNodeTestOutputService workflowNodeTestOutputService,
        WorkflowTestConfigurationService workflowTestConfigurationService) {

        this.actionDefinitionFacade = actionDefinitionFacade;
        this.actionDefinitionService = actionDefinitionService;
        this.clusterElementDefinitionFacade = clusterElementDefinitionFacade;
        this.clusterElementDefinitionService = clusterElementDefinitionService;
        this.evaluator = evaluator;
        this.taskDispatcherDefinitionService = taskDispatcherDefinitionService;
        this.triggerDefinitionFacade = triggerDefinitionFacade;
        this.workflowCacheManager = workflowCacheManager;
        this.workflowService = workflowService;
        this.triggerDefinitionService = triggerDefinitionService;
        this.workflowNodeTestOutputService = workflowNodeTestOutputService;
        this.workflowTestConfigurationService = workflowTestConfigurationService;
    }

    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId(#workflowId, 'WORKFLOW_VIEW', #environmentId)")
    @Override
    @Nullable
    public ClusterElementOutputDTO getClusterElementOutput(
        String workflowId, String workflowNodeName, String clusterElementType, String clusterElementWorkflowNodeName,
        long environmentId) {

        ClusterElementOutputDTO clusterElementOutputDTO = null;
        Workflow workflow = workflowService.getWorkflow(workflowId);

        List<WorkflowTask> workflowTasks = workflow.getTasks(true);

        for (WorkflowTask workflowTask : workflowTasks) {
            if (Objects.equals(workflowTask.getName(), workflowNodeName)) {
                clusterElementOutputDTO = getClusterElementOutputDTO(
                    workflowId, workflowTask, clusterElementType, clusterElementWorkflowNodeName, environmentId);

                break;
            }
        }

        return clusterElementOutputDTO;
    }

    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId(#workflowId, 'WORKFLOW_VIEW', #environmentId)")
    @Override
    @Nullable
    public WorkflowNodeOutputDTO getViewableWorkflowNodeOutput(
        String workflowId, String workflowNodeName, long environmentId) {

        return getWorkflowNodeOutput(workflowId, workflowNodeName, environmentId);
    }

    @Override
    @Nullable
    public WorkflowNodeOutputDTO getWorkflowNodeOutput(String workflowId, String workflowNodeName, long environmentId) {
        return withOutputResolution(
            outputResolution -> doGetWorkflowNodeOutput(workflowId, workflowNodeName, environmentId, outputResolution));
    }

    @Override
    @Cacheable(value = PREVIOUS_WORKFLOW_NODE_OUTPUTS_CACHE)
    public List<WorkflowNodeOutputDTO> getPreviousWorkflowNodeOutputs(
        String workflowId, String lastWorkflowNodeName, long environmentId) {

        return withOutputResolution(
            outputResolution -> doGetPreviousWorkflowNodeOutputs(
                workflowId, lastWorkflowNodeName, environmentId, true, outputResolution));
    }

    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId(#workflowId, 'WORKFLOW_VIEW', #environmentId)")
    @Override
    @Cacheable(value = PREVIOUS_WORKFLOW_NODE_SAMPLE_OUTPUTS_CACHE)
    public Map<String, ?> getPreviousWorkflowNodeSampleOutputs(
        String workflowId, String lastWorkflowNodeName, long environmentId) {

        return withOutputResolution(
            outputResolution -> doGetPreviousWorkflowNodeSampleOutputs(
                workflowId, lastWorkflowNodeName, environmentId, outputResolution));
    }

    private @Nullable WorkflowNodeOutputDTO doGetWorkflowNodeOutput(
        String workflowId, String workflowNodeName, long environmentId, OutputResolution outputResolution) {

        WorkflowNodeOutputDTO workflowNodeOutputDTO = null;
        Workflow workflow = workflowService.getWorkflow(workflowId);

        List<WorkflowTrigger> workflowTriggers = WorkflowTrigger.of(workflow);

        for (WorkflowTrigger workflowTrigger : workflowTriggers) {
            if (Objects.equals(workflowTrigger.getName(), workflowNodeName)) {
                workflowNodeOutputDTO = getWorkflowNodeOutputDTO(
                    workflowId, workflowTrigger, environmentId, outputResolution.isPreviousNode(), outputResolution);

                break;
            }
        }

        if (workflowNodeOutputDTO == null) {
            List<WorkflowTask> workflowTasks = workflow.getTasks(true);

            for (WorkflowTask workflowTask : workflowTasks) {
                if (Objects.equals(workflowTask.getName(), workflowNodeName)) {
                    workflowNodeOutputDTO = getWorkflowNodeOutputDTO(
                        workflowId, workflowTask, null, environmentId, outputResolution,
                        outputResolution.isPreviousNode());

                    break;
                }
            }
        }

        return workflowNodeOutputDTO;
    }

    @PreAuthorize("hasWorkflowScopeIfProjectWorkflowInEnvironmentId(#workflowId, 'WORKFLOW_VIEW', #environmentId)")
    @Override
    public void checkWorkflowCache(String workflowId, String lastWorkflowNodeName, long environmentId) {
        long effectiveEnvironmentId = PrincipalEnvironment.resolveEffectiveEnvironmentId(environmentId);

        boolean dynamicOutputDefined = false;
        Workflow workflow = workflowService.getWorkflow(workflowId);

        List<WorkflowTrigger> workflowTriggers = WorkflowTrigger.of(workflow);

        for (WorkflowTrigger workflowTrigger : workflowTriggers) {
            if (Objects.equals(workflowTrigger.getName(), lastWorkflowNodeName)) {
                WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTrigger.getType());

                dynamicOutputDefined = triggerDefinitionService.isDynamicOutputDefined(
                    workflowNodeType.name(), workflowNodeType.version(),
                    Objects.requireNonNull(workflowNodeType.operation()));

                break;
            }
        }

        if (!dynamicOutputDefined) {
            List<WorkflowTask> workflowTasks = workflow.getTasks(lastWorkflowNodeName);

            for (WorkflowTask workflowTask : workflowTasks) {
                if (Objects.equals(workflowTask.getName(), lastWorkflowNodeName)) {
                    WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTask.getType());

                    if (workflowNodeType.operation() == null) {
                        dynamicOutputDefined = taskDispatcherDefinitionService.isDynamicOutputDefined(
                            workflowNodeType.name(), workflowNodeType.version());
                    } else {
                        dynamicOutputDefined = actionDefinitionService.isDynamicOutputDefined(
                            workflowNodeType.name(), workflowNodeType.version(), workflowNodeType.operation());
                    }

                    break;
                }
            }
        }

        if (dynamicOutputDefined) {
            for (String cacheName : WORKFLOW_CACHE_NAMES) {
                workflowCacheManager.clearCacheForWorkflow(workflowId, cacheName, effectiveEnvironmentId);
            }
        }
    }

    private OutputResponse checkOutputSchemaIsFileEntryProperty(OutputResponse outputResponse) {
        if (outputResponse != null && outputResponse.outputSchema() instanceof FileEntryProperty) {
            // Force UI to test component to get the real fileEntry instance

            return null;
        }

        return outputResponse;
    }

    private OutputResponse checkTriggerOutput(OutputResponse outputResponse, TriggerDefinition triggerDefinition) {
        if (outputResponse != null && !triggerDefinition.isBatch() &&
            outputResponse.outputSchema() instanceof ArrayProperty arrayProperty) {

            List<?> items = arrayProperty.getItems();

            if (!items.isEmpty()) {
                List<?> sampleOutput = (List<?>) outputResponse.sampleOutput();

                outputResponse = new OutputResponse(
                    (BaseProperty) items.getFirst(), sampleOutput == null ? null : sampleOutput.getFirst(),
                    outputResponse.placeholder(), outputResponse.sampleOutputGenerated());
            }
        }

        return outputResponse;
    }

    private static boolean isRealSampleOutput(@Nullable OutputResponse outputResponse) {
        return outputResponse != null && !outputResponse.sampleOutputGenerated();
    }

    private static boolean containsWorkflowTask(List<WorkflowTask> workflowTasks, String workflowNodeName) {
        List<WorkflowTask> allWorkflowTasks = workflowTasks.stream()
            .flatMap(workflowTask -> CollectionUtils.stream(workflowTask.getTasks()))
            .toList();

        return allWorkflowTasks.stream()
            .anyMatch(workflowTask -> Objects.equals(workflowTask.getName(), workflowNodeName));
    }

    private static List<WorkflowTask> getChildWorkflowTasks(
        WorkflowTask workflowTask, WorkflowNodeType workflowNodeType) {

        if (Objects.equals(workflowNodeType.name(), "each")) {
            Map<String, ?> iterateeMap = MapUtils.getMap(workflowTask.getParameters(), "iteratee", Map.of());

            return iterateeMap.isEmpty() ? List.of() : List.of(new WorkflowTask(iterateeMap));
        } else if (Objects.equals(workflowNodeType.name(), "condition")) {
            List<WorkflowTask> childWorkflowTasks = new ArrayList<>();

            childWorkflowTasks.addAll(getWorkflowTaskList(workflowTask.getParameters(), "caseTrue"));
            childWorkflowTasks.addAll(getWorkflowTaskList(workflowTask.getParameters(), "caseFalse"));

            return childWorkflowTasks;
        } else if (Objects.equals(workflowNodeType.name(), "branch")) {
            List<WorkflowTask> childWorkflowTasks = new ArrayList<>();

            List<Map<String, ?>> cases = MapUtils.getList(
                workflowTask.getParameters(), "cases", new TypeReference<Map<String, ?>>() {}, List.of());

            for (Map<String, ?> branchCase : cases) {
                childWorkflowTasks.addAll(getWorkflowTaskList(branchCase, "tasks"));
            }

            childWorkflowTasks.addAll(getWorkflowTaskList(workflowTask.getParameters(), "default"));

            return childWorkflowTasks;
        } else if (Objects.equals(workflowNodeType.name(), "fork-join")) {
            List<List<Map<String, ?>>> branches = MapUtils.getList(
                workflowTask.getParameters(), "branches", new TypeReference<>() {}, List.of());

            return branches.stream()
                .flatMap(List::stream)
                .map(WorkflowTask::new)
                .toList();
        } else if (Objects.equals(workflowNodeType.name(), "graph")) {
            return getWorkflowTaskList(workflowTask.getParameters(), "nodes");
        } else if (Objects.equals(workflowNodeType.name(), "on-error")) {
            return getWorkflowTaskList(workflowTask.getParameters(), "on-error-branch");
        } else {
            return getWorkflowTaskList(workflowTask.getParameters(), "iteratee");
        }
    }

    private static @Nullable List<WorkflowTask> getRepeatedWorkflowTasks(
        Workflow workflow, @Nullable String workflowNodeName) {

        if (workflowNodeName == null) {
            return null;
        }

        List<WorkflowTask> repeatedScopeWorkflowTasks = null;
        int repeatedScopeSize = Integer.MAX_VALUE;

        for (WorkflowTask workflowTask : workflow.getTasks(true)) {
            WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTask.getType());

            List<WorkflowTask> scopeWorkflowTasks;
            List<WorkflowTask> scopeMemberWorkflowTasks;

            if (!Objects.equals(workflowNodeType.name(), "loop")) {
                continue;
            }

            scopeWorkflowTasks = getWorkflowTaskList(workflowTask.getParameters(), "iteratee");
            scopeMemberWorkflowTasks = WorkflowTaskUtils.getTasks(scopeWorkflowTasks, null);

            boolean containsWorkflowNode = scopeMemberWorkflowTasks.stream()
                .anyMatch(scopeMemberWorkflowTask -> Objects.equals(
                    scopeMemberWorkflowTask.getName(), workflowNodeName));

            if (containsWorkflowNode && scopeMemberWorkflowTasks.size() < repeatedScopeSize) {
                repeatedScopeWorkflowTasks = scopeWorkflowTasks;
                repeatedScopeSize = scopeMemberWorkflowTasks.size();
            }
        }

        if (repeatedScopeWorkflowTasks == null || repeatedScopeWorkflowTasks.isEmpty()) {
            return null;
        }

        WorkflowTask lastRepeatedWorkflowTask = repeatedScopeWorkflowTasks.getLast();

        Map<String, WorkflowTask> workflowTaskMap = new LinkedHashMap<>();

        for (WorkflowTask workflowTask : workflow.getTasks(workflowNodeName)) {
            workflowTaskMap.putIfAbsent(workflowTask.getName(), workflowTask);
        }

        for (WorkflowTask workflowTask : workflow.getTasks(lastRepeatedWorkflowTask.getName())) {
            workflowTaskMap.putIfAbsent(workflowTask.getName(), workflowTask);
        }

        return new ArrayList<>(workflowTaskMap.values());
    }

    private static PreviousWorkflowTasks getPreviousWorkflowTasks(
        Workflow workflow, @Nullable String lastWorkflowNodeName, @Nullable List<WorkflowTask> repeatedWorkflowTasks) {

        List<WorkflowTask> pathWorkflowTasks = workflow.getTasks(lastWorkflowNodeName);

        if (lastWorkflowNodeName == null) {
            return new PreviousWorkflowTasks(pathWorkflowTasks, false);
        }

        List<WorkflowTask> previousWorkflowTasks = new ArrayList<>(
            repeatedWorkflowTasks == null ? pathWorkflowTasks : repeatedWorkflowTasks);
        boolean lastWorkflowNodeIncluded = repeatedWorkflowTasks != null;

        for (WorkflowTask pathWorkflowTask : pathWorkflowTasks) {
            WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(pathWorkflowTask.getType());

            if (!Objects.equals(workflowNodeType.name(), "graph")) {
                continue;
            }

            List<WorkflowTask> graphMemberWorkflowTasks = getWorkflowTaskList(
                pathWorkflowTask.getParameters(), "nodes");

            if (Objects.equals(pathWorkflowTask.getName(), lastWorkflowNodeName)) {
                previousWorkflowTasks.addAll(graphMemberWorkflowTasks);

                continue;
            }

            List<String> graphMemberNames = graphMemberWorkflowTasks.stream()
                .map(WorkflowTask::getName)
                .toList();

            String enclosingGraphMemberName = pathWorkflowTasks.stream()
                .map(WorkflowTask::getName)
                .filter(graphMemberNames::contains)
                .reduce((firstName, secondName) -> secondName)
                .orElse(null);

            if (enclosingGraphMemberName == null) {
                continue;
            }

            Set<String> precedingGraphMemberNames = GraphTransitionUtils.getPrecedingNodeNames(
                MapUtils.getList(
                    pathWorkflowTask.getParameters(), "transitions", new TypeReference<Map<String, ?>>() {},
                    List.of()),
                enclosingGraphMemberName, graphMemberNames);

            boolean enclosingGraphMemberIsLastWorkflowNode = Objects.equals(
                enclosingGraphMemberName, lastWorkflowNodeName);

            if (enclosingGraphMemberIsLastWorkflowNode &&
                precedingGraphMemberNames.contains(enclosingGraphMemberName)) {

                lastWorkflowNodeIncluded = true;
            }

            List<WorkflowTask> reachableWorkflowTasks = new ArrayList<>();

            for (WorkflowTask previousWorkflowTask : previousWorkflowTasks) {
                String previousWorkflowTaskName = previousWorkflowTask.getName();

                if (!graphMemberNames.contains(previousWorkflowTaskName)) {
                    reachableWorkflowTasks.add(previousWorkflowTask);

                    continue;
                }

                if (!Objects.equals(previousWorkflowTaskName, enclosingGraphMemberName)) {
                    continue;
                }

                for (WorkflowTask graphMemberWorkflowTask : graphMemberWorkflowTasks) {
                    String graphMemberName = graphMemberWorkflowTask.getName();

                    if (precedingGraphMemberNames.contains(graphMemberName) &&
                        !Objects.equals(graphMemberName, enclosingGraphMemberName)) {

                        reachableWorkflowTasks.add(graphMemberWorkflowTask);
                    }
                }

                reachableWorkflowTasks.add(previousWorkflowTask);
            }

            previousWorkflowTasks = reachableWorkflowTasks;
        }

        return new PreviousWorkflowTasks(previousWorkflowTasks, lastWorkflowNodeIncluded);
    }

    private static List<WorkflowTask> getWorkflowTaskList(Map<String, ?> parameters, String key) {
        return MapUtils.getList(parameters, key, new TypeReference<Map<String, ?>>() {}, List.of())
            .stream()
            .map(WorkflowTask::new)
            .toList();
    }

    private List<WorkflowNodeOutputDTO> doGetPreviousWorkflowNodeOutputs(
        String workflowId, String lastWorkflowNodeName, long environmentId, boolean includeRepeatedTasks,
        OutputResolution outputResolution) {

        List<WorkflowNodeOutputDTO> workflowNodeOutputDTOs = new ArrayList<>();

        Workflow workflow = workflowService.getWorkflow(workflowId);

        List<WorkflowTrigger> workflowTriggers = WorkflowTrigger.of(workflow);

        for (WorkflowTrigger workflowTrigger : workflowTriggers) {
            if (lastWorkflowNodeName != null && Objects.equals(workflowTrigger.getName(), lastWorkflowNodeName)) {
                break;
            }

            WorkflowNodeOutputDTO workflowNodeOutputDTO = getWorkflowNodeOutputDTO(
                workflowId, workflowTrigger, environmentId, true, outputResolution);

            if (workflowNodeOutputDTO != null) {
                workflowNodeOutputDTOs.add(workflowNodeOutputDTO);
            }
        }

        List<WorkflowTask> repeatedWorkflowTasks = includeRepeatedTasks
            ? getRepeatedWorkflowTasks(workflow, lastWorkflowNodeName) : null;

        PreviousWorkflowTasks previousWorkflowTasks = getPreviousWorkflowTasks(
            workflow, lastWorkflowNodeName, repeatedWorkflowTasks);

        for (WorkflowTask workflowTask : previousWorkflowTasks.workflowTasks()) {
            if (!previousWorkflowTasks.lastWorkflowNodeIncluded() && lastWorkflowNodeName != null &&
                Objects.equals(workflowTask.getName(), lastWorkflowNodeName)) {

                continue;
            }

            WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTask.getType());
            boolean taskDispatcherOutput = true;

            if (Objects.equals(workflowNodeType.name(), "loop") || Objects.equals(workflowNodeType.name(), "each") ||
                Objects.equals(workflowNodeType.name(), "map") ||
                Objects.equals(workflowNodeType.name(), "condition") ||
                Objects.equals(workflowNodeType.name(), "branch") ||
                Objects.equals(workflowNodeType.name(), "fork-join") ||
                Objects.equals(workflowNodeType.name(), "graph") ||
                Objects.equals(workflowNodeType.name(), "on-error")) {

                List<WorkflowTask> childWorkflowTasks = getChildWorkflowTasks(workflowTask, workflowNodeType);

                taskDispatcherOutput = !containsWorkflowTask(childWorkflowTasks, lastWorkflowNodeName);
            }

            WorkflowNodeOutputDTO workflowNodeOutputDTO = getWorkflowNodeOutputDTO(
                workflowId, workflowTask, taskDispatcherOutput, environmentId, outputResolution, true);

            if (workflowNodeOutputDTO != null) {
                workflowNodeOutputDTOs.add(workflowNodeOutputDTO);
            }
        }

        return workflowNodeOutputDTOs;
    }

    private Map<String, ?> doGetPreviousWorkflowNodeSampleOutputs(
        String workflowId, String lastWorkflowNodeName, long environmentId,
        OutputResolution outputResolution) {

        Map<String, ?> cached = outputResolution.getSampleOutputs(lastWorkflowNodeName);

        if (cached != null) {
            return cached;
        }

        outputResolution.putSampleOutputs(lastWorkflowNodeName, Map.of());

        Map<String, ?> result =
            doGetPreviousWorkflowNodeOutputs(workflowId, lastWorkflowNodeName, environmentId, false, outputResolution)
                .stream()
                .filter(workflowNodeOutputDTO -> workflowNodeOutputDTO.getSampleOutput() != null ||
                    workflowNodeOutputDTO.getVariableSampleOutput() != null)
                .collect(
                    Collectors.toMap(
                        WorkflowNodeOutputDTO::workflowNodeName,
                        workflowNodeOutputDTO -> {
                            if (workflowNodeOutputDTO.getSampleOutput() != null) {
                                return workflowNodeOutputDTO.getSampleOutput();
                            }

                            return workflowNodeOutputDTO.getVariableSampleOutput();
                        }));

        outputResolution.putSampleOutputs(lastWorkflowNodeName, result);

        return result;
    }

    private ClusterElementOutputDTO getClusterElementOutputDTO(
        String workflowId, WorkflowTask workflowTask, String clusterElementTypeName,
        String clusterElementWorkflowNodeName, long environmentId) {

        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTask.getType());

        ClusterElementMap clusterElementMap = ClusterElementMap.of(workflowTask.getExtensions());

        com.bytechef.component.definition.ClusterElementDefinition.ClusterElementType clusterElementType =
            clusterElementDefinitionService.getClusterElementType(
                workflowNodeType.name(), workflowNodeType.version(), clusterElementTypeName);

        ClusterElement clusterElement = clusterElementMap.getClusterElement(
            clusterElementType, clusterElementWorkflowNodeName);

        WorkflowNodeType clusterElementWorkflowNodeType = WorkflowNodeType.ofType(clusterElement.getType());

        ClusterElementDefinition clusterElementDefinition = clusterElementDefinitionService.getClusterElementDefinition(
            clusterElementWorkflowNodeType.name(), clusterElementWorkflowNodeType.version(),
            Objects.requireNonNull(clusterElementWorkflowNodeType.operation()));

        Class<? extends BaseProperty> typeClass = workflowNodeType.operation() == null
            ? Property.class : com.bytechef.platform.component.domain.Property.class;

        Optional<WorkflowNodeTestOutput> workflowNodeTestOutputOptional = workflowNodeTestOutputService
            .fetchWorkflowTestNodeOutput(workflowId, clusterElementWorkflowNodeName, environmentId);

        boolean sampleOutputTruncated = workflowNodeTestOutputOptional
            .map(WorkflowNodeTestOutput::isSampleOutputTruncated)
            .orElse(false);

        OutputResponse outputResponse = workflowNodeTestOutputOptional
            .map(workflowNodeTestOutput -> workflowNodeTestOutput.getOutput(typeClass))
            .or(() -> getClusterElementDynamicOutputResponse(workflowId, clusterElement, environmentId))
            .orElse(null);

        boolean testOutputResponse = isRealSampleOutput(outputResponse);

        if (outputResponse == null) {
            outputResponse = checkOutputSchemaIsFileEntryProperty(clusterElementDefinition.getOutputResponse());
        }

        return new ClusterElementOutputDTO(
            clusterElementDefinition, outputResponse, sampleOutputTruncated,
            testOutputResponse, clusterElementWorkflowNodeName);
    }

    private Optional<OutputResponse> getClusterElementDynamicOutputResponse(
        String workflowId, ClusterElement clusterElement, long environmentId) {

        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(clusterElement.getType());

        Map<String, ?> clusterElementParameters = clusterElement.getParameters();

        List<WorkflowTestConfigurationConnection> workflowTestConfigurationConnections =
            workflowTestConfigurationService.getWorkflowTestConfigurationConnections(
                workflowId, clusterElement.getWorkflowNodeName(), environmentId);

        String clusterElementWorkflowNodeName = clusterElement.getWorkflowNodeName();

        Long connectionId = workflowTestConfigurationConnections.stream()
            .filter(connection -> Objects.equals(
                connection.getWorkflowConnectionKey(), clusterElementWorkflowNodeName))
            .map(WorkflowTestConfigurationConnection::getConnectionId)
            .findFirst()
            .orElse(null);

        OutputResponse outputResponse = clusterElementDefinitionFacade.executeOutput(
            clusterElement.getComponentName(), workflowNodeType.version(), workflowNodeType.operation(),
            clusterElementParameters, connectionId);

        return Optional.ofNullable(outputResponse);
    }

    private @Nullable WorkflowNodeOutputDTO getWorkflowNodeOutputDTO(
        String workflowId, WorkflowTask workflowTask, Boolean taskDispatcherOutput, long environmentId,
        OutputResolution outputResolution, boolean previousNode) {

        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTask.getType());

        ActionDefinition actionDefinition = null;
        TaskDispatcherDefinition taskDispatcherDefinition = null;
        OutputResponse variableOutputResponse = null;
        boolean testoutputResponse = false;

        Class<? extends BaseProperty> typeClass = workflowNodeType.operation() == null
            ? Property.class : com.bytechef.platform.component.domain.Property.class;

        Optional<WorkflowNodeTestOutput> workflowNodeTestOutputOptional = workflowNodeTestOutputService
            .fetchWorkflowTestNodeOutput(workflowId, workflowTask.getName(), environmentId);

        boolean sampleOutputTruncated = workflowNodeTestOutputOptional
            .map(WorkflowNodeTestOutput::isSampleOutputTruncated)
            .orElse(false);

        OutputResponse outputResponse = workflowNodeTestOutputOptional
            .map(workflowNodeTestOutput -> workflowNodeTestOutput.getOutput(typeClass))
            .orElse(null);

        try {
            if (workflowNodeType.operation() == null) {
                taskDispatcherDefinition = taskDispatcherDefinitionService.getTaskDispatcherDefinition(
                    workflowNodeType.name(), workflowNodeType.version());
            } else {
                actionDefinition = actionDefinitionService.getActionDefinition(
                    workflowNodeType.name(), workflowNodeType.version(), workflowNodeType.operation());
            }
        } catch (IllegalArgumentException illegalArgumentException) {
            logSkippedNode(workflowTask.getName(), illegalArgumentException);

            return null;
        }

        if (outputResponse == null) {
            if (workflowNodeType.operation() == null) {
                WorkflowTaskDispatcherDynamicOutputResponse workflowTaskDispatcherDynamicOutputResponse = null;
                boolean enclosingPreviousNode = outputResolution.isPreviousNode();

                outputResolution.setPreviousNode(previousNode);

                try {
                    workflowTaskDispatcherDynamicOutputResponse = getWorkflowTaskDispatcherDynamicOutputResponse(
                        workflowId, workflowTask, taskDispatcherDefinition, taskDispatcherOutput, environmentId,
                        outputResolution);
                } catch (RuntimeException runtimeException) {
                    if (!previousNode) {
                        throw runtimeException;
                    }

                    if (log.isDebugEnabled()) {
                        log.debug(
                            "Dynamic output of node {} was not resolved: {}", workflowTask.getName(),
                            runtimeException.getMessage());
                    }
                } finally {
                    outputResolution.setPreviousNode(enclosingPreviousNode);
                }

                if (workflowTaskDispatcherDynamicOutputResponse == null) {
                    outputResponse = taskDispatcherDefinition.getOutputResponse();
                } else {
                    outputResponse = checkOutputSchemaIsFileEntryProperty(
                        workflowTaskDispatcherDynamicOutputResponse.outputResponse);
                    variableOutputResponse = workflowTaskDispatcherDynamicOutputResponse.variableOutputResponse;
                }
            } else {
                outputResponse = checkOutputSchemaIsFileEntryProperty(actionDefinition.getOutputResponse());

                if (outputResponse == null &&
                    !hasMissingRequiredProperties(actionDefinition.getProperties(), workflowTask.getParameters())) {

                    try {
                        outputResponse = outputResolution.resolveDynamicOutput(
                            workflowTask.getName(),
                            () -> getWorkflowTaskDynamicOutputResponse(
                                workflowId, workflowTask, environmentId, outputResolution));

                        testoutputResponse = isRealSampleOutput(outputResponse);
                    } catch (RuntimeException e) {
                        if (!previousNode) {
                            throw e;
                        }

                        log.debug(
                            "Dynamic output of node {} was not resolved: {}", workflowTask.getName(), e.getMessage());
                    }
                }
            }
        } else {
            // Task dispatchers no longer show variable property outputs (loop, each), only real outputs (like map)
            testoutputResponse = true;
        }

        return new WorkflowNodeOutputDTO(
            actionDefinition, null, outputResponse, sampleOutputTruncated,
            taskDispatcherDefinition, testoutputResponse, null, variableOutputResponse, workflowTask.getName());
    }

    private @Nullable WorkflowNodeOutputDTO getWorkflowNodeOutputDTO(
        String workflowId, WorkflowTrigger workflowTrigger, long environmentId, boolean previousNode,
        OutputResolution outputResolution) {

        boolean testoutputResponse = false;
        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTrigger.getType());

        Class<? extends BaseProperty> typeClass = workflowNodeType.operation() == null
            ? Property.class : com.bytechef.platform.component.domain.Property.class;
        TriggerDefinition triggerDefinition;

        try {
            triggerDefinition = triggerDefinitionService.getTriggerDefinition(
                workflowNodeType.name(), workflowNodeType.version(),
                Objects.requireNonNull(workflowNodeType.operation()));
        } catch (IllegalArgumentException illegalArgumentException) {
            logSkippedNode(workflowTrigger.getName(), illegalArgumentException);

            return null;
        }

        Optional<WorkflowNodeTestOutput> workflowNodeTestOutputOptional = workflowNodeTestOutputService
            .fetchWorkflowTestNodeOutput(workflowId, workflowTrigger.getName(), environmentId);

        boolean sampleOutputTruncated = workflowNodeTestOutputOptional
            .map(WorkflowNodeTestOutput::isSampleOutputTruncated)
            .orElse(false);

        OutputResponse outputResponse = workflowNodeTestOutputOptional
            .map(workflowNodeTestOutput -> workflowNodeTestOutput.getOutput(typeClass))
            .or(() -> fetchWorkflowTriggerDynamicOutputResponse(
                workflowId, workflowTrigger, triggerDefinition, environmentId, previousNode, outputResolution))
            .orElse(null);

        if (outputResponse == null) {
            outputResponse = checkOutputSchemaIsFileEntryProperty(triggerDefinition.getOutputResponse());
        } else {
            testoutputResponse = isRealSampleOutput(outputResponse);
        }

        outputResponse = checkTriggerOutput(outputResponse, triggerDefinition);

        return new WorkflowNodeOutputDTO(
            null, null, outputResponse, sampleOutputTruncated, null,
            testoutputResponse, triggerDefinition, workflowTrigger.getName());
    }

    @SuppressWarnings("unchecked")
    private OutputResponse getWorkflowTaskDynamicOutputResponse(
        String workflowId, WorkflowTask workflowTask, long environmentId,
        OutputResolution outputResolution) {

        Map<String, ?> inputs = workflowTestConfigurationService.getWorkflowTestConfigurationInputs(
            workflowId, environmentId);
        OutputResponse outputResponse;

        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTask.getType());

        if (!actionDefinitionService.isDynamicOutputDefined(
            workflowNodeType.name(), workflowNodeType.version(),
            Objects.requireNonNull(workflowNodeType.operation()))) {

            return null;
        }

        Map<String, ?> outputs = doGetPreviousWorkflowNodeSampleOutputs(
            workflowId, workflowTask.getName(), environmentId, outputResolution);

        Map<String, ?> inputParameters = workflowTask.evaluateParameters(
            MapUtils.concat((Map<String, Object>) inputs, (Map<String, Object>) outputs), evaluator);

        List<WorkflowTestConfigurationConnection> workflowTestConfigurationConnections =
            workflowTestConfigurationService
                .getWorkflowTestConfigurationConnections(workflowId, workflowTask.getName(), environmentId);

        Map<String, Long> connectionIds = MapUtils.toMap(
            workflowTestConfigurationConnections,
            WorkflowTestConfigurationConnection::getWorkflowConnectionKey,
            WorkflowTestConfigurationConnection::getConnectionId);

        outputResponse = actionDefinitionFacade.executeOutput(
            workflowNodeType.name(), workflowNodeType.version(), workflowNodeType.operation(), inputParameters,
            connectionIds, workflowId);

        return outputResponse;
    }

    @SuppressWarnings("unchecked")
    private WorkflowTaskDispatcherDynamicOutputResponse getWorkflowTaskDispatcherDynamicOutputResponse(
        String workflowId, WorkflowTask workflowTask, TaskDispatcherDefinition taskDispatcherDefinition,
        Boolean taskDispatcherOutput, long environmentId, OutputResolution outputResolution) {

        Map<String, ?> inputs = workflowTestConfigurationService.getWorkflowTestConfigurationInputs(
            workflowId, environmentId);
        OutputResponse outputResponse = null;
        OutputResponse variableOutputResponse = null;

        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTask.getType());

        if (!taskDispatcherDefinitionService.isDynamicOutputDefined(
            workflowNodeType.name(), workflowNodeType.version())) {

            return null;
        }

        Map<String, ?> outputs = doGetPreviousWorkflowNodeSampleOutputs(
            workflowId, workflowTask.getName(), environmentId, outputResolution);

        Map<String, ?> inputParameters = evaluateTaskDispatcherParameters(
            workflowTask, taskDispatcherDefinition,
            MapUtils.concat((Map<String, Object>) inputs, (Map<String, Object>) outputs));

        if (taskDispatcherOutput == null || taskDispatcherOutput) {
            Map<String, Object> outputInputParameters = new HashMap<>(inputParameters);

            outputInputParameters.put(MapDataSource.WORKFLOW_ID, workflowId);
            outputInputParameters.put(MapDataSource.ENVIRONMENT_ID, environmentId);

            outputResponse = taskDispatcherDefinitionService.executeOutput(
                workflowNodeType.name(), workflowNodeType.version(), outputInputParameters);

            if (outputResponse != null && outputResponse.outputSchema() instanceof ObjectProperty objectProperty) {
                List<? extends Property> properties = objectProperty.getProperties();

                if (properties.isEmpty()) {
                    outputResponse = null;
                }
            }
        }

        if (taskDispatcherOutput == null || !taskDispatcherOutput) {
            variableOutputResponse = taskDispatcherDefinitionService.executeVariableProperties(
                workflowNodeType.name(), workflowNodeType.version(), inputParameters);

            if (variableOutputResponse != null &&
                variableOutputResponse.outputSchema() instanceof ObjectProperty objectProperty) {

                List<? extends Property> properties = objectProperty.getProperties();

                if (properties.isEmpty()) {
                    variableOutputResponse = null;
                }
            }
        }

        return new WorkflowTaskDispatcherDynamicOutputResponse(outputResponse, variableOutputResponse);
    }

    private Map<String, ?> evaluateTaskDispatcherParameters(
        WorkflowTask workflowTask, TaskDispatcherDefinition taskDispatcherDefinition, Map<String, ?> context) {

        List<? extends Property> taskProperties = taskDispatcherDefinition.getTaskProperties();

        Set<String> taskPropertyNames = taskProperties.stream()
            .map(Property::getName)
            .collect(Collectors.toSet());

        Map<String, ?> parameters = workflowTask.getParameters();
        Map<String, Object> taskDispatcherParameters = new HashMap<>();
        Map<String, Object> nestedTaskParameters = new HashMap<>();

        for (Map.Entry<String, ?> entry : parameters.entrySet()) {
            if (taskPropertyNames.contains(entry.getKey())) {
                nestedTaskParameters.put(entry.getKey(), entry.getValue());
            } else {
                taskDispatcherParameters.put(entry.getKey(), entry.getValue());
            }
        }

        Map<String, Object> inputParameters = new HashMap<>(evaluator.evaluate(taskDispatcherParameters, context));

        inputParameters.putAll(evaluator.evaluate(nestedTaskParameters, context, true));

        return inputParameters;
    }

    private Optional<OutputResponse> fetchWorkflowTriggerDynamicOutputResponse(
        String workflowId, WorkflowTrigger workflowTrigger, TriggerDefinition triggerDefinition, long environmentId,
        boolean previousNode, OutputResolution outputResolution) {

        if (hasMissingRequiredProperties(triggerDefinition.getProperties(), workflowTrigger.getParameters())) {
            return Optional.empty();
        }

        if (!previousNode) {
            return Optional.ofNullable(
                outputResolution.resolveDynamicOutput(
                    workflowTrigger.getName(),
                    () -> getWorkflowTriggerDynamicOutputResponse(workflowId, workflowTrigger, environmentId)));
        }

        try {
            return Optional.ofNullable(
                outputResolution.resolveDynamicOutput(
                    workflowTrigger.getName(),
                    () -> getWorkflowTriggerDynamicOutputResponse(workflowId, workflowTrigger, environmentId)));
        } catch (RuntimeException e) {
            log.debug(
                "Dynamic output of trigger {} was not resolved: {}", workflowTrigger.getName(), e.getMessage());

            return Optional.empty();
        }
    }

    private @Nullable OutputResponse getWorkflowTriggerDynamicOutputResponse(
        String workflowId, WorkflowTrigger workflowTrigger, long environmentId) {

        Map<String, ?> inputs = workflowTestConfigurationService.getWorkflowTestConfigurationInputs(
            workflowId, environmentId);
        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTrigger.getType());

        Map<String, ?> inputParameters = workflowTrigger.evaluateParameters(inputs, evaluator);

        Long connectionId = workflowTestConfigurationService
            .fetchWorkflowTestConfigurationConnectionId(workflowId, workflowTrigger.getName(), environmentId)
            .orElse(null);

        return triggerDefinitionFacade.executeOutput(
            workflowNodeType.name(), workflowNodeType.version(), workflowNodeType.operation(), inputParameters,
            connectionId, workflowId);
    }

    private boolean hasMissingRequiredProperties(
        @Nullable List<?> properties, @Nullable Map<String, ?> parameterMap) {

        if (properties == null) {
            return false;
        }

        Set<String> missingRequiredProperties = RequiredPropertyUtils.getMissingRequiredProperties(
            properties, parameterMap == null ? Map.of() : parameterMap, evaluator);

        return !missingRequiredProperties.isEmpty();
    }

    private static <T> T withOutputResolution(Function<OutputResolution, T> function) {
        OutputResolution currentOutputResolution = CURRENT_OUTPUT_RESOLUTION.get();

        if (currentOutputResolution != null) {
            return function.apply(currentOutputResolution);
        }

        OutputResolution outputResolution = new OutputResolution();

        CURRENT_OUTPUT_RESOLUTION.set(outputResolution);

        try {
            return function.apply(outputResolution);
        } finally {
            CURRENT_OUTPUT_RESOLUTION.remove();
        }
    }

    private static void logSkippedNode(String workflowNodeName, IllegalArgumentException illegalArgumentException) {
        if (log.isDebugEnabled()) {
            log.debug(
                "Output of node {} was skipped, its definition is not available: {}", workflowNodeName,
                illegalArgumentException.getMessage());
        }
    }

    private record WorkflowTaskDispatcherDynamicOutputResponse(
        OutputResponse outputResponse, OutputResponse variableOutputResponse) {
    }

    @SuppressFBWarnings("EI")
    private record PreviousWorkflowTasks(List<WorkflowTask> workflowTasks, boolean lastWorkflowNodeIncluded) {
    }

    private static final class OutputResolution {

        private final Map<String, DynamicOutput> dynamicOutputs = new HashMap<>();
        private final Map<String, Map<String, ?>> sampleOutputs = new HashMap<>();
        private boolean previousNode;

        boolean isPreviousNode() {
            return previousNode;
        }

        void setPreviousNode(boolean previousNode) {
            this.previousNode = previousNode;
        }

        @Nullable
        Map<String, ?> getSampleOutputs(String lastWorkflowNodeName) {
            return sampleOutputs.get(lastWorkflowNodeName);
        }

        void putSampleOutputs(String lastWorkflowNodeName, Map<String, ?> workflowNodeSampleOutputs) {
            sampleOutputs.put(lastWorkflowNodeName, workflowNodeSampleOutputs);
        }

        @Nullable
        OutputResponse resolveDynamicOutput(String workflowNodeName, Supplier<@Nullable OutputResponse> supplier) {
            DynamicOutput dynamicOutput = dynamicOutputs.get(workflowNodeName);

            if (dynamicOutput == null) {
                try {
                    dynamicOutput = new DynamicOutput(supplier.get(), null);
                } catch (RuntimeException runtimeException) {
                    dynamicOutput = new DynamicOutput(null, runtimeException);
                }

                dynamicOutputs.put(workflowNodeName, dynamicOutput);
            }

            RuntimeException failure = dynamicOutput.failure();

            if (failure != null) {
                throw failure;
            }

            return dynamicOutput.outputResponse();
        }
    }

    private record DynamicOutput(@Nullable OutputResponse outputResponse, @Nullable RuntimeException failure) {
    }
}

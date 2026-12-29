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

package com.bytechef.component.workflow.cluster;

import static com.bytechef.atlas.configuration.constant.WorkflowConstants.INPUTS;
import static com.bytechef.component.definition.ComponentDsl.dynamicProperties;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.ai.agent.BaseToolFunction.TOOLS;
import static com.bytechef.platform.component.constant.WorkflowConstants.NEW_WORKFLOW_CALL;

import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ClusterElementDefinition.OutputFunction;
import com.bytechef.component.definition.ClusterElementDefinition.PropertiesFunction;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.ComponentDsl.ModifiableValueProperty;
import com.bytechef.component.definition.ai.agent.ToolFunction;
import com.bytechef.component.workflow.subflow.sync.SubflowSyncExecutor;
import com.bytechef.definition.BaseOutputDefinition;
import com.bytechef.definition.BaseProperty;
import com.bytechef.definition.BaseProperty.BaseValueProperty;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowDataSource;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver.Subflow;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public class WorkflowCallWorkflowTool {

    private static final Logger log = LoggerFactory.getLogger(WorkflowCallWorkflowTool.class);

    private static final String WORKFLOW_UUID = "workflowUuid";

    private static final String TOOL_LABEL = "Call Workflow";

    static final String ERROR_NOT_AGENT_CONTEXT = SubflowToolSupport.notAgentContextError(TOOL_LABEL);

    static final String ERROR_ALREADY_SUSPENDED = SubflowToolSupport.alreadySuspendedError(TOOL_LABEL);

    static final String ERROR_RESOLVE_FAILED_PREFIX = SubflowToolSupport.ERROR_RESOLVE_FAILED_PREFIX;

    private WorkflowCallWorkflowTool() {
    }

    public static ClusterElementDefinition<ToolFunction> of(
        SubflowDataSource subflowDataSource, SubflowResolver subflowResolver,
        SubflowSyncExecutor subflowSyncExecutor) {

        return ComponentDsl.<ToolFunction>clusterElement("callWorkflow")
            .title("Call Workflow")
            .description("Calls another workflow as an AI agent tool.")
            .type(TOOLS)
            .properties(
                string(WORKFLOW_UUID)
                    .label("Workflow")
                    .description("The workflow to call when this tool is invoked.")
                    .options(getWorkflowOptionsFunction(subflowDataSource))
                    .required(true),
                dynamicProperties(INPUTS, getPropertiesFunction(subflowDataSource))
                    .description("The input parameters for the sub-workflow.")
                    .propertiesLookupDependsOn(WORKFLOW_UUID))
            .object(() -> getToolFunction(subflowResolver, subflowSyncExecutor))
            .output(getOutputFunction(subflowDataSource));
    }

    private static ToolFunction getToolFunction(
        SubflowResolver subflowResolver, SubflowSyncExecutor subflowSyncExecutor) {

        return (inputParameters, connectionParameters, context) -> {
            String workflowUuid = inputParameters.getRequiredString(WORKFLOW_UUID);
            Map<String, ?> inputs = inputParameters.getMap(INPUTS, Collections.emptyMap());

            boolean pausableTestRun = SubflowToolSupport.isPausableTestRun(context, "callWorkflow");

            if (context.isEditorEnvironment() && !pausableTestRun) {
                return SubflowToolSupport.executeSynchronously(
                    subflowSyncExecutor, workflowUuid, inputs, true,
                    SubflowToolSupport.findCallerJobId(context, "callWorkflow"),
                    SubflowToolSupport.findCallerEnvironmentId(context, "callWorkflow"),
                    SubflowToolSupport.ERROR_SYNC_EXECUTION_FAILED_PREFIX);
            }

            ActionContextAware actionContextAware;

            switch (SubflowToolSupport.checkAgentContext(context, "callWorkflow", TOOL_LABEL)) {
                case SubflowToolSupport.AgentContextCheck.Rejected rejected -> {
                    return rejected.error();
                }
                case SubflowToolSupport.AgentContextCheck.Passed passed -> actionContextAware =
                    passed.actionContextAware();
            }

            if (!pausableTestRun && SubflowToolSupport.isSyncJob(actionContextAware, subflowSyncExecutor)) {
                return SubflowToolSupport.executeSynchronously(
                    subflowSyncExecutor, workflowUuid, inputs, false, actionContextAware.getJobId(),
                    actionContextAware.getEnvironmentId(), SubflowToolSupport.ERROR_SYNC_EXECUTION_FAILED_PREFIX);
            }

            Subflow subflow;

            try {
                subflow = subflowResolver.resolveSubflow(workflowUuid, NEW_WORKFLOW_CALL, pausableTestRun);
            } catch (RuntimeException exception) {
                log.warn(
                    "Sub-workflow resolution failed for uuid={} (jobId={})", workflowUuid,
                    actionContextAware.getJobId(), exception);

                return ERROR_RESOLVE_FAILED_PREFIX + SubflowToolSupport.describe(exception);
            }

            return SubflowToolSupport.suspendForSubflow(
                actionContextAware, subflow, inputs, subflowSyncExecutor.getMaxParallelAgentSubflows(), TOOL_LABEL);
        };
    }

    private static ClusterElementDefinition.OptionsFunction<String> getWorkflowOptionsFunction(
        SubflowDataSource subflowDataSource) {

        return (inputParameters, connectionParameters, lookupDependsOnPaths, searchText, context) -> subflowDataSource
            .getSubWorkflows(PlatformType.AUTOMATION, NEW_WORKFLOW_CALL, searchText)
            .stream()
            .map(subWorkflowEntry -> option(subWorkflowEntry.name(), subWorkflowEntry.workflowUuid()))
            .toList();
    }

    private static OutputFunction getOutputFunction(SubflowDataSource subflowDataSource) {
        return (inputParameters, connectionParameters, context) -> {
            String workflowUuid = inputParameters.getString(WORKFLOW_UUID);

            if (workflowUuid == null || workflowUuid.isEmpty()) {
                return null;
            }

            BaseValueProperty<?> outputSchema = subflowDataSource.getSubWorkflowOutputSchema(workflowUuid);

            if (outputSchema == null) {
                return null;
            }

            return BaseOutputDefinition.OutputResponse.of(toComponentProperty(outputSchema));
        };
    }

    private static PropertiesFunction getPropertiesFunction(SubflowDataSource subflowDataSource) {
        return (inputParameters, connectionParameters, lookupDependsOnPaths, context) -> {

            String workflowUuid = inputParameters.getString(WORKFLOW_UUID);

            if (workflowUuid == null || workflowUuid.isEmpty()) {
                return List.of();
            }

            BaseValueProperty<?> inputSchema = subflowDataSource.getSubWorkflowInputSchema(workflowUuid);

            if (!(inputSchema instanceof BaseProperty.BaseObjectProperty<?> objectProperty)) {
                return List.of();
            }

            @SuppressWarnings("unchecked")
            List<? extends BaseValueProperty<?>> baseProperties =
                (List<? extends BaseValueProperty<?>>) objectProperty.getProperties();

            List<ModifiableValueProperty<?, ?>> properties = new ArrayList<>();

            for (BaseValueProperty<?> baseProperty : baseProperties) {
                ModifiableValueProperty<?, ?> property = toComponentProperty(baseProperty);

                properties.add(property);
            }

            return properties;
        };
    }

    @SuppressWarnings("unchecked")
    private static ModifiableValueProperty<?, ?> toComponentProperty(BaseValueProperty<?> baseProperty) {
        String name = baseProperty.getName();

        ModifiableValueProperty<?, ?> property;

        if (baseProperty instanceof BaseProperty.BaseArrayProperty<?> arrayProperty) {
            ComponentDsl.ModifiableArrayProperty newArrayProperty = ComponentDsl.array(name);

            List<? extends BaseProperty> items = arrayProperty.getItems();

            if (!items.isEmpty()) {
                List<ModifiableValueProperty<?, ?>> itemProperties =
                    ((List<BaseValueProperty<?>>) items).stream()
                        .<ModifiableValueProperty<?, ?>>map(WorkflowCallWorkflowTool::toComponentProperty)
                        .toList();

                newArrayProperty.items(itemProperties);
            }

            property = newArrayProperty;
        } else if (baseProperty instanceof BaseProperty.BaseBooleanProperty) {
            property = ComponentDsl.bool(name);
        } else if (baseProperty instanceof BaseProperty.BaseDateProperty) {
            property = ComponentDsl.date(name);
        } else if (baseProperty instanceof BaseProperty.BaseDateTimeProperty) {
            property = ComponentDsl.dateTime(name);
        } else if (baseProperty instanceof BaseProperty.BaseIntegerProperty) {
            property = ComponentDsl.integer(name);
        } else if (baseProperty instanceof BaseProperty.BaseNumberProperty) {
            property = ComponentDsl.number(name);
        } else if (baseProperty instanceof BaseProperty.BaseObjectProperty<?> objectProperty) {
            ComponentDsl.ModifiableObjectProperty newObjectProperty = ComponentDsl.object(name);

            List<? extends BaseProperty> childProperties = objectProperty.getProperties();

            if (!childProperties.isEmpty()) {
                List<ModifiableValueProperty<?, ?>> childComponentProperties =
                    ((List<BaseValueProperty<?>>) childProperties).stream()
                        .<ModifiableValueProperty<?, ?>>map(WorkflowCallWorkflowTool::toComponentProperty)
                        .toList();

                newObjectProperty.properties(childComponentProperties);
            }

            property = newObjectProperty;
        } else {
            property = string(name);
        }

        baseProperty.getDescription()
            .ifPresent(property::description);

        property.required(baseProperty.getRequired());

        return property;
    }
}

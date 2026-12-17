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

package com.bytechef.automation.ai.mcp.web.graphql;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.automation.ai.mcp.domain.McpProjectWorkflow;
import com.bytechef.automation.ai.mcp.facade.McpProjectWorkflowAccessFacade;
import com.bytechef.automation.ai.mcp.facade.McpProjectWorkflowFacade;
import com.bytechef.automation.ai.mcp.util.McpWorkflowUtils;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.definition.BaseProperty.BaseValueProperty;
import com.bytechef.platform.ai.tool.util.ToolPropertyUtils;
import com.bytechef.platform.component.constant.WorkflowConstants;
import com.bytechef.platform.component.definition.PropertyFactory;
import com.bytechef.platform.component.domain.Property;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.configuration.dto.WorkflowDTO;
import com.bytechef.platform.util.SchemaUtils;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

/**
 * GraphQL controller for managing {@link McpProjectWorkflow} entities.
 *
 * @author Ivica Cardic
 */
@Controller
@ConditionalOnCoordinator
public class McpProjectWorkflowGraphQlController {

    private final McpProjectWorkflowFacade mcpProjectWorkflowFacade;
    private final ProjectDeploymentWorkflowService projectDeploymentWorkflowService;
    private final WorkflowService workflowService;
    private final McpProjectWorkflowAccessFacade mcpProjectWorkflowAccessFacade;

    McpProjectWorkflowGraphQlController(
        McpProjectWorkflowFacade mcpProjectWorkflowFacade,
        ProjectDeploymentWorkflowService projectDeploymentWorkflowService,
        WorkflowService workflowService, McpProjectWorkflowAccessFacade mcpProjectWorkflowAccessFacade) {

        this.mcpProjectWorkflowFacade = mcpProjectWorkflowFacade;
        this.projectDeploymentWorkflowService = projectDeploymentWorkflowService;
        this.workflowService = workflowService;
        this.mcpProjectWorkflowAccessFacade = mcpProjectWorkflowAccessFacade;
    }

    @QueryMapping
    McpProjectWorkflow mcpProjectWorkflow(@Argument long id) {
        return mcpProjectWorkflowAccessFacade.fetchMcpProjectWorkflow(id)
            .orElse(null);
    }

    @QueryMapping
    public List<McpProjectWorkflow> mcpProjectWorkflowsByMcpProjectId(@Argument long mcpProjectId) {
        return mcpProjectWorkflowFacade.getMcpProjectMcpProjectWorkflows(mcpProjectId);
    }

    @QueryMapping
    public List<ProjectWorkflow> toolEligibleProjectVersionWorkflows(
        @Argument long projectId, @Argument int projectVersion) {

        return mcpProjectWorkflowFacade.getToolEligibleProjectVersionWorkflows(projectId, projectVersion);
    }

    @QueryMapping
    List<Property> toolEligibleWorkflowProperties(@Argument long projectId, @Argument String workflowId) {
        return getWorkflowToolProperties(mcpProjectWorkflowFacade.getToolEligibleWorkflow(projectId, workflowId));
    }

    @QueryMapping
    List<Property> mcpProjectWorkflowProperties(@Argument long mcpProjectWorkflowId) {
        McpProjectWorkflow mcpProjectWorkflow =
            mcpProjectWorkflowAccessFacade.fetchMcpProjectWorkflow(mcpProjectWorkflowId)
                .orElse(null);

        if (mcpProjectWorkflow == null) {
            return List.of();
        }

        ProjectDeploymentWorkflow projectDeploymentWorkflow =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflow(
                mcpProjectWorkflow.getProjectDeploymentWorkflowId());

        Workflow workflow = workflowService.getWorkflow(projectDeploymentWorkflow.getWorkflowId());

        return getWorkflowToolProperties(workflow);
    }

    @SuppressFBWarnings("BC_VACUOUS_INSTANCEOF")
    private List<Property> getWorkflowToolProperties(Workflow workflow) {
        WorkflowTrigger trigger = McpWorkflowUtils.getCallableTrigger(workflow);

        if (trigger == null) {
            return List.of();
        }

        List<Property> properties = new ArrayList<>();

        properties.add(ToolPropertyUtils.toolNameProperty("SEND_EMAIL"));

        properties.add(ToolPropertyUtils.toolDescriptionProperty("workflow"));

        String inputSchema = MapUtils.getString(trigger.getParameters(), WorkflowConstants.INPUT_SCHEMA);

        if (inputSchema == null || inputSchema.isEmpty()) {
            return properties;
        }

        BaseValueProperty<?> inputProperty = SchemaUtils.getJsonSchemaProperty(
            inputSchema, PropertyFactory.JSON_SCHEMA_PROPERTY_FACTORY);

        if (inputProperty == null) {
            return properties;
        }

        if (inputProperty instanceof com.bytechef.component.definition.Property.ObjectProperty objectProperty) {
            for (com.bytechef.component.definition.Property childProperty : objectProperty.getProperties()) {
                properties.add(Property.toProperty(childProperty));
            }

            return properties;
        }

        properties.add(Property.toProperty((com.bytechef.component.definition.Property) inputProperty));

        return properties;
    }

    @MutationMapping
    McpProjectWorkflow createMcpProjectWorkflow(@Argument("input") Map<String, Object> input) {
        Long mcpProjectId = Long.valueOf(String.valueOf(input.get("mcpProjectId")));
        Long projectDeploymentWorkflowId = Long.valueOf(String.valueOf(input.get("projectDeploymentWorkflowId")));

        return mcpProjectWorkflowFacade.createMcpProjectWorkflow(mcpProjectId, projectDeploymentWorkflowId);
    }

    @SuppressWarnings("unchecked")
    @MutationMapping
    McpProjectWorkflow updateMcpProjectWorkflow(@Argument("id") long id, @Argument("input") Map<String, Object> input) {
        Long mcpProjectId = null;

        if (input.containsKey("mcpProjectId")) {
            mcpProjectId = Long.valueOf(String.valueOf(input.get("mcpProjectId")));
        }

        Long projectDeploymentWorkflowId = null;

        if (input.containsKey("projectDeploymentWorkflowId")) {
            projectDeploymentWorkflowId = Long.valueOf(String.valueOf(input.get("projectDeploymentWorkflowId")));
        }

        McpProjectWorkflow mcpProjectWorkflow = mcpProjectWorkflowFacade.updateMcpProjectWorkflow(
            id, mcpProjectId, projectDeploymentWorkflowId);

        if (input.containsKey("parameters")) {
            Object parametersObject = input.get("parameters");

            if (parametersObject != null && !(parametersObject instanceof Map)) {
                Class<?> parametersClass = parametersObject.getClass();

                throw new IllegalArgumentException(
                    "Expected parameters to be a Map, but got: " + parametersClass.getName());
            }

            Map<String, ?> parameters = parametersObject != null ? (Map<String, ?>) parametersObject : Map.of();

            mcpProjectWorkflow = mcpProjectWorkflowAccessFacade.updateParameters(id, parameters);
        }

        if (input.get("enabled") instanceof Boolean enabled) {
            mcpProjectWorkflow = mcpProjectWorkflowFacade.updateMcpProjectWorkflowEnabled(id, enabled);
        }

        return mcpProjectWorkflow;
    }

    @MutationMapping
    boolean deleteMcpProjectWorkflow(@Argument("id") long id) {
        mcpProjectWorkflowFacade.deleteMcpProjectWorkflow(id);

        return true;
    }

    @SchemaMapping
    ProjectDeploymentWorkflow projectDeploymentWorkflow(McpProjectWorkflow mcpProjectWorkflow) {
        return projectDeploymentWorkflowService.getProjectDeploymentWorkflow(
            mcpProjectWorkflow.getProjectDeploymentWorkflowId());
    }

    @SchemaMapping
    WorkflowDTO workflow(McpProjectWorkflow mcpProjectWorkflow) {
        ProjectDeploymentWorkflow projectDeploymentWorkflow =
            projectDeploymentWorkflowService.getProjectDeploymentWorkflow(
                mcpProjectWorkflow.getProjectDeploymentWorkflowId());

        Workflow workflow = workflowService.getWorkflow(projectDeploymentWorkflow.getWorkflowId());

        return new WorkflowDTO(workflow, List.of(), List.of());
    }
}

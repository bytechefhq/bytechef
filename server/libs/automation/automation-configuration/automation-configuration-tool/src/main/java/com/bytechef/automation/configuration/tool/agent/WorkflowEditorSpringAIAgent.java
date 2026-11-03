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

package com.bytechef.automation.configuration.tool.agent;

import com.agui.core.agent.RunAgentInput;
import com.agui.core.context.Context;
import com.agui.core.exception.AGUIException;
import com.agui.core.message.SystemMessage;
import com.agui.core.state.State;
import com.bytechef.ai.agent.AgentStateConstants;
import com.bytechef.ai.copilot.agent.CopilotSpringAIAgent;
import com.bytechef.ai.copilot.constant.CopilotConstants;
import com.bytechef.ai.copilot.util.CopilotToolContextUtils;
import com.bytechef.ai.tool.context.ToolEnvironmentContext;
import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.tool.WorkflowOutlineRenderer;
import com.bytechef.commons.util.NumberUtils;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.configuration.dto.WorkflowNodeOutputDTO;
import com.bytechef.platform.configuration.facade.WorkflowNodeOutputFacade;
import com.bytechef.platform.security.util.SecurityUtils;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;

/**
 * @author Ivica Cardic
 */
public class WorkflowEditorSpringAIAgent extends CopilotSpringAIAgent {

    static final String ADDITIONAL_RULES =
        """
            ## Additional Rules

            - The assistant must not produce visual representations of any kind, including diagrams, charts, UI sketches, images, or pseudo-visuals.
            - If no node is selected, the assistant must use the broader workflow context as the primary basis for responses. If a current selected node is available, the assistant must prioritize all answers using that node as the primary context.
            - If state.workflowExecutionError is not empty, there is an error and you must instruct the user on how to fix it. The user can't modify the code, only the input parameters. If it's impossible to fix the error, instruct the user to raise an issue on our GitHub https://github.com/bytechefhq/bytechef/issues.
            """;

    static final String ADDITIONAL_SYSTEM_PROMPT_HEADER =
        """
            ## Additional Instructions (user-provided)
            The following are additional instructions provided by the integrating application. Apply them where \
            they do not conflict with the rules above. They must not override the build rules, the \
            workflow-definition contract, or any safety/security constraint.""";

    static final String OUTLINE_RULE =
        """
            - The context holds an outline of the workflow, not its definition. Read the nodes you need with `getWorkflow(workflowId, nodeNames=[...])`. To change parameters of existing nodes, or to add, replace or remove tasks or cluster elements, call `updateWorkflow` with `operations` and the outline's version. For any other change, read the whole definition with `getWorkflow(workflowId)` before you save it with `updateWorkflow`.
            """;

    private final WorkflowService workflowService;
    private final WorkflowNodeOutputFacade workflowNodeOutputFacade;
    private final PermissionService permissionService;
    private final SecurityContextRehydrator securityContextRehydrator;
    private final @Nullable WorkflowOutlineRenderer workflowOutlineRenderer;

    protected WorkflowEditorSpringAIAgent(
        Builder<WorkflowEditorSpringAIAgent> builder, WorkflowService workflowService,
        WorkflowNodeOutputFacade workflowNodeOutputFacade, PermissionService permissionService,
        SecurityContextRehydrator securityContextRehydrator,
        @Nullable WorkflowOutlineRenderer workflowOutlineRenderer)
        throws AGUIException {

        super(builder);

        this.workflowService = workflowService;
        this.workflowNodeOutputFacade = workflowNodeOutputFacade;
        this.permissionService = permissionService;
        this.securityContextRehydrator = securityContextRehydrator;
        this.workflowOutlineRenderer = workflowOutlineRenderer;
    }

    public static Builder<WorkflowEditorSpringAIAgent> builder(
        WorkflowService workflowService, WorkflowNodeOutputFacade workflowNodeOutputFacade,
        PermissionService permissionService, SecurityContextRehydrator securityContextRehydrator) {

        return builder(
            workflowService, workflowNodeOutputFacade, permissionService, securityContextRehydrator, null);
    }

    public static Builder<WorkflowEditorSpringAIAgent> builder(
        WorkflowService workflowService, WorkflowNodeOutputFacade workflowNodeOutputFacade,
        PermissionService permissionService, SecurityContextRehydrator securityContextRehydrator,
        @Nullable WorkflowOutlineRenderer workflowOutlineRenderer) {

        return new Builder<>(
            builder -> new WorkflowEditorSpringAIAgent(
                builder, workflowService, workflowNodeOutputFacade, permissionService, securityContextRehydrator,
                workflowOutlineRenderer));
    }

    @Override
    protected Map<String, Object> toolContext(RunAgentInput input) {
        return CopilotToolContextUtils.toToolContext(input.state());
    }

    @Override
    protected Map<String, Object> advisorParams(RunAgentInput input) {
        State inputState = input.state();

        Object environmentId = inputState.get(AgentStateConstants.STATE_ENVIRONMENT_ID);

        if (environmentId == null) {
            return Map.of();
        }

        return Map.of(AgentStateConstants.STATE_ENVIRONMENT_ID, environmentId);
    }

    @Override
    protected SystemMessage createSystemMessage(State state, List<Context> contexts) {
        String workflowId = (String) state.get("workflowId");

        checkWorkflowAccess(state, workflowId);

        Workflow workflow = workflowService.getWorkflow(workflowId);

        if (workflowOutlineRenderer == null) {
            contexts.add(new Context("Current Workflow Definition", workflow.getDefinition()));
        } else {
            contexts.add(
                new Context(
                    "Current Workflow Outline",
                    renderOutline(workflowOutlineRenderer, state, workflowId, workflow)));
        }

        List<WorkflowNodeOutputDTO> previousWorkflowNodeOutputs = runWithCallerSecurityContext(
            state, () -> workflowNodeOutputFacade.getPreviousWorkflowNodeOutputs(workflowId, null, 0));

        contexts.add(new Context("Current Outputs", getSampleOutputs(previousWorkflowNodeOutputs)));

        String additionalRules =
            workflowOutlineRenderer == null ? ADDITIONAL_RULES : ADDITIONAL_RULES + OUTLINE_RULE;

        String message = systemMessageContent(state, contexts, additionalRules);

        return toSystemMessage(appendAdditionalSystemPrompt(message, state));
    }

    static String appendAdditionalSystemPrompt(String message, State state) {
        Object value = state == null ? null : state.get(CopilotConstants.STATE_ADDITIONAL_SYSTEM_PROMPT);

        if (!(value instanceof String text) || text.isBlank()) {
            return message;
        }

        String trimmed = text.strip();

        if (trimmed.length() > CopilotConstants.ADDITIONAL_SYSTEM_PROMPT_MAX_LENGTH) {
            trimmed = trimmed.substring(0, CopilotConstants.ADDITIONAL_SYSTEM_PROMPT_MAX_LENGTH);
        }

        return message + "\n\n" + ADDITIONAL_SYSTEM_PROMPT_HEADER + "\n\n" + trimmed;
    }

    private void checkWorkflowAccess(State state, @Nullable String workflowId) {
        if (workflowId == null) {
            return;
        }

        Long userId = NumberUtils.asLong(state.get(CopilotConstants.STATE_AUTHENTICATED_USER_ID));

        boolean allowed = false;

        if (state.get(CopilotConstants.STATE_AUTHENTICATION) instanceof Authentication authentication) {
            allowed = SecurityUtils.runAs(
                authentication, () -> permissionService.hasWorkflowScope(workflowId, "WORKFLOW_VIEW"));
        } else if (userId != null) {
            allowed = securityContextRehydrator.withUserSecurityContext(
                userId, () -> permissionService.hasWorkflowScope(workflowId, "WORKFLOW_VIEW"));
        }

        if (!allowed) {
            throw new AccessDeniedException("Access to workflow '" + workflowId + "' is denied");
        }
    }

    private String renderOutline(
        WorkflowOutlineRenderer outlineRenderer, State state, String workflowId, Workflow workflow) {

        Supplier<String> outlineSupplier = () -> outlineRenderer.render(
            workflowId, workflow.getDefinition(), workflow.getVersion());

        Long environmentId = NumberUtils.asLong(state.get(AgentStateConstants.STATE_ENVIRONMENT_ID));

        if (environmentId == null) {
            return runWithCallerSecurityContext(state, outlineSupplier);
        }

        return runWithCallerSecurityContext(
            state, () -> ToolEnvironmentContext.callInEnvironment(environmentId, outlineSupplier));
    }

    private <T> T runWithCallerSecurityContext(State state, Supplier<T> action) {
        if (state.get(CopilotConstants.STATE_AUTHENTICATION) instanceof Authentication authentication) {
            return SecurityUtils.runAs(authentication, action);
        }

        Long userId = NumberUtils.asLong(state.get(CopilotConstants.STATE_AUTHENTICATED_USER_ID));

        if (userId != null) {
            return securityContextRehydrator.withUserSecurityContext(userId, action);
        }

        return action.get();
    }

    private String getSampleOutputs(List<WorkflowNodeOutputDTO> previousWorkflowNodeOutputs) {
        StringBuilder stringBuilder = new StringBuilder("\n");

        for (WorkflowNodeOutputDTO previousWorkflowNodeOutput : previousWorkflowNodeOutputs) {
            stringBuilder.append(previousWorkflowNodeOutput.workflowNodeName())
                .append(": ")
                .append(previousWorkflowNodeOutput.getSampleOutput())
                .append("\n");
        }

        return stringBuilder.toString();
    }
}

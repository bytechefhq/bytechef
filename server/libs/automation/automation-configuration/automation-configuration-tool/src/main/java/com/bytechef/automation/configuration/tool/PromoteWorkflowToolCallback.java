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

package com.bytechef.automation.configuration.tool;

import com.bytechef.ai.agent.tool.ToolErrors;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.AddedWorkflow;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.DeployedProject;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.DeployedWorkflow;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.ProjectDeploymentLineage;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.promotion.ProjectDeploymentDependencyPromoter;
import com.bytechef.automation.configuration.promotion.ProjectDeploymentDependencyPromoter.PromotedDependencies;
import com.bytechef.automation.configuration.tool.RollbackProjectDeploymentToolCallback.AddedWorkflowOutput;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.web.authentication.ApiKeyBoundPrincipal;
import com.fasterxml.jackson.annotation.JsonInclude;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.core.JacksonException;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("VA_FORMAT_STRING_USES_NEWLINE")
public class PromoteWorkflowToolCallback implements ToolCallback {

    static final String TOOL_NAME = "promoteWorkflow";

    private static final Logger log = LoggerFactory.getLogger(PromoteWorkflowToolCallback.class);

    private static final String SUPPORTED_ENVIRONMENTS = Arrays.stream(Environment.values())
        .map(Environment::name)
        .collect(Collectors.joining(", "));

    private static final String DESCRIPTION =
        """
            Promote a workflow to another environment. Use this when the user says "promote my customer-support
            workflow to production" or "deploy v3 of my workflow to staging." Pass projectId (numeric, from
            listWorkflows), projectVersion (a PUBLISHED version, not the current DRAFT), targetEnvironment (one of:
            %s), and optionally enable (default false). A project's deployments in different environments are linked
            by a shared identity. When the target environment already has the deployment linked to this project's
            deployments, it is upgraded to projectVersion: it keeps its id, its enabled state and its connections,
            and only workflows new in that version are added. Otherwise a new deployment is created and linked, every
            workflow and agent of the version added with the connections selected for the target environment in the
            current draft. When the project has deployments that are not linked to each other, the call fails with
            their ids; pass projectDeploymentId (any of them, in any environment) to choose which one to promote.
            Returns {projectDeploymentId, projectId, projectVersion, environment, upgraded, enabled, workflows,
            addedWorkflows, promotedDependencies, warnings}. workflows (on create) lists {workflow, enabled, missing}; addedWorkflows (on upgrade)
            lists {workflowId, workflow, enabled, missing, enableError}. One with a non-empty missing list is
            switched off and does not run. Tell the user what is missing and why. Once you have it, call
            getProjectDeployment for the ids and names, and updateProjectDeploymentWorkflow to set it and switch the
            workflow on. When no workflow is ready, a new deployment stays disabled even with enable=true. When
            enabling fails, the result has enableError: the deployment exists but is disabled, so do not promote
            again, solve the reason and call toggleProjectDeployment. The data tables and knowledge bases the version's
            workflows use are first created or updated in the target environment from the environment below it (rows and
            documents are not copied); the result lists them in promotedDependencies, and warnings says which ones could
            not be promoted. Tell the user about every warning."""
            .formatted(
                SUPPORTED_ENVIRONMENTS);

    private static final String INPUT_SCHEMA =
        """
            {
                "type": "object",
                "properties": {
                    "projectId": {"type": "integer", "description": "Numeric project id"},
                    "projectVersion": {"type": "integer", "description": "A PUBLISHED project version (not the current DRAFT)"},
                    "targetEnvironment": {"type": "string", "description": "Target environment: DEVELOPMENT, STAGING, or PRODUCTION"},
                    "enable": {"type": "boolean", "description": "Optional. When true, the deployment is toggled on after it is created or upgraded. Default: false."},
                    "projectDeploymentId": {"type": "integer", "description": "Optional. A deployment of this project, in any environment, whose linked deployment to promote. Needed only when the project has deployments that are not linked to each other."},
                    "name": {"type": "string", "description": "Optional name of a new deployment, by default the name of the project. Ignored on upgrade."},
                    "description": {"type": "string", "description": "Optional description of a new deployment. Ignored on upgrade."}
                },
                "required": ["projectId", "projectVersion", "targetEnvironment"]
            }""";

    private final @Nullable ProjectDeploymentDependencyPromoter projectDeploymentDependencyPromoter;
    private final ProjectDeploymentFacade projectDeploymentFacade;
    private final ProjectFacade projectFacade;

    public PromoteWorkflowToolCallback(ProjectDeploymentFacade projectDeploymentFacade, ProjectFacade projectFacade) {
        this(projectDeploymentFacade, projectFacade, null);
    }

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public PromoteWorkflowToolCallback(
        ProjectDeploymentFacade projectDeploymentFacade, ProjectFacade projectFacade,
        @Nullable ProjectDeploymentDependencyPromoter projectDeploymentDependencyPromoter) {

        this.projectDeploymentDependencyPromoter = projectDeploymentDependencyPromoter;
        this.projectDeploymentFacade = projectDeploymentFacade;
        this.projectFacade = projectFacade;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return ToolDefinition.builder()
            .name(TOOL_NAME)
            .description(DESCRIPTION)
            .inputSchema(INPUT_SCHEMA)
            .build();
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, @Nullable ToolContext toolContext) {
        try {
            PromoteWorkflowInput input = JsonUtils.read(toolInput, PromoteWorkflowInput.class);

            if (input.projectId() == null || input.projectId()
                .isBlank()) {
                return toolError("projectId is required");
            }

            if (input.projectVersion() == null) {
                return toolError("projectVersion is required");
            }

            if (input.targetEnvironment() == null || input.targetEnvironment()
                .isBlank()) {
                return toolError("targetEnvironment is required (one of: " + SUPPORTED_ENVIRONMENTS + ")");
            }

            long projectId;

            try {
                projectId = Long.parseLong(input.projectId());
            } catch (NumberFormatException exception) {
                return toolError("Invalid projectId — must be a numeric id");
            }

            Environment targetEnvironment;

            try {
                targetEnvironment = Environment.valueOf(input.targetEnvironment()
                    .toUpperCase());
            } catch (IllegalArgumentException exception) {
                return toolError(
                    "Unknown targetEnvironment '" + input.targetEnvironment() + "'. Supported: "
                        + SUPPORTED_ENVIRONMENTS);
            }

            Environment apiKeyEnvironment = ApiKeyBoundPrincipal.fetchCurrentEnvironment()
                .orElse(null);

            if (apiKeyEnvironment != null && targetEnvironment != apiKeyEnvironment) {
                return toolError(
                    "Environment " + targetEnvironment + " is not the environment " + apiKeyEnvironment +
                        " this API key belongs to.");
            }

            String workspaceError = ProjectDeploymentWorkspaceGuard.findProjectWorkspaceError(
                projectFacade, toolContext, projectId);

            if (workspaceError != null) {
                return toolError(workspaceError);
            }

            Long projectDeploymentId = null;

            if (input.projectDeploymentId() != null) {
                try {
                    projectDeploymentId = Long.parseLong(input.projectDeploymentId());
                } catch (NumberFormatException exception) {
                    return toolError("Invalid projectDeploymentId — must be a numeric id");
                }
            }

            ProjectDeploymentLineage projectDeploymentLineage = projectDeploymentFacade
                .resolveProjectDeploymentLineage(projectId, projectDeploymentId, targetEnvironment);

            Long targetProjectDeploymentId = projectDeploymentLineage.targetProjectDeploymentId();

            Optional<String> approvalLockReasonOptional = Optional.empty();

            if (targetProjectDeploymentId != null) {
                approvalLockReasonOptional = projectDeploymentFacade.fetchAgentApprovalLockReason(
                    projectId, targetProjectDeploymentId.longValue(), input.projectVersion());
            }

            if (approvalLockReasonOptional.isEmpty() &&
                startsNewVersion(targetProjectDeploymentId, Boolean.TRUE.equals(input.enable()))) {

                approvalLockReasonOptional = projectDeploymentFacade.fetchAgentApprovalLockReason(
                    projectId, targetEnvironment, input.projectVersion());
            }

            if (approvalLockReasonOptional.isPresent()) {
                return toolError(approvalLockReasonOptional.get());
            }

            PromotedDependencies promotedDependencies;

            try {
                promotedDependencies = promoteDependencies(projectId, input.projectVersion(), targetEnvironment);
            } catch (AccessDeniedException accessDeniedException) {
                return toolError(
                    "You cannot promote the data tables or knowledge bases this version uses to " +
                        targetEnvironment + "; nothing was promoted.");
            }

            if (targetProjectDeploymentId != null) {
                return upgrade(targetProjectDeploymentId, projectId, input, targetEnvironment, promotedDependencies);
            }

            DeployedProject deployedProject = projectDeploymentFacade.deployProject(
                projectId, input.projectVersion(), targetEnvironment, input.name(), input.description(),
                projectDeploymentLineage.uuid());

            long deployedProjectDeploymentId = deployedProject.projectDeploymentId();
            List<DeployedWorkflow> deployedWorkflows = deployedProject.workflows();

            boolean enable = Boolean.TRUE.equals(input.enable()) && deployedWorkflows.stream()
                .anyMatch(DeployedWorkflow::enabled);
            String enableError =
                enable ? enableProjectDeployment(deployedProjectDeploymentId, input.projectVersion()) : null;

            return writeResult(
                new PromoteWorkflowOutput(
                    deployedProjectDeploymentId, projectId, input.projectVersion(), targetEnvironment.name(), false,
                    enable && enableError == null, enableError, deployedWorkflows, List.of(),
                    promotedDependencies.promotedDependencies(), promotedDependencies.warnings()));
        } catch (JacksonException exception) {
            return ToolErrors.invalidInput(exception);
        } catch (IllegalArgumentException | com.bytechef.exception.ConfigurationException exception) {
            return toolError(exception.getMessage());
        } catch (RuntimeException exception) {
            return ToolErrors.runtimeFailure(PromoteWorkflowToolCallback.class, TOOL_NAME, exception);
        }
    }

    private boolean startsNewVersion(@Nullable Long targetProjectDeploymentId, boolean enable) {
        if (targetProjectDeploymentId == null) {
            return true;
        }

        if (!enable) {
            return false;
        }

        ProjectDeploymentDTO projectDeployment = projectDeploymentFacade.getProjectDeployment(
            targetProjectDeploymentId);

        return !projectDeployment.enabled();
    }

    private PromotedDependencies promoteDependencies(
        long projectId, int projectVersion, Environment targetEnvironment) {

        if (projectDeploymentDependencyPromoter == null) {
            return PromotedDependencies.NONE;
        }

        return projectDeploymentDependencyPromoter.promoteDependencies(projectId, projectVersion, targetEnvironment);
    }

    private String upgrade(
        long projectDeploymentId, long projectId, PromoteWorkflowInput input, Environment targetEnvironment,
        PromotedDependencies promotedDependencies) {

        ProjectDeploymentDTO projectDeployment = projectDeploymentFacade.getProjectDeployment(projectDeploymentId);

        List<AddedWorkflowOutput> addedWorkflowOutputs = List.of();

        if (projectDeployment.projectVersion() != input.projectVersion()) {
            List<AddedWorkflow> addedWorkflows = projectDeploymentFacade.changeProjectDeploymentVersion(
                projectDeploymentId, input.projectVersion());

            addedWorkflowOutputs = addedWorkflows.stream()
                .map(addedWorkflow -> AddedWorkflowOutputs.enable(
                    projectDeploymentFacade::enableProjectDeploymentWorkflow, projectDeploymentId,
                    input.projectVersion(), addedWorkflow))
                .toList();
        }

        boolean enabled = projectDeployment.enabled();
        String enableError = null;

        if (!enabled && Boolean.TRUE.equals(input.enable())) {
            enableError = enableProjectDeployment(projectDeploymentId, input.projectVersion());
            enabled = enableError == null;
        }

        return writeResult(
            new PromoteWorkflowOutput(
                projectDeploymentId, projectId, input.projectVersion(), targetEnvironment.name(), true, enabled,
                enableError, List.of(), addedWorkflowOutputs, promotedDependencies.promotedDependencies(),
                promotedDependencies.warnings()));
    }

    private @Nullable String enableProjectDeployment(long projectDeploymentId, int projectVersion) {
        try {
            projectDeploymentFacade.enableProjectDeployment(projectDeploymentId, projectVersion);

            return null;
        } catch (RuntimeException exception) {
            log.warn("Unable to enable project deployment id={}", projectDeploymentId, exception);

            return EnableFailures.getReason(exception);
        }
    }

    private String toolError(String message) {
        return ToolErrors.toolError(message);
    }

    public record PromoteWorkflowInput(
        String projectId, Integer projectVersion, String targetEnvironment, @Nullable Boolean enable,
        @Nullable String projectDeploymentId, @Nullable String name, @Nullable String description) {
    }

    public record PromoteWorkflowOutput(
        long projectDeploymentId, long projectId, int projectVersion, String environment, boolean upgraded,
        boolean enabled, @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable String enableError,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) List<DeployedWorkflow> workflows,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) List<AddedWorkflowOutput> addedWorkflows,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> promotedDependencies,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> warnings) {

        public PromoteWorkflowOutput {
            workflows = List.copyOf(workflows);
            addedWorkflows = List.copyOf(addedWorkflows);
            promotedDependencies = List.copyOf(promotedDependencies);
            warnings = List.copyOf(warnings);
        }
    }

    private static String writeResult(Object result) {
        try {
            return JsonUtils.write(result);
        } catch (JacksonException exception) {
            return ToolErrors.runtimeFailure(PromoteWorkflowToolCallback.class, TOOL_NAME, exception);
        }
    }
}

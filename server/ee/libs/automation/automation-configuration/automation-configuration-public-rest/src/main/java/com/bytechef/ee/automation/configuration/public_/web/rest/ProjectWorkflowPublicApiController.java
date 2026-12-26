/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.public_.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.dto.ProjectPublishResultDTO;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.dto.WorkflowApplyResultDTO;
import com.bytechef.automation.configuration.exception.WorkflowApplyException;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.listener.ProjectPublishOptions;
import com.bytechef.automation.configuration.workflow.WorkflowKind;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.configuration.public_.web.rest.converter.CaseInsensitiveEnumPropertyEditorSupport;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.ApplyProjectWorkflowDefinitionRequestModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.ApplyProjectWorkflowDefinitionResponseModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.CreateProjectRequestModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.CreateProjectResponseModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.CreateProjectWorkflowRequestModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.EnvironmentModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.ProjectWorkflowDefinitionModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.ProjectWorkflowSummaryModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.ProjectWorkflowVersionModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.PublishProjectRequestModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.PublishProjectResponseModel;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.WorkflowKindModel;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@RestController("com.bytechef.ee.automation.configuration.public_.web.rest.ProjectWorkflowPublicApiController")
@RequestMapping("${openapi.openAPIDefinition.base-path.automation:}/v1")
@ConditionalOnCoordinator
@ConditionalOnEEVersion
public class ProjectWorkflowPublicApiController implements ProjectWorkflowApi {

    private final EnvironmentService environmentService;
    private final ProjectFacade projectFacade;
    private final ProjectWorkflowFacade projectWorkflowFacade;

    @SuppressFBWarnings("EI")
    public ProjectWorkflowPublicApiController(
        EnvironmentService environmentService, ProjectFacade projectFacade,
        ProjectWorkflowFacade projectWorkflowFacade) {

        this.environmentService = environmentService;
        this.projectFacade = projectFacade;
        this.projectWorkflowFacade = projectWorkflowFacade;
    }

    @Override
    public ResponseEntity<ApplyProjectWorkflowDefinitionResponseModel> applyProjectWorkflowDefinition(
        Long projectId, String workflowUuid,
        ApplyProjectWorkflowDefinitionRequestModel applyProjectWorkflowDefinitionRequestModel,
        EnvironmentModel xEnvironment) {

        ProjectWorkflowDTO draftProjectWorkflowDTO = getDraftProjectWorkflow(projectId, workflowUuid);

        checkExpectedWorkflowId(
            projectId, workflowUuid, draftProjectWorkflowDTO,
            applyProjectWorkflowDefinitionRequestModel.getExpectedWorkflowId());

        Environment environment = getEnvironment(xEnvironment);

        WorkflowApplyResultDTO workflowApplyResultDTO = projectWorkflowFacade.applyWorkflow(
            draftProjectWorkflowDTO.getId(),
            Validate.notNull(applyProjectWorkflowDefinitionRequestModel.getDefinition(), "definition"),
            Validate.notNull(applyProjectWorkflowDefinitionRequestModel.getVersion(), "version"),
            toWorkflowKind(applyProjectWorkflowDefinitionRequestModel.getKind()), environment.ordinal(), null);

        ProjectWorkflowDTO appliedProjectWorkflowDTO = workflowApplyResultDTO.projectWorkflow();

        return ResponseEntity.ok(
            new ApplyProjectWorkflowDefinitionResponseModel()
                .version(appliedProjectWorkflowDTO.getVersion())
                .warnings(workflowApplyResultDTO.warnings())
                .workflowId(appliedProjectWorkflowDTO.getId())
                .workflowUuid(workflowUuid));
    }

    @Override
    public ResponseEntity<CreateProjectResponseModel> createProject(
        CreateProjectRequestModel createProjectRequestModel, EnvironmentModel xEnvironment) {

        long projectId = projectFacade.createProject(
            ProjectDTO.builder()
                .name(Validate.notBlank(createProjectRequestModel.getName(), "name"))
                .workspaceId(Validate.notNull(createProjectRequestModel.getWorkspaceId(), "workspaceId"))
                .build());

        return ResponseEntity.ok(new CreateProjectResponseModel().projectId(projectId));
    }

    @Override
    public ResponseEntity<ProjectWorkflowVersionModel> createProjectWorkflow(
        Long projectId, CreateProjectWorkflowRequestModel createProjectWorkflowRequestModel,
        EnvironmentModel xEnvironment) {

        Map<String, Object> definitionMap = new LinkedHashMap<>();

        definitionMap.put("label", Validate.notBlank(createProjectWorkflowRequestModel.getLabel(), "label"));
        definitionMap.put("tasks", List.of());

        ProjectWorkflow projectWorkflow = projectWorkflowFacade.addWorkflow(
            projectId, JsonUtils.write(definitionMap));

        ProjectWorkflowDTO projectWorkflowDTO = projectWorkflowFacade.getProjectWorkflow(
            projectWorkflow.getWorkflowId());

        return ResponseEntity.ok(
            new ProjectWorkflowVersionModel()
                .version(projectWorkflowDTO.getVersion())
                .workflowId(projectWorkflow.getWorkflowId())
                .workflowUuid(projectWorkflow.getUuidAsString()));
    }

    @Override
    public ResponseEntity<ProjectWorkflowDefinitionModel> getProjectWorkflow(
        Long projectId, String workflowUuid, EnvironmentModel xEnvironment) {

        ProjectWorkflowDTO draftProjectWorkflowDTO = getDraftProjectWorkflow(projectId, workflowUuid);

        return ResponseEntity.ok(
            new ProjectWorkflowDefinitionModel()
                .definition(draftProjectWorkflowDTO.getDefinition())
                .version(draftProjectWorkflowDTO.getVersion())
                .workflowId(draftProjectWorkflowDTO.getId())
                .workflowUuid(draftProjectWorkflowDTO.getWorkflowUuid()));
    }

    @Override
    public ResponseEntity<List<ProjectWorkflowSummaryModel>> getProjectWorkflows(
        Long projectId, EnvironmentModel xEnvironment) {

        List<ProjectWorkflowSummaryModel> projectWorkflowSummaryModels = projectWorkflowFacade
            .getProjectWorkflows(projectId)
            .stream()
            .map(projectWorkflowDTO -> new ProjectWorkflowSummaryModel()
                .label(projectWorkflowDTO.getLabel())
                .version(projectWorkflowDTO.getVersion())
                .workflowId(projectWorkflowDTO.getId())
                .workflowUuid(projectWorkflowDTO.getWorkflowUuid()))
            .toList();

        return ResponseEntity.ok(projectWorkflowSummaryModels);
    }

    @Override
    public ResponseEntity<PublishProjectResponseModel> publishProject(
        Long projectId, EnvironmentModel xEnvironment, PublishProjectRequestModel publishProjectRequestModel) {

        PublishProjectRequestModel requestModel = publishProjectRequestModel == null
            ? new PublishProjectRequestModel() : publishProjectRequestModel;

        ProjectPublishResultDTO projectPublishResultDTO = projectFacade.publishProjectWithDraftWorkflows(
            projectId, requestModel.getDescription(), false,
            ProjectPublishOptions.of(requestModel.getAcknowledgedContentKeys()));

        List<ProjectWorkflowVersionModel> projectWorkflowVersionModels = projectPublishResultDTO.draftWorkflows()
            .stream()
            .map(draftWorkflow -> new ProjectWorkflowVersionModel()
                .version(draftWorkflow.version())
                .workflowId(draftWorkflow.workflowId())
                .workflowUuid(draftWorkflow.workflowUuid()))
            .toList();

        return ResponseEntity.ok(
            new PublishProjectResponseModel()
                .projectVersion(projectPublishResultDTO.draftProjectVersion() - 1)
                .workflows(projectWorkflowVersionModels));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ProblemDetail> handleResponseStatusException(
        ResponseStatusException responseStatusException) {

        return ResponseEntity.status(responseStatusException.getStatusCode())
            .contentType(MediaType.APPLICATION_PROBLEM_JSON)
            .body(responseStatusException.getBody());
    }

    @ExceptionHandler(WorkflowApplyException.class)
    public ResponseEntity<ProblemDetail> handleWorkflowApplyException(WorkflowApplyException workflowApplyException) {
        WorkflowApplyException.Reason reason = workflowApplyException.reason();

        HttpStatus httpStatus = switch (reason) {
            case NOT_DRAFT, VERSION_CONFLICT -> HttpStatus.CONFLICT;
            case DISALLOWED_COMPONENTS, KIND, VALIDATION -> HttpStatus.UNPROCESSABLE_CONTENT;
        };

        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
            httpStatus, workflowApplyException.getMessage());

        problemDetail.setProperty("problems", workflowApplyException.problems());
        problemDetail.setProperty("reason", reason.name());

        return ResponseEntity.status(httpStatus)
            .contentType(MediaType.APPLICATION_PROBLEM_JSON)
            .body(problemDetail);
    }

    @InitBinder
    public void initBinder(WebDataBinder dataBinder) {
        dataBinder.registerCustomEditor(EnvironmentModel.class, new CaseInsensitiveEnumPropertyEditorSupport());
    }

    private static void checkExpectedWorkflowId(
        long projectId, String workflowUuid, ProjectWorkflowDTO draftProjectWorkflowDTO,
        @Nullable String expectedWorkflowId) {

        String draftWorkflowId = draftProjectWorkflowDTO.getId();

        if (expectedWorkflowId == null || Objects.equals(expectedWorkflowId, draftWorkflowId)) {
            return;
        }

        String message = ("Project %d was published since workflow %s was read: its DRAFT is now workflow %s, not " +
            "%s, so nothing was saved.").formatted(projectId, workflowUuid, draftWorkflowId, expectedWorkflowId);

        ResponseStatusException responseStatusException = new ResponseStatusException(HttpStatus.CONFLICT, message);

        ProblemDetail problemDetail = responseStatusException.getBody();

        problemDetail.setProperty("problems", List.of());
        problemDetail.setProperty("reason", WorkflowApplyException.Reason.VERSION_CONFLICT.name());
        problemDetail.setProperty("workflowId", draftWorkflowId);

        throw responseStatusException;
    }

    private ProjectWorkflowDTO getDraftProjectWorkflow(long projectId, String workflowUuid) {
        return projectWorkflowFacade.getProjectWorkflows(projectId)
            .stream()
            .filter(projectWorkflowDTO -> Objects.equals(projectWorkflowDTO.getWorkflowUuid(), workflowUuid))
            .findFirst()
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Project %d has no DRAFT workflow with uuid %s".formatted(projectId, workflowUuid)));
    }

    private Environment getEnvironment(@Nullable EnvironmentModel xEnvironment) {
        return environmentService.getEnvironment(xEnvironment == null ? null : xEnvironment.name());
    }

    private static @Nullable WorkflowKind toWorkflowKind(@Nullable WorkflowKindModel workflowKindModel) {
        return workflowKindModel == null ? null : WorkflowKind.valueOf(workflowKindModel.name());
    }
}

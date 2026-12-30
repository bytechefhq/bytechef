/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.mock;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.DeployedProject;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacadeImpl;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppBuilderPlan;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Source;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.State;
import com.bytechef.ee.automation.app.dto.AppPublishReviewDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedAgent;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedColumn;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedWorkflow;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.needs.AppServerSetValueType;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds;
import com.bytechef.ee.automation.app.service.AppBuilderPlanService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.base64.service.Base64FileStorageService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.repository.DataTableFileColumnRepository;
import com.bytechef.platform.data.table.configuration.repository.DataTableFileRepository;
import com.bytechef.platform.data.table.configuration.repository.DataTableLinkColumnRepository;
import com.bytechef.platform.data.table.configuration.repository.DataTableRepository;
import com.bytechef.platform.data.table.configuration.repository.DataTableWebhookRepository;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.configuration.service.DataTableServiceImpl;
import com.bytechef.platform.data.table.configuration.service.DataTableTagService;
import com.bytechef.platform.data.table.configuration.service.DataTableWebhookService;
import com.bytechef.platform.data.table.configuration.service.DataTableWebhookServiceImpl;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.execution.facade.DataTableRowFacade;
import com.bytechef.platform.data.table.execution.facade.DataTableRowFacadeImpl;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.data.table.execution.service.DataTableRowServiceImpl;
import com.bytechef.platform.data.table.execution.service.DataTableStorageService;
import com.bytechef.platform.data.table.execution.service.DataTableStorageServiceImpl;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacadeImpl;
import com.bytechef.platform.data.table.file.service.DataTableFileService;
import com.bytechef.platform.data.table.file.service.DataTableFileServiceImpl;
import com.bytechef.platform.data.table.file.storage.DataTableFileStorageImpl;
import com.bytechef.platform.external.invocation.ExternalInvocationRecorder;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.platform.tag.service.TagService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.tika.Tika;
import org.apache.tika.mime.MimeTypes;
import org.apache.tika.parser.EmptyParser;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
abstract class AbstractByteChefAppIntTest extends AbstractAppProjectIntTest {

    static final String APP_NAME = "Equipment \"requests\"";
    static final String CLOSED_OUTPUT_SCHEMA = """
        {"type": "object", "properties": {"requestId": {"type": "string"}}}""";
    static final long DEVELOPMENT = Environment.DEVELOPMENT.ordinal();
    static final Set<AppDataTableOperation> READ = Set.of(AppDataTableOperation.READ);
    static final Set<AppDataTableOperation> READ_AND_CREATE = Set.of(
        AppDataTableOperation.READ, AppDataTableOperation.CREATE);

    @MockitoSpyBean
    AppBuilderPlanService appBuilderPlanService;

    @Autowired
    AppNeedFillings appNeedFillings;

    @Autowired
    AppPreviewFacade appPreviewFacade;

    @Autowired
    ByteChefAppBuilderFacade byteChefAppBuilderFacade;

    @Autowired
    ProjectDeploymentFacade projectDeploymentFacade;

    @MockitoSpyBean
    ProjectOwnershipService projectOwnershipService;

    void assertDeployRefused(long appId, Map<String, String> workflowUuids, String... messageParts) {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.getState(appId);

        ConfigurationException configurationException = catchThrowableOfType(
            ConfigurationException.class, () -> byteChefAppBuilderFacade.deployWorkflows(appId, workflowUuids));

        assertThat(configurationException.getErrorKey()).isEqualTo(AppErrorType.APP_PLAN_INVALID.getErrorKey());
        assertThat(configurationException.getMessage()).contains(messageParts);
        assertThat(byteChefAppBuilderFacade.getState(appId)).isEqualTo(state);
        assertThat(getPublishedVersionCount(state.projectId())).isEqualTo(
            getAppBuilderPlan(appId).isPlanDeploymentDone() ? 1 : 0);
    }

    void assertOpenPlanSteps(long appId, boolean planPublishOpen, boolean planDeploymentOpen) {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.getState(appId);

        assertThat(state.planPublishOpen()).isEqualTo(planPublishOpen);
        assertThat(state.planDeploymentOpen()).isEqualTo(planDeploymentOpen);
        assertOpenPlanSteps(reviewChangedPlan(appId, state.plan()), planPublishOpen, planDeploymentOpen);
    }

    static void assertOpenPlanSteps(
        ByteChefAppPlanReviewDTO review, boolean planPublishOpen, boolean planDeploymentOpen) {

        assertThat(review.planPublishOpen()).isEqualTo(planPublishOpen);
        assertThat(review.planDeploymentOpen()).isEqualTo(planDeploymentOpen);
    }

    void assertProblem(ByteChefAppPlanDTO plan, String... problemParts) {
        assertThat(getProblem(plan)).contains(problemParts);
    }

    void assertUnchangedPlanChangesNothing(long appId) {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.getState(appId);
        App app = appService.getApp(appId);
        ConfirmedNeeds confirmedNeeds = appNeedFillings.getConfirmedNeeds(state.previewInstanceId());
        AppInstance preview = getPreview(appId);
        long dataTableCount = getCount("data_table");
        Set<String> knownWorkflowUuids = getKnownWorkflowUuids(state);
        List<AppPublishReviewDTO> publishReviews = appPublishReviewFacade.review(state.projectId());

        ByteChefAppPlanDTO plan = JsonUtils.read(JsonUtils.write(state.plan()), ByteChefAppPlanDTO.class);

        ByteChefAppPlanReviewDTO review = reviewChangedPlan(appId, plan);

        assertThat(review.problems()).isEmpty();
        assertThat(review.changes()).isEmpty();
        assertThat(updatePlan(appId, plan)).isEqualTo(state);

        ByteChefAppBuilderStateDTO unchangedState = byteChefAppBuilderFacade.getState(appId);

        assertThat(unchangedState).isEqualTo(state);

        App unchangedApp = appService.getApp(appId);

        assertThat(AppNeedRules.hashWithSchemas(unchangedApp.getAcceptedNeeds()))
            .isEqualTo(AppNeedRules.hashWithSchemas(app.getAcceptedNeeds()));
        assertThat(unchangedApp.getAcceptedNeeds()).isEqualTo(app.getAcceptedNeeds());
        assertThat(unchangedApp.areNeedsAccepted()).isTrue();
        assertThat(unchangedApp.getName()).isEqualTo(app.getName());
        assertThat(unchangedApp.getDescription()).isEqualTo(app.getDescription());
        assertThat(unchangedApp.getAcceptedSourceHash()).isEqualTo(app.getAcceptedSourceHash());
        assertThat(appNeedFillings.getConfirmedNeeds(state.previewInstanceId())).isEqualTo(confirmedNeeds);
        assertThat(getPreview(appId).getWorkflowProjectDeploymentId())
            .isEqualTo(preview.getWorkflowProjectDeploymentId());
        assertThat(getCount("data_table")).isEqualTo(dataTableCount);
        assertThat(getKnownWorkflowUuids(unchangedState)).isEqualTo(knownWorkflowUuids);
        assertThat(appPublishReviewFacade.review(state.projectId())).isEqualTo(publishReviews);
    }

    ByteChefAppBuilderStateDTO createAppWithNewWorkflow() {
        return byteChefAppBuilderFacade.createApp(
            workspaceId, newPlan(null, List.of(), List.of(newWorkflow("approve"))));
    }

    long deployProject(long deployedProjectId) {
        return deployVersion(deployedProjectId, projectFacade.publishProject(deployedProjectId, null, false) - 1);
    }

    long deployVersion(long deployedProjectId, int projectVersion) {
        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            deployedProjectId, projectVersion, Environment.DEVELOPMENT, "Development", null);

        long projectDeploymentId = deployedProject.projectDeploymentId();

        jdbcTemplate.update("UPDATE project_deployment SET enabled = TRUE WHERE id = ?", projectDeploymentId);
        jdbcTemplate.update(
            "UPDATE project_deployment_workflow SET enabled = TRUE WHERE project_deployment_id = ?",
            projectDeploymentId);

        return projectDeploymentId;
    }

    void fillNeeds(long appId, AppNeeds needs, AppNeedChoices choices) {
        appDraftFacade.updateNeeds(appId, needs);
        appPreviewFacade.getPreview(appId);

        AppInstance preview = getPreview(appId);

        appPreviewFacade.setChoices(appId, choices, preview.getWorkflowProjectDeploymentId());
    }

    AppBuilderPlan getAppBuilderPlan(long appId) {
        Optional<AppBuilderPlan> appBuilderPlan = appBuilderPlanService.fetchAppBuilderPlan(appId);

        return appBuilderPlan.orElseThrow();
    }

    @SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
    long getCount(String tableName) {
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + tableName, Long.class);

        return count == null ? 0 : count;
    }

    Set<String> getKnownWorkflowUuids(ByteChefAppBuilderStateDTO state) {
        Optional<AppBuilderPlan> appBuilderPlan = appBuilderPlanService.fetchAppBuilderPlan(state.appId());

        if (appBuilderPlan.isPresent()) {
            return Set.copyOf(
                appBuilderPlan.get()
                    .getKnownWorkflowUuids());
        }

        return state.plan()
            .workflows()
            .stream()
            .filter(workflow -> workflow.projectDeploymentId() == null)
            .map(PlannedWorkflow::workflowUuid)
            .collect(Collectors.toSet());
    }

    AppInstance getPreview(long appId) {
        Optional<AppInstance> preview = appInstanceService.fetchPreview(appId);

        return preview.orElseThrow();
    }

    String getProblem(ByteChefAppPlanDTO plan) {
        ByteChefAppPlanReviewDTO review = byteChefAppBuilderFacade.reviewNewPlan(workspaceId, plan);

        List<String> problems = review.problems();

        assertThat(problems).hasSize(1);

        return problems.getFirst();
    }

    long getPublishedVersionCount(long publishedProjectId) {
        Project project = projectService.getProject(publishedProjectId);

        return project.getProjectVersions()
            .stream()
            .filter(projectVersion -> projectVersion.getStatus() == ProjectVersion.Status.PUBLISHED)
            .count();
    }

    void hideProject(long hiddenProjectId) {
        jdbcTemplate.update(
            "UPDATE project SET visibility = ?, created_by = 'owner' WHERE id = ?",
            ResourceVisibility.PRIVATE.ordinal(), hiddenProjectId);
    }

    ByteChefAppPlanReviewDTO reviewChangedPlan(long appId, ByteChefAppPlanDTO plan) {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.getState(appId);

        return byteChefAppBuilderFacade.reviewChangedPlan(workspaceId, appId, plan, state.planSha256());
    }

    ByteChefAppBuilderStateDTO updatePlan(long appId, ByteChefAppPlanDTO plan) {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.getState(appId);

        return byteChefAppBuilderFacade.updatePlan(appId, plan, state.planSha256());
    }

    static void runAsUser(String login, Runnable runnable) {
        SecurityContext previousSecurityContext = SecurityContextHolder.getContext();

        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(
            new UsernamePasswordAuthenticationToken(
                login, "n/a", List.of(new SimpleGrantedAuthority(AuthorityConstants.USER))));

        SecurityContextHolder.setContext(securityContext);

        try {
            runnable.run();
        } finally {
            SecurityContextHolder.setContext(previousSecurityContext);
        }
    }

    static ByteChefAppPlanDTO newPlan(
        @Nullable Long projectId, List<PlannedTable> tables, List<PlannedWorkflow> workflows) {

        return new ByteChefAppPlanDTO(
            APP_NAME, "Ask for equipment", projectId, List.of("My requests"), tables, workflows);
    }

    static PlannedWorkflow newWorkflow(String key) {
        return new PlannedWorkflow(key, "Approves a request and tells the requester", null, null);
    }

    record DeployedWorkflow(long projectId, long projectDeploymentId, String workflowUuid) {

        PlannedWorkflow toPlannedWorkflow(String key) {
            return new PlannedWorkflow(key, "Tells the warehouse", workflowUuid, projectDeploymentId);
        }
    }

    DeployedAgent deployAgent(String title) {
        long agentProjectId = createProject(title);
        String workflowUuid = addAgent(agentProjectId, title).getUuidAsString();

        return new DeployedAgent(agentProjectId, deployProject(agentProjectId), workflowUuid);
    }

    DeployedWorkflow deployCallableAgent() {
        long agentProjectId = createProject("Callable agents");
        ProjectWorkflow projectWorkflow = addCallableWorkflow(agentProjectId, "Notify", CLOSED_SCHEMA);

        jdbcTemplate.update(
            "UPDATE project_workflow SET type = ? WHERE id = ?", ProjectWorkflowType.AI_AGENT.ordinal(),
            projectWorkflow.getId());

        return new DeployedWorkflow(
            agentProjectId, deployProject(agentProjectId), projectWorkflow.getUuidAsString());
    }

    String getProjectName(long namedProjectId) {
        return projectService.getProject(namedProjectId)
            .getName();
    }

    static AppAgentAbilitiesDTO newAbilities(Source source) {
        return new AppAgentAbilitiesDTO(State.AVAILABLE, source, "Helper", true, false, false, true, List.of());
    }

    static ByteChefAppPlanDTO newAgentPlan(@Nullable Long projectId, PlannedAgent... agents) {
        return new ByteChefAppPlanDTO(
            APP_NAME, "Ask for equipment", projectId, List.of("My requests"), List.of(), List.of(), List.of(agents));
    }

    static ByteChefAppPlanDTO withAgents(ByteChefAppPlanDTO plan, PlannedAgent... agents) {
        return new ByteChefAppPlanDTO(
            plan.name(), plan.description(), plan.projectId(), plan.screens(), plan.tables(), plan.workflows(),
            List.of(agents));
    }

    DeployedAgent deployAgentOfAnotherWorkspace(String title) {
        long currentWorkspaceId = workspaceId;

        workspaceId = createWorkspace();

        try {
            return deployAgent(title);
        } finally {
            workspaceId = currentWorkspaceId;
        }
    }

    static PlannedTable newRequestsTable() {
        return new PlannedTable(
            "requests", null, "equipment_requests",
            List.of(
                new PlannedColumn("item", ColumnType.STRING), new PlannedColumn("reason", ColumnType.STRING),
                new PlannedColumn("status", ColumnType.STRING), new PlannedColumn("requester", ColumnType.STRING),
                new PlannedColumn("createdat", ColumnType.DATE_TIME)),
            null, READ_AND_CREATE, "requester", List.of("item", "reason"), newServerSetValues());
    }

    static Map<String, AppServerSetValue> newServerSetValues() {
        Map<String, AppServerSetValue> serverSetValues = new LinkedHashMap<>();

        serverSetValues.put("status", new AppServerSetValue(AppServerSetValueType.CONSTANT, "Waiting"));
        serverSetValues.put("createdat", new AppServerSetValue(AppServerSetValueType.NOW, null));

        return serverSetValues;
    }

    static PlannedTable newTable(
        @Nullable String key, @Nullable String newTableName, List<PlannedColumn> newColumns) {

        return new PlannedTable(key, null, newTableName, newColumns, null, READ, null, null, null);
    }

    static ByteChefAppPlanDTO withScreens(ByteChefAppPlanDTO plan, List<String> screens) {
        return new ByteChefAppPlanDTO(
            plan.name(), plan.description(), plan.projectId(), screens, plan.tables(), plan.workflows(),
            plan.agents());
    }

    static ByteChefAppPlanDTO withTables(ByteChefAppPlanDTO plan, List<PlannedTable> tables) {
        return new ByteChefAppPlanDTO(
            plan.name(), plan.description(), plan.projectId(), plan.screens(), tables, plan.workflows(),
            plan.agents());
    }

    record DeployedAgent(long projectId, long projectDeploymentId, String workflowUuid) {

        PlannedAgent toPlannedAgent(String key) {
            return new PlannedAgent(key, workflowUuid, projectDeploymentId);
        }
    }

    @Configuration
    @Import({
        AppFileBodyReader.class, AppFileUploadLimiter.class, AppTableExecutionFacadeImpl.class,
        AppTableSummaryPlaces.class
    })
    static class DataTableConfiguration {

        @Bean
        DataTableFileFacade dataTableFileFacade(DataTableFileService dataTableFileService) {
            return new DataTableFileFacadeImpl(
                dataTableFileService, new DataTableFileStorageImpl(new Base64FileStorageService()),
                new Tika(MimeTypes.getDefaultMimeTypes(), EmptyParser.INSTANCE));
        }

        @Bean
        DataTableFileService dataTableFileService(
            ApplicationEventPublisher applicationEventPublisher, ApplicationProperties applicationProperties,
            DataTableFileColumnRepository dataTableFileColumnRepository,
            DataTableFileRepository dataTableFileRepository, DataTableRepository dataTableRepository) {

            return new DataTableFileServiceImpl(
                applicationEventPublisher, applicationProperties, dataTableFileColumnRepository,
                dataTableFileRepository, dataTableRepository);
        }

        @Bean
        DataTableRowFacade dataTableRowFacade(
            DataTableRowService dataTableRowService, DataTableStorageService dataTableStorageService) {

            return new DataTableRowFacadeImpl(dataTableRowService, dataTableStorageService);
        }

        @Bean
        DataTableRowService dataTableRowService(
            ApplicationEventPublisher applicationEventPublisher,
            DataTableFileColumnRepository dataTableFileColumnRepository, DataTableFileService dataTableFileService,
            DataTableLinkColumnRepository dataTableLinkColumnRepository, DataTableRepository dataTableRepository,
            JdbcTemplate jdbcTemplate) {

            return new DataTableRowServiceImpl(
                applicationEventPublisher, dataTableFileColumnRepository, dataTableFileService,
                dataTableLinkColumnRepository, dataTableRepository, jdbcTemplate);
        }

        @Bean
        DataTableService dataTableService(
            DataTableFileColumnRepository dataTableFileColumnRepository, DataTableFileService dataTableFileService,
            DataTableLinkColumnRepository dataTableLinkColumnRepository, DataTableRepository dataTableRepository,
            JdbcTemplate jdbcTemplate) {

            return new DataTableServiceImpl(
                dataTableFileColumnRepository, dataTableFileService, dataTableLinkColumnRepository, dataTableRepository,
                jdbcTemplate);
        }

        @Bean
        DataTableStorageService dataTableStorageService(
            ApplicationProperties applicationProperties, JdbcTemplate jdbcTemplate,
            PlatformTransactionManager platformTransactionManager) {

            return new DataTableStorageServiceImpl(applicationProperties, jdbcTemplate, platformTransactionManager);
        }

        @Bean
        DataTableWebhookService dataTableWebhookService(
            DataTableRepository dataTableRepository, DataTableWebhookRepository dataTableWebhookRepository) {

            return new DataTableWebhookServiceImpl(dataTableRepository, dataTableWebhookRepository);
        }

        @Bean
        ExternalInvocationRecorder externalInvocationRecorder() {
            return mock(ExternalInvocationRecorder.class);
        }

        @Bean
        @Primary
        WorkspaceDataTableFacade storedWorkspaceDataTableFacade(
            DataTableRowService dataTableRowService, DataTableService dataTableService,
            DataTableStorageService dataTableStorageService, DataTableWebhookService dataTableWebhookService,
            TagService tagService) {

            return new WorkspaceDataTableFacadeImpl(
                mock(DataTableFileFacade.class), mock(DataTableFileService.class),
                new DataTableRowFacadeImpl(dataTableRowService, dataTableStorageService), dataTableRowService,
                dataTableService, dataTableStorageService, mock(DataTableTagService.class), dataTableWebhookService,
                tagService);
        }
    }
}

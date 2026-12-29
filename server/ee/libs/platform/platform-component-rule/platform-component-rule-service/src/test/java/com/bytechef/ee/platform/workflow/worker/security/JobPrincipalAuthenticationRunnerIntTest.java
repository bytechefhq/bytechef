/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.workflow.worker.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.repository.JobRepository;
import com.bytechef.atlas.execution.repository.TaskExecutionRepository;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.execution.service.TaskExecutionServiceImpl;
import com.bytechef.atlas.worker.exception.TaskExecutionException;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.repository.ProjectDeploymentRepository;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.ProjectWorkflowRepository;
import com.bytechef.automation.configuration.security.ProjectDeploymentJobPrincipalAuthenticationResolver;
import com.bytechef.automation.configuration.service.CurrentUserResolverImpl;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.task.domain.ApprovalTask;
import com.bytechef.automation.task.domain.ApprovalTaskStatusException;
import com.bytechef.automation.task.facade.ApprovalTaskFacade;
import com.bytechef.automation.task.facade.ApprovalTaskFacadeImpl;
import com.bytechef.automation.task.repository.ApprovalTaskRepository;
import com.bytechef.automation.task.security.ApprovalTaskJobResolver;
import com.bytechef.automation.task.security.ApprovalTaskRuleApprovalResolver;
import com.bytechef.automation.task.service.ApprovalTaskServiceImpl;
import com.bytechef.automation.workflow.execution.security.JobEnvironmentResolver;
import com.bytechef.automation.workflow.execution.security.JobOwnershipResolver;
import com.bytechef.automation.workflow.execution.security.JobVisibilityProvider;
import com.bytechef.cache.config.CacheConfiguration;
import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppRunMetadata;
import com.bytechef.ee.automation.app.security.AppUser;
import com.bytechef.ee.automation.configuration.domain.WorkspaceUser;
import com.bytechef.ee.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.ee.automation.configuration.security.scope.DeploymentPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.service.EmbeddedScopeCacheService;
import com.bytechef.ee.automation.configuration.service.PermissionScopeRegistry;
import com.bytechef.ee.automation.configuration.service.PermissionServiceImpl;
import com.bytechef.ee.automation.configuration.service.ResourceVisibilityResolverImpl;
import com.bytechef.ee.automation.configuration.service.WorkspaceScopeCache;
import com.bytechef.ee.platform.component.rule.config.ComponentRuleIntTestConfiguration;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RuleAction;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RulePhase;
import com.bytechef.ee.platform.component.rule.repository.ComponentRuleRepository;
import com.bytechef.ee.platform.resource.grant.service.ResourceGrantService;
import com.bytechef.platform.ai.constant.ToolSuspendConstants;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.Decision;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer.ToolCall;
import com.bytechef.platform.component.task.handler.ComponentTaskHandler;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.repository.AuthorityRepository;
import com.bytechef.platform.user.repository.PersistentTokenRepository;
import com.bytechef.platform.user.repository.UserRepository;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.AuthorityServiceImpl;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.user.service.UserServiceImpl;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.JobResumeOutcome;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import com.bytechef.platform.workflow.execution.repository.PrincipalJobRepository;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.platform.workflow.execution.service.PrincipalJobServiceImpl;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.platform.workflow.execution.token.ApprovalTokensImpl;
import com.bytechef.platform.workflow.worker.security.JobPrincipalAuthenticationRunner;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.service.TenantService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = {
        ComponentRuleIntTestConfiguration.class,
        JobPrincipalAuthenticationRunnerIntTest.RuleApprovalConfiguration.class
    },
    properties = "bytechef.edition=ee")
@Import({
    CacheConfiguration.class, PostgreSQLContainerConfiguration.class
})
class JobPrincipalAuthenticationRunnerIntTest {

    private static final String SIGNING_SECRET = "approval-token-secret-key-0001!!";
    private static final String WORKFLOW_ID = "workflow-an-app-starts";

    @Autowired
    private ApprovalTaskFacade approvalTaskFacade;

    @Autowired
    private ApprovalTaskRepository approvalTaskRepository;

    @Autowired
    private ComponentRuleEnforcer componentRuleEnforcer;

    @Autowired
    private ComponentRuleRepository componentRuleRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JobPrincipalAuthenticationRunner jobPrincipalAuthenticationRunner;

    @Autowired
    private JobRepository jobRepository;

    @Autowired
    private JobResumeFacade jobResumeFacade;

    @Autowired
    private PrincipalJobService principalJobService;

    @Autowired
    private ProjectDeploymentRepository projectDeploymentRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectWorkflowRepository projectWorkflowRepository;

    @Autowired
    private TaskExecutionRepository taskExecutionRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    @Autowired
    private WorkspaceUserRepository workspaceUserRepository;

    private long projectDeploymentId;
    private long workspaceId;

    @BeforeEach
    void beforeEach() {
        reset(jobResumeFacade);

        when(jobResumeFacade.resumeJob(anyString(), anyMap(), any(Responder.class))).thenReturn(JobResumeOutcome.OK);

        Workspace workspace = workspaceRepository.save(new Workspace("app run " + UUID.randomUUID()));

        workspaceId = workspace.getId();

        Project project = projectRepository.save(
            Project.builder()
                .name("app run " + UUID.randomUUID())
                .workspaceId(workspaceId)
                .build());

        projectWorkflowRepository.save(new ProjectWorkflow(project.getId(), 1, WORKFLOW_ID, UUID.randomUUID()));

        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnvironment(Environment.DEVELOPMENT);
        projectDeployment.setName(project.getName());
        projectDeployment.setProjectId(project.getId());
        projectDeployment.setProjectVersion(1);

        projectDeployment = projectDeploymentRepository.save(projectDeployment);

        projectDeploymentId = projectDeployment.getId();

        ComponentRule componentRule = new ComponentRule();

        componentRule.setComponentName("slack");
        componentRule.setCondition("true");
        componentRule.setEnabled(true);
        componentRule.setPhase(RulePhase.BEFORE);
        componentRule.setRuleAction(RuleAction.REQUIRE_APPROVAL);
        componentRule.setToolName("sendMessage");
        componentRule.setWorkspaceId(workspaceId);

        componentRuleRepository.save(componentRule);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();

        componentRuleRepository.deleteAll();
        jdbcTemplate.update("DELETE FROM approval_task");
        jdbcTemplate.update("DELETE FROM principal_job");
        jdbcTemplate.update("DELETE FROM task_execution");
        jdbcTemplate.update("DELETE FROM job");
        projectWorkflowRepository.deleteAll();
        projectDeploymentRepository.deleteAll();
        projectRepository.deleteAll();
        workspaceUserRepository.deleteAll();
        workspaceRepository.deleteById(workspaceId);
    }

    @Test
    void testARuleApprovalOfAnAppRunBecomesATaskThatOnlyAnotherPersonCanApprove() throws TaskExecutionException {
        saveDeploymentOwner(WorkspaceRole.EDITOR);

        User starter = saveMember(WorkspaceRole.ADMIN);

        AppPrincipal appPrincipal = createAppPrincipal(new AppUser(starter.getId(), starter.getLogin()));

        authenticate(createAppAuthentication(appPrincipal));

        runAgentStep(AppRunMetadata.of(appPrincipal));

        ApprovalTask approvalTask = getSingleApprovalTask();

        assertThat(approvalTask.getEnvironment()).isEqualTo(Environment.DEVELOPMENT);

        long approvalTaskId = Objects.requireNonNull(approvalTask.getId());

        authenticate(createUserAuthentication(starter.getLogin()));

        assertThatExceptionOfType(ApprovalTaskStatusException.class)
            .isThrownBy(() -> approvalTaskFacade.decideApprovalTask(approvalTaskId, true, null))
            .withMessageContaining("You started this run");

        verifyNoInteractions(jobResumeFacade);

        assertApproves(saveMember(WorkspaceRole.ADMIN), approvalTaskId);
    }

    @Test
    void testARuleApprovalOfAnAppRunWithoutAPersonCanBeApprovedByEveryWorkspaceAdmin() throws TaskExecutionException {
        User owner = saveDeploymentOwner(WorkspaceRole.ADMIN);

        AppPrincipal appPrincipal = createAppPrincipal(null);

        authenticate(createAppAuthentication(appPrincipal));

        runAgentStep(AppRunMetadata.of(appPrincipal));

        ApprovalTask approvalTask = getSingleApprovalTask();

        assertApproves(owner, Objects.requireNonNull(approvalTask.getId()));
    }

    @Test
    void testAnAppRunHasNoMoreRightsThanAWebhookRunOfTheSameDeployment() {
        saveDeploymentOwner(WorkspaceRole.VIEWER);

        AppPrincipal appPrincipal = createAppPrincipal(null);

        List<Authentication> authentications = List.of(
            createAppAuthentication(appPrincipal),
            new AnonymousAuthenticationToken(
                "key", "anonymousUser", List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS"))));

        for (Authentication authentication : authentications) {
            authenticate(authentication);

            assertThatThrownBy(() -> runAgentStep(AppRunMetadata.of(appPrincipal)))
                .isInstanceOf(TaskExecutionException.class)
                .hasCauseInstanceOf(AccessDeniedException.class);

            assertThat(approvalTaskRepository.count()).isZero();
        }
    }

    private void assertApproves(User user, long approvalTaskId) {
        String login = user.getLogin();

        authenticate(createUserAuthentication(login));

        approvalTaskFacade.decideApprovalTask(approvalTaskId, true, null);

        verify(jobResumeFacade).resumeJob(
            anyString(), eq(Map.of("approved", true)), argThat(responder -> login.equals(responder.displayName())));
    }

    private static void authenticate(Authentication authentication) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(authentication);

        SecurityContextHolder.setContext(securityContext);
    }

    private static Authentication createAppAuthentication(AppPrincipal appPrincipal) {
        return UsernamePasswordAuthenticationToken.authenticated(
            appPrincipal, null, List.of(new SimpleGrantedAuthority("ROLE_APP")));
    }

    private AppPrincipal createAppPrincipal(@Nullable AppUser appUser) {
        return new AppPrincipal(
            TenantContext.DEFAULT_TENANT_ID, 1L, 2L, workspaceId, Environment.DEVELOPMENT, appUser);
    }

    private static Authentication createUserAuthentication(String login) {
        return UsernamePasswordAuthenticationToken.authenticated(
            login, null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }

    private ApprovalTask getSingleApprovalTask() {
        List<ApprovalTask> approvalTasks = approvalTaskRepository.findAllByEnvironment(
            Environment.DEVELOPMENT.ordinal());

        assertThat(approvalTasks).hasSize(1);

        return approvalTasks.getFirst();
    }

    private void runAgentStep(Map<String, Object> jobMetadata) throws TaskExecutionException {
        Job job = new Job();

        job.setMetadata(jobMetadata);
        job.setStatus(Job.Status.STARTED);
        job.setWorkflowId(WORKFLOW_ID);

        job = jobRepository.save(job);

        long jobId = Objects.requireNonNull(job.getId());

        principalJobService.create(jobId, projectDeploymentId, PlatformType.AUTOMATION);

        TaskExecution taskExecution = TaskExecution.builder()
            .jobId(jobId)
            .taskNumber(1)
            .workflowTask(new WorkflowTask(Map.of("name", "aiAgent1", "type", "aiAgent/v1/chat")))
            .build();

        taskExecution.putMetadata(MetadataConstants.JOB_PRINCIPAL_ID, projectDeploymentId);
        taskExecution.putMetadata(MetadataConstants.TYPE, PlatformType.AUTOMATION);

        TaskExecution savedTaskExecution = taskExecutionRepository.save(taskExecution);

        ActionDefinitionFacade actionDefinitionFacade = mock(
            ActionDefinitionFacade.class, invocation -> holdBackToolCall(jobId, savedTaskExecution));

        ComponentTaskHandler componentTaskHandler = new ComponentTaskHandler(
            "aiAgent", 1, "chat", actionDefinitionFacade, jobPrincipalAuthenticationRunner);

        componentTaskHandler.handle(savedTaskExecution);
    }

    private @Nullable Object holdBackToolCall(long jobId, TaskExecution taskExecution) {
        Decision decision = componentRuleEnforcer.enforceBeforeCall(
            new ToolCall(
                "slack", "sendMessage", "SLACK_SEND_MESSAGE", Map.of(), 3L, jobId, taskExecution.getId(), null,
                projectDeploymentId, PlatformType.AUTOMATION));

        Decision.RequireApproval requireApproval = (Decision.RequireApproval) decision;

        Map<String, Object> continueParameters = new HashMap<>();

        continueParameters.put(ToolSuspendConstants.RULE_IDS, requireApproval.ruleIds());
        continueParameters.put(ToolSuspendConstants.RULE_WORKSPACE_ID, requireApproval.approverWorkspaceId());

        if (requireApproval.triggeredBy() != null) {
            continueParameters.put(ToolSuspendConstants.RULE_TRIGGERED_BY, requireApproval.triggeredBy());
        }

        taskExecution.putMetadata(MetadataConstants.SUSPEND, Map.of("continueParameters", continueParameters));

        taskExecutionRepository.save(taskExecution);

        JobResumeId jobResumeId = JobResumeId.of(TenantContext.DEFAULT_TENANT_ID, jobId);

        Job job = jobRepository.findById(jobId)
            .orElseThrow();

        Map<String, Object> jobMetadata = new HashMap<>(job.getMetadata());

        jobMetadata.put(MetadataConstants.APPROVAL_RESUME, true);
        jobMetadata.put(MetadataConstants.JOB_RESUME_ID, jobResumeId.toString());
        jobMetadata.put(MetadataConstants.TASK_EXECUTION_RESUME_ID, taskExecution.getId());

        job.setMetadata(jobMetadata);

        jobRepository.save(job);

        ApprovalTask approvalTask = new ApprovalTask();

        approvalTask.setJobResumeId(jobResumeId.toString());
        approvalTask.setName(requireApproval.title());

        approvalTaskFacade.createApprovalTask(approvalTask);

        return null;
    }

    private User saveDeploymentOwner(WorkspaceRole workspaceRole) {
        User owner = saveMember(workspaceRole);

        jdbcTemplate.update(
            "UPDATE project_deployment SET created_by = ? WHERE id = ?", owner.getLogin(), projectDeploymentId);

        return owner;
    }

    private User saveMember(WorkspaceRole workspaceRole) {
        String login = "member-" + UUID.randomUUID();

        User user = new User();

        user.setActivated(true);
        user.setEmail(login + "@localhost.com");
        user.setLogin(login);
        user.setPassword(String.valueOf(UUID.randomUUID()));
        user.setUuid(String.valueOf(UUID.randomUUID()));

        user = userRepository.save(user);

        workspaceUserRepository.save(WorkspaceUser.forRole(user.getId(), workspaceId, workspaceRole));

        return user;
    }

    @TestConfiguration
    @EnableMethodSecurity
    @Import({
        ApprovalTaskFacadeImpl.class, ApprovalTaskJobResolver.class, ApprovalTaskRuleApprovalResolver.class,
        ApprovalTaskServiceImpl.class, AuthorityServiceImpl.class, CurrentUserResolverImpl.class,
        DeploymentPermissionScopeProvider.class, EmbeddedScopeCacheService.class, JobEnvironmentResolver.class,
        JobOwnershipResolver.class, JobVisibilityProvider.class, PermissionScopeRegistry.class,
        PermissionServiceImpl.class, ResourceVisibilityResolverImpl.class, WorkspaceScopeCache.class
    })
    static class RuleApprovalConfiguration {

        @Bean
        ApprovalTokens approvalTokens() {
            byte[] secret = SIGNING_SECRET.getBytes(StandardCharsets.UTF_8);

            return new ApprovalTokensImpl(
                Clock.systemUTC(), EncodingUtils.base64EncodeToString(secret), List.of(), Duration.ofDays(1),
                Duration.ofMinutes(1), false);
        }

        @Bean
        JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry() {
            return new JobPrincipalAccessorRegistry(List.of());
        }

        @Bean
        JobPrincipalAuthenticationRunner jobPrincipalAuthenticationRunner(
            AuthorityService authorityService, ProjectDeploymentService projectDeploymentService,
            UserService userService) {

            return new JobPrincipalAuthenticationRunner(
                List.of(
                    new ProjectDeploymentJobPrincipalAuthenticationResolver(
                        authorityService, projectDeploymentService, userService)));
        }

        @Bean
        JobResumeFacade jobResumeFacade() {
            return mock(JobResumeFacade.class);
        }

        @Bean
        PrincipalJobService principalJobService(PrincipalJobRepository principalJobRepository) {
            return new PrincipalJobServiceImpl(principalJobRepository);
        }

        @Bean
        ResourceGrantService resourceGrantService() {
            return mock(ResourceGrantService.class);
        }

        @Bean
        TaskExecutionService taskExecutionService(TaskExecutionRepository taskExecutionRepository) {
            return new TaskExecutionServiceImpl(taskExecutionRepository);
        }

        @Bean
        UserService userService(
            ApplicationEventPublisher applicationEventPublisher, AuthorityRepository authorityRepository,
            CacheManager cacheManager, PersistentTokenRepository persistentTokenRepository,
            PlatformTransactionManager transactionManager, UserRepository userRepository) {

            return new UserServiceImpl(
                applicationEventPublisher, new ApplicationProperties(), authorityRepository, cacheManager,
                mock(PasswordEncoder.class), persistentTokenRepository, transactionManager, mock(TenantService.class),
                userRepository);
        }

        @Bean
        WorkflowService workflowService() {
            return mock(WorkflowService.class);
        }
    }
}

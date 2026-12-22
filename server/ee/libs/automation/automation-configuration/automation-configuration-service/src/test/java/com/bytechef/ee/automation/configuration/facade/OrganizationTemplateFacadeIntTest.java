/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.repository.WorkflowCrudRepository;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.automation.configuration.contributor.ProjectContentContributor;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.domain.TemplateSource;
import com.bytechef.automation.configuration.domain.TemplateType;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.dto.OrganizationTemplateContentDTO;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.facade.OrganizationTemplateReader;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.ProjectWorkflowRepository;
import com.bytechef.automation.configuration.security.AutomationAuthorizationContext;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.project.definition.ProjectDefinition;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.configuration.audit.OrganizationTemplateAuditEvents;
import com.bytechef.ee.automation.configuration.audit.OrganizationTemplateAuditMapper;
import com.bytechef.ee.automation.configuration.config.OrganizationTemplateIntTestConfiguration;
import com.bytechef.ee.automation.configuration.domain.OrganizationTemplate;
import com.bytechef.ee.automation.configuration.domain.WorkspaceUser;
import com.bytechef.ee.automation.configuration.dto.OrganizationTemplateDTO;
import com.bytechef.ee.automation.configuration.file.storage.OrganizationTemplateFileStorage;
import com.bytechef.ee.automation.configuration.file.storage.OrganizationTemplateFileStorageImpl;
import com.bytechef.ee.automation.configuration.repository.OrganizationTemplateRepository;
import com.bytechef.ee.automation.configuration.repository.ProjectCodeWorkflowRepository;
import com.bytechef.ee.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.ee.automation.configuration.security.scope.ProjectPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.security.scope.WorkflowPermissionScopeProvider;
import com.bytechef.ee.automation.configuration.service.OrganizationTemplateServiceImpl;
import com.bytechef.ee.automation.configuration.service.ProjectCodeWorkflowInfoSupplierImpl;
import com.bytechef.ee.automation.configuration.service.ProjectCodeWorkflowServiceImpl;
import com.bytechef.ee.platform.audit.domain.AuditEventFilter;
import com.bytechef.ee.platform.audit.domain.PersistentAuditEvent;
import com.bytechef.ee.platform.audit.repository.PersistenceAuditEventRepository;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer.Language;
import com.bytechef.ee.platform.codeworkflow.configuration.facade.CodeWorkflowContainerFacadeImpl;
import com.bytechef.ee.platform.codeworkflow.configuration.repository.CodeWorkflowContainerRepository;
import com.bytechef.ee.platform.codeworkflow.configuration.service.CodeWorkflowContainerServiceImpl;
import com.bytechef.ee.platform.codeworkflow.file.storage.CodeWorkflowFileStorage;
import com.bytechef.ee.platform.codeworkflow.file.storage.CodeWorkflowFileStorageImpl;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.file.storage.filesystem.service.FilesystemFileStorageService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.configuration.cache.WorkflowCacheManager;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.platform.configuration.facade.WorkflowNodeParameterFacade;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.configuration.service.WorkflowNodeTestOutputService;
import com.bytechef.platform.connection.facade.ConnectionFacade;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.githubproxy.client.GitHubProxyClient;
import com.bytechef.platform.githubproxy.client.WorkflowTemplateProxyClient;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.facade.ApiKeyFacade;
import com.bytechef.platform.security.service.ApiKeyService;
import com.bytechef.platform.security.web.authentication.TestNonPlatformUserAuthentication;
import com.bytechef.platform.security.web.mcp.TestMcpApiKeyAuthentications;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.AuthorityService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.workflow.execution.facade.ConnectionLifecycleFacade;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.execution.facade.TriggerLifecycleFacade;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import com.bytechef.workflow.definition.TaskDefinition;
import com.bytechef.workflow.definition.WorkflowDefinition;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.sql.DataSource;
import org.assertj.core.api.SoftAssertions;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@SpringBootTest(
    classes = {
        OrganizationTemplateIntTestConfiguration.class, OrganizationTemplateFacadeIntTest.Config.class
    },
    properties = {
        "bytechef.audit.enabled=true", "bytechef.edition=ee", "bytechef.workflow.repository.jdbc.enabled=true"
    })
@MockitoBean(types = {
    ApiKeyFacade.class, ApiKeyService.class, AuthorityService.class, ComponentConnectionFacade.class,
    ComponentDefinitionService.class, ConnectionFacade.class, ConnectionLifecycleFacade.class, ConnectionService.class,
    EnvironmentService.class, GitHubProxyClient.class, JobFacade.class, JobService.class, PrincipalJobFacade.class,
    PrincipalJobService.class, SubflowAiAgentDataSource.class, TaskExecutionService.class,
    TriggerDefinitionService.class, TriggerExecutionService.class, TriggerLifecycleFacade.class, UserService.class,
    WorkflowCacheManager.class, WorkflowNodeParameterFacade.class, WorkflowNodeTestOutputService.class,
    WorkflowTemplateProxyClient.class
})
class OrganizationTemplateFacadeIntTest {

    private static final String ADMIN_LOGIN = "admin";
    private static final String AGENT_CONTENT = "{\"projectVersion\":%s}";
    private static final String AGENT_ENTRY_NAME = "agents/agent.json";
    private static final Set<Long> AGENT_PROJECT_IDS = ConcurrentHashMap.newKeySet();
    private static final List<String> CATEGORIES = List.of("sales", "ai");
    private static final String CHANGED_MEANWHILE =
        "Someone else has just changed or unpublished this template. Reload the page and try again";
    private static final String CODE_WORKFLOW_ENTRY_NAME = "code-workflow.JAVASCRIPT";
    private static final String CODE_WORKFLOW_ONLY_WITH_PROJECT =
        "A code workflow can only be published together with its whole project";
    private static final String CODE_WORKFLOW_WITH_OTHER_CONTENT =
        "This code workflow project also contains agents or workflows that a template cannot include";
    private static final String CODE_WORKFLOW_SOURCE_MISSING =
        "This project contains code workflows whose source cannot be included in a template";
    private static final String DESCRIPTION = "Routes new leads";
    private static final String NAME = "Lead routing template";
    private static final String NOT_IN_LAST_PUBLISHED_VERSION =
        "Publish the project first: this workflow is not in its last published version";
    private static final String NOT_PUBLISHED = "Publish the project first: it has no published version";
    private static final String ONLY_REGULAR_WORKFLOWS = "Only regular workflows can be published as templates";
    private static final String PERFORM_TASK = """
        {
          "name": "perform_1",
          "type": "codeWorkflow/v1/perform",
          "parameters": {"codeWorkflowContainerUuid": "0b0cbb0c-6a4e-4f0b-8f0e-3f3f6c1f7a10"}
        }
        """;
    private static final String SOURCE_GONE = "The source of this template no longer exists";
    private static final String UNKNOWN_UUID = "6f0a7c0e-5f3c-4c0e-9f0d-0d6f1c2b3a41";
    private static final long USER_ID = 2L;

    @TempDir
    private static Path tempDirPath;

    @Autowired
    private CodeWorkflowContainerRepository codeWorkflowContainerRepository;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private OrganizationTemplateFacade organizationTemplateFacade;

    @Autowired
    private OrganizationTemplateReader organizationTemplateReader;

    @Autowired
    private OrganizationTemplateRepository organizationTemplateRepository;

    @Autowired
    private PermissionService permissionService;

    @Autowired
    private PersistenceAuditEventRepository persistenceAuditEventRepository;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    @Autowired
    private ProjectCodeWorkflowDraftFacade projectCodeWorkflowDraftFacade;

    @Autowired
    private ProjectCodeWorkflowFacade projectCodeWorkflowFacade;

    @Autowired
    private ProjectCodeWorkflowRepository projectCodeWorkflowRepository;

    @Autowired
    private ProjectFacade projectFacade;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private ProjectWorkflowFacade projectWorkflowFacade;

    @Autowired
    private ProjectWorkflowRepository projectWorkflowRepository;

    @Autowired
    private ProjectWorkflowService projectWorkflowService;

    @Autowired
    private UserService userService;

    @Autowired
    private WorkflowCrudRepository workflowCrudRepository;

    @Autowired
    private WorkflowService workflowService;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    @Autowired
    private WorkspaceUserRepository workspaceUserRepository;

    private Workspace workspace;

    @BeforeEach
    void beforeEach() {
        authenticate(AuthorityConstants.ADMIN);

        deleteAll();

        workspace = workspaceRepository.save(new Workspace("Sales"));
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();

        deleteAll();

        for (String tenantId : OrganizationTemplateIntTestConfiguration.TENANT_IDS) {
            TenantContext.runWithTenantId(tenantId, this::deleteAll);
        }
    }

    @Test
    void testPublishByNonAdminRefused() {
        Source source = createPublishedSource();

        String uuid = publishWorkflow(source);

        OrganizationTemplate organizationTemplate = getSingleOrganizationTemplate();

        User user = mock(User.class);

        when(user.getId()).thenReturn(USER_ID);
        when(userService.fetchUserByLogin(ADMIN_LOGIN)).thenReturn(Optional.of(user));

        workspaceUserRepository.save(WorkspaceUser.forRole(USER_ID, workspace.getId(), WorkspaceRole.ADMIN));

        authenticate(AuthorityConstants.USER);

        assertThat(permissionService.hasWorkspaceScope(workspace.getId(), "PROJECT_CREATE")).isTrue();

        for (ThrowingCallable adminCall : getAdminCalls(source, uuid)) {
            assertThatThrownBy(adminCall).isInstanceOf(AccessDeniedException.class);
        }

        assertThat(organizationTemplateFacade.getOrganizationTemplates(TemplateType.WORKFLOW, null, null)).hasSize(1);
        assertThat(organizationTemplateFacade.getOrganizationTemplate(uuid)).isNotNull();
        assertThat(fetchContent(uuid, TemplateType.WORKFLOW)).isPresent();

        assertThat(getSingleOrganizationTemplate().getVersion()).isEqualTo(organizationTemplate.getVersion());
    }

    @Test
    void testReadWithBoundApiKeyRefused() {
        Source source = createPublishedSource();

        String uuid = publishWorkflow(source);

        Authentication workspaceApiKeyAuthentication = TestMcpApiKeyAuthentications.getWorkspaceApiKeyAuthentication(
            Environment.PRODUCTION, workspace.getId());

        TestingAuthenticationToken adminApiKeyAuthentication = new TestingAuthenticationToken(
            workspaceApiKeyAuthentication.getPrincipal(), null,
            List.of(new SimpleGrantedAuthority(AuthorityConstants.ADMIN)));

        for (Authentication authentication : List.of(workspaceApiKeyAuthentication, adminApiKeyAuthentication)) {
            SecurityContextHolder.setContext(new SecurityContextImpl(authentication));

            for (ThrowingCallable call : getAllCalls(source, uuid)) {
                assertThatThrownBy(call).isInstanceOf(AccessDeniedException.class);
            }
        }

        assertThat(permissionService.isTenantAdmin()).isTrue();

        assertThat(organizationTemplateRepository.findAll()).hasSize(1);
    }

    @Test
    void testCallsByConnectedUserRefused() throws Throwable {
        Source source = createPublishedSource();

        String uuid = publishWorkflow(source);

        SecurityContextHolder.setContext(
            new SecurityContextImpl(TestNonPlatformUserAuthentication.of("connected-user")));

        assertAccessDenied(getAllCalls(source, uuid));

        AutomationAuthorizationContext.callSkippingChecks(() -> {
            assertThat(AutomationAuthorizationContext.isSkipChecks()).isTrue();

            assertAccessDenied(getAllCalls(source, uuid));

            return null;
        });

        assertThat(organizationTemplateRepository.findAll()).hasSize(1);
    }

    @Test
    void testTemplateDetailAndImportByConnectedUserRefused() throws Throwable {
        Source source = createPublishedSource();

        String workflowTemplateUuid = publishWorkflow(source);
        String projectTemplateUuid = publishProject(source.projectId());

        long projectCount = projectRepository.count();
        long projectWorkflowCount = projectWorkflowRepository.count();

        SecurityContextHolder.setContext(
            new SecurityContextImpl(TestNonPlatformUserAuthentication.of("connected-user")));

        List<ThrowingCallable> calls = List.of(
            () -> projectFacade.getProjectTemplate(projectTemplateUuid, TemplateSource.ORGANIZATION),
            () -> projectFacade.importProjectTemplate(
                projectTemplateUuid, workspace.getId(), TemplateSource.ORGANIZATION),
            () -> projectWorkflowFacade.getWorkflowTemplate(workflowTemplateUuid, TemplateSource.ORGANIZATION),
            () -> projectWorkflowFacade.importWorkflowTemplate(
                source.projectId(), workflowTemplateUuid, TemplateSource.ORGANIZATION));

        assertAccessDenied(calls);

        AutomationAuthorizationContext.callSkippingChecks(() -> {
            assertAccessDenied(calls);

            return null;
        });

        assertThat(projectRepository.count()).isEqualTo(projectCount);
        assertThat(projectWorkflowRepository.count()).isEqualTo(projectWorkflowCount);
    }

    @Test
    void testCallsWithoutSignedInUserRefused() {
        Source source = createPublishedSource();

        String uuid = publishWorkflow(source);

        SecurityContextHolder.setContext(
            new SecurityContextImpl(
                new AnonymousAuthenticationToken(
                    "key", "anonymousUser", List.of(new SimpleGrantedAuthority(AuthorityConstants.ANONYMOUS)))));

        for (ThrowingCallable call : getAllCalls(source, uuid)) {
            assertThatThrownBy(call).isInstanceOf(AccessDeniedException.class);
        }

        SecurityContextHolder.clearContext();

        for (ThrowingCallable call : getAllCalls(source, uuid)) {
            assertThatThrownBy(call).isInstanceOfAny(
                AccessDeniedException.class, AuthenticationCredentialsNotFoundException.class);
        }

        assertThat(organizationTemplateRepository.findAll()).hasSize(1);
    }

    @Test
    void testPublishWorkflowSnapshotsLastPublishedVersion() {
        Source source = createPublishedSource();

        updateDraftWorkflow(source, getDefinition("Lead routing", "draft text"));

        String uuid = publishWorkflow(source);

        assertThat(organizationTemplateFacade.getOrganizationTemplate(uuid)
            .sourceProjectVersion()).isEqualTo(1);

        assertThat(getTemplateWorkflowDefinition(uuid, source.workflowUuid()))
            .isEqualTo(getDefinition("Lead routing", "first text"));
    }

    @Test
    void testPublishWorkflowStoresDetails() {
        Source source = createPublishedSource();

        OrganizationTemplateDTO organizationTemplateDTO = organizationTemplateFacade.getOrganizationTemplate(
            publishWorkflow(source));

        assertThat(organizationTemplateDTO.type()).isEqualTo(TemplateType.WORKFLOW);
        assertThat(organizationTemplateDTO.name()).isEqualTo(NAME);
        assertThat(organizationTemplateDTO.description()).isEqualTo(DESCRIPTION);
        assertThat(organizationTemplateDTO.categories()).isEqualTo(CATEGORIES);
        assertThat(organizationTemplateDTO.componentNames()).containsExactly("slack");
        assertThat(organizationTemplateDTO.workflowCount()).isEqualTo(1);
        assertThat(organizationTemplateDTO.sourceProjectId()).isEqualTo(source.projectId());
        assertThat(organizationTemplateDTO.sourceProjectName()).isEqualTo("Lead project");
        assertThat(organizationTemplateDTO.sourceWorkspaceId()).isEqualTo(workspace.getId());
        assertThat(organizationTemplateDTO.sourceWorkspaceName()).isEqualTo("Sales");
        assertThat(organizationTemplateDTO.sourceWorkflowUuid()).isEqualTo(source.workflowUuid());
        assertThat(organizationTemplateDTO.sourceLastPublishedVersion()).isEqualTo(1);
        assertThat(organizationTemplateDTO.republishable()).isTrue();
        assertThat(organizationTemplateDTO.createdBy()).isEqualTo("system");
        assertThat(organizationTemplateDTO.snapshotDate()).isNotNull();
        assertThat(organizationTemplateDTO.lastModifiedDate()).isNotNull();
    }

    @Test
    void testPublishWorkflowNotInLastPublishedVersionRefused() throws IOException {
        Source source = createPublishedSource();

        String draftWorkflowUuid = addWorkflow(source.projectId(), getDefinition("Draft only", "text"));

        assertPublishWorkflowRefused(source.projectId(), draftWorkflowUuid, NOT_IN_LAST_PUBLISHED_VERSION);
        assertPublishWorkflowRefused(source.projectId(), UNKNOWN_UUID, NOT_IN_LAST_PUBLISHED_VERSION);
        assertPublishWorkflowRefused(source.projectId(), "not-a-uuid", NOT_IN_LAST_PUBLISHED_VERSION);
    }

    @Test
    void testPublishWorkflowOfAnotherProjectRefused() throws IOException {
        Source source = createPublishedSource();
        Source otherSource = createPublishedSource("Other project");

        assertPublishWorkflowRefused(source.projectId(), otherSource.workflowUuid(), NOT_IN_LAST_PUBLISHED_VERSION);
    }

    @Test
    void testPublishProjectNeverPublishedRefused() throws IOException {
        Source source = createSource("Lead project");

        assertThatThrownBy(() -> publishProject(source.projectId()))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage(NOT_PUBLISHED);
        assertThat(
            organizationTemplateFacade.getPublishRefusalReason(TemplateType.PROJECT, source.projectId(), null))
                .isEqualTo(NOT_PUBLISHED);

        assertPublishWorkflowRefused(source.projectId(), source.workflowUuid(), NOT_PUBLISHED);
    }

    @Test
    void testPublishOfUnknownProjectRefused() throws IOException {
        String message = "Project id=%s not found".formatted(Long.MAX_VALUE);

        assertThatThrownBy(() -> publishProject(Long.MAX_VALUE))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage(message);
        assertThat(organizationTemplateFacade.getPublishRefusalReason(TemplateType.PROJECT, Long.MAX_VALUE, null))
            .isEqualTo(message);
    }

    @Test
    void testPublishAgentWorkflowRefused() throws IOException {
        Source source = createSource("Lead project");

        for (ProjectWorkflowType projectWorkflowType : List.of(
            ProjectWorkflowType.AI_AGENT, ProjectWorkflowType.DATA_SYNC)) {

            Workflow workflow = workflowService.create(
                getDefinition("Generated", "text"), Workflow.Format.JSON, Workflow.SourceType.JDBC);

            ProjectWorkflow projectWorkflow = projectWorkflowService.addWorkflow(
                source.projectId(), 1, workflow.getId(), projectWorkflowType);

            assertPublishWorkflowRefused(
                source.projectId(), projectWorkflow.getUuidAsString(), ONLY_REGULAR_WORKFLOWS);
        }

        projectFacade.publishProject(source.projectId(), "first", false);

        for (ProjectWorkflow projectWorkflow : projectWorkflowService.getProjectWorkflows(source.projectId(), 1)) {
            if (projectWorkflow.getType() != ProjectWorkflowType.WORKFLOW) {
                assertPublishWorkflowRefused(
                    source.projectId(), projectWorkflow.getUuidAsString(), ONLY_REGULAR_WORKFLOWS);
            }
        }
    }

    @Test
    void testPublishRefusalReasonOfPublishableSourceIsNull() {
        Source source = createPublishedSource();

        assertThat(
            organizationTemplateFacade.getPublishRefusalReason(TemplateType.PROJECT, source.projectId(), null))
                .isNull();
        assertThat(
            organizationTemplateFacade.getPublishRefusalReason(
                TemplateType.WORKFLOW, source.projectId(), source.workflowUuid()))
                    .isNull();
    }

    @Test
    void testPublishAndUpdateWithInvalidDetailsRefused() {
        Source source = createPublishedSource();

        String uuid = publishWorkflow(source);

        List<InvalidDetails> invalidDetails = List.of(
            new InvalidDetails(" ", DESCRIPTION, "Name is required"),
            new InvalidDetails("a".repeat(257), DESCRIPTION, "Name must not be longer than 256 characters"),
            new InvalidDetails(NAME, " ", "Description is required"));

        for (InvalidDetails details : invalidDetails) {
            assertRefused(
                () -> organizationTemplateFacade.publishProject(
                    source.projectId(), details.name(), details.description(), CATEGORIES),
                details.message());
            assertRefused(
                () -> organizationTemplateFacade.publishWorkflow(
                    source.projectId(), source.workflowUuid(), details.name(), details.description(), CATEGORIES),
                details.message());
            assertRefused(
                () -> organizationTemplateFacade.updateOrganizationTemplate(
                    uuid, details.name(), details.description(), CATEGORIES),
                details.message());
        }

        OrganizationTemplate organizationTemplate = getSingleOrganizationTemplate();

        assertThat(organizationTemplate.getName()).isEqualTo(NAME);
        assertThat(organizationTemplate.getDescription()).isEqualTo(DESCRIPTION);

        String longestName = "a".repeat(256);

        organizationTemplateFacade.updateOrganizationTemplate(uuid, longestName, DESCRIPTION, CATEGORIES);

        assertThat(getSingleOrganizationTemplate().getName()).isEqualTo(longestName);
    }

    @Test
    void testPublishSameSourceTwiceRepublishes() {
        Source source = createPublishedSource();

        String workflowTemplateUuid = publishWorkflow(source);
        String projectTemplateUuid = publishProject(source.projectId());

        updateDraftWorkflow(source, getDefinition("Lead routing", "second text"));

        projectFacade.publishProject(source.projectId(), "second", false);

        assertThat(
            organizationTemplateFacade.publishWorkflow(
                source.projectId(), source.workflowUuid(), "Renamed", "New description", List.of("hr")))
                    .isEqualTo(workflowTemplateUuid);
        assertThat(
            organizationTemplateFacade.publishProject(
                source.projectId(), "Renamed project", "New project description", List.of("it")))
                    .isEqualTo(projectTemplateUuid);

        assertThat(organizationTemplateRepository.findAll()).hasSize(2);

        OrganizationTemplateDTO workflowTemplateDTO = organizationTemplateFacade.getOrganizationTemplate(
            workflowTemplateUuid);

        assertThat(workflowTemplateDTO.name()).isEqualTo("Renamed");
        assertThat(workflowTemplateDTO.description()).isEqualTo("New description");
        assertThat(workflowTemplateDTO.categories()).containsExactly("hr");
        assertThat(workflowTemplateDTO.sourceProjectVersion()).isEqualTo(2);

        assertThat(getTemplateWorkflowDefinition(workflowTemplateUuid, source.workflowUuid()))
            .isEqualTo(getDefinition("Lead routing", "second text"));

        OrganizationTemplateDTO projectTemplateDTO = organizationTemplateFacade.getOrganizationTemplate(
            projectTemplateUuid);

        assertThat(projectTemplateDTO.name()).isEqualTo("Renamed project");
        assertThat(projectTemplateDTO.sourceProjectVersion()).isEqualTo(2);
    }

    @Test
    void testPublishSameNewSourceConcurrentlyRefusesTheSecond() throws Exception {
        Source source = createPublishedSource();

        assertThat(getConcurrentFailure(() -> publishWorkflow(source), () -> publishWorkflow(source)))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage(
                "Someone else has just published this source as a template. Reload the page and publish " +
                    "again to replace it");

        assertThat(organizationTemplateRepository.findAll()).hasSize(1);
    }

    @Test
    void testChangeSameTemplateConcurrentlyRefusesTheSecond() throws Exception {
        Source source = createPublishedSource();

        String uuid = publishWorkflow(source);

        Map<String, Runnable> secondChanges = Map.of(
            "publish", () -> publishWorkflow(source),
            "republish", () -> organizationTemplateFacade.republishOrganizationTemplate(uuid),
            "unpublish", () -> organizationTemplateFacade.unpublishOrganizationTemplate(uuid),
            "update", () -> organizationTemplateFacade.updateOrganizationTemplate(
                uuid, "Second", DESCRIPTION, CATEGORIES));

        for (Map.Entry<String, Runnable> entry : secondChanges.entrySet()) {
            String name = "First before " + entry.getKey();

            Throwable failure = getConcurrentFailure(
                () -> organizationTemplateFacade.updateOrganizationTemplate(uuid, name, DESCRIPTION, CATEGORIES),
                entry.getValue());

            assertThat(failure)
                .as(entry.getKey())
                .isInstanceOf(ConfigurationException.class)
                .hasMessage(CHANGED_MEANWHILE);

            assertThat(getSingleOrganizationTemplate().getName()).isEqualTo(name);
            assertThat(fetchContent(uuid, TemplateType.WORKFLOW)).isPresent();
        }
    }

    @Test
    void testChangeTemplateUnpublishedMeanwhileRefused() throws Exception {
        Source source = createPublishedSource();

        String uuid = publishWorkflow(source);

        Throwable failure = getConcurrentFailure(
            () -> organizationTemplateFacade.unpublishOrganizationTemplate(uuid),
            () -> organizationTemplateFacade.republishOrganizationTemplate(uuid));

        assertThat(failure)
            .isInstanceOf(ConfigurationException.class)
            .hasMessage(CHANGED_MEANWHILE);

        assertThat(organizationTemplateRepository.findAll()).isEmpty();
    }

    @Test
    void testRepublishTakesTheNewestPublishedVersionAndKeepsDetails() {
        Source source = createPublishedSource();

        String uuid = publishWorkflow(source);

        updateDraftWorkflow(source, getDefinition("Lead routing", "second text"));

        projectFacade.publishProject(source.projectId(), "second", false);

        assertThat(organizationTemplateFacade.getOrganizationTemplate(uuid)
            .sourceLastPublishedVersion()).isEqualTo(2);

        organizationTemplateFacade.republishOrganizationTemplate(uuid);

        OrganizationTemplateDTO organizationTemplateDTO = organizationTemplateFacade.getOrganizationTemplate(uuid);

        assertThat(organizationTemplateDTO.name()).isEqualTo(NAME);
        assertThat(organizationTemplateDTO.description()).isEqualTo(DESCRIPTION);
        assertThat(organizationTemplateDTO.categories()).isEqualTo(CATEGORIES);
        assertThat(organizationTemplateDTO.sourceProjectVersion()).isEqualTo(2);

        assertThat(getTemplateWorkflowDefinition(uuid, source.workflowUuid()))
            .isEqualTo(getDefinition("Lead routing", "second text"));
    }

    @Test
    void testProjectTemplateHasTheCodeOfTheLastPublishedVersion() {
        long projectId = createProject("Code project");

        saveCodeWorkflowDraft(projectId, "v1 source");

        projectFacade.publishProject(projectId, "first", false);

        saveCodeWorkflowDraft(projectId, "v2 draft source");

        String uuid = publishProject(projectId);

        assertThat(getCodeWorkflowSource(uuid)).isEqualTo("v1 source");

        organizationTemplateFacade.republishOrganizationTemplate(uuid);

        assertThat(getCodeWorkflowSource(uuid)).isEqualTo("v1 source");

        saveCodeWorkflowDraft(projectId, "v2 source");

        projectFacade.publishProject(projectId, "second", false);

        assertThat(getCodeWorkflowSource(uuid)).isEqualTo("v1 source");

        organizationTemplateFacade.republishOrganizationTemplate(uuid);

        assertThat(getCodeWorkflowSource(uuid)).isEqualTo("v2 source");
        assertThat(organizationTemplateFacade.getOrganizationTemplate(uuid)
            .sourceProjectVersion()).isEqualTo(2);
    }

    @Test
    void testProjectTemplateKeepsTheCodeOfAnEarlierVersionThatWasNotChanged() {
        long projectId = createProject("Code project");

        saveCodeWorkflowDraft(projectId, "v1 source");

        projectFacade.publishProject(projectId, "first", false);
        projectFacade.publishProject(projectId, "second", false);

        saveCodeWorkflowDraft(projectId, "v3 draft source");

        assertThat(getCodeWorkflowSource(publishProject(projectId))).isEqualTo("v1 source");
    }

    @Test
    void testProjectTemplateOfAVersionBeforeTheCodeIsAnOrdinaryProject() {
        Source source = createPublishedSource();

        saveCodeWorkflowDraft(source.projectId(), "v2 draft source");

        String uuid = publishProject(source.projectId());

        assertThat(getProjectTemplateEntries(uuid)).containsOnlyKeys(
            "template.json", "project.json", "workflow-" + source.workflowUuid() + ".json");
    }

    @Test
    void testPublishJavaProjectRefused() throws IOException {
        long projectId = createPublishedCodeProject("Java project", Language.JAVA);

        assertPublishProjectRefused(projectId, CODE_WORKFLOW_SOURCE_MISSING);
        assertPublishWorkflowRefused(
            projectId, getCodeWorkflowUuid(projectId), CODE_WORKFLOW_ONLY_WITH_PROJECT);
    }

    @Test
    void testPublishDuplicateOfJavaProjectRefused() throws IOException {
        long projectId = createPublishedCodeProject("Java project", Language.JAVA);

        ProjectDTO projectDTO = projectFacade.duplicateProject(projectId);

        long duplicatedProjectId = projectDTO.id();

        projectFacade.publishProject(duplicatedProjectId, "first", false);

        assertPublishProjectRefused(duplicatedProjectId, CODE_WORKFLOW_SOURCE_MISSING);
    }

    @Test
    void testPublishSingleWorkflowOfJavaScriptProjectRefused() throws IOException {
        long projectId = createPublishedCodeProject("JavaScript project", Language.JAVASCRIPT);

        assertPublishWorkflowRefused(
            projectId, getCodeWorkflowUuid(projectId), CODE_WORKFLOW_ONLY_WITH_PROJECT);
    }

    @Test
    void testPublishJavaScriptProjectWithCodeWorkflow() {
        long projectId = createPublishedCodeProject("JavaScript project", Language.JAVASCRIPT);

        assertThat(organizationTemplateFacade.getPublishRefusalReason(TemplateType.PROJECT, projectId, null)).isNull();

        String uuid = publishProject(projectId);

        assertThat(getCodeWorkflowSource(uuid)).isEqualTo("source");
        assertThat(getProjectTemplateEntries(uuid))
            .containsKey("workflow-" + getCodeWorkflowUuid(projectId) + ".json");

        organizationTemplateFacade.republishOrganizationTemplate(uuid);

        assertThat(getCodeWorkflowSource(uuid)).isEqualTo("source");
    }

    @Test
    void testPublishCodeWorkflowProjectWithAgentRefused() throws IOException {
        long projectId = createPublishedCodeProject("JavaScript project", Language.JAVASCRIPT);

        String uuid = publishProject(projectId);

        AGENT_PROJECT_IDS.add(projectId);

        assertPublishProjectRefused(projectId, CODE_WORKFLOW_WITH_OTHER_CONTENT);
        assertRefused(
            () -> organizationTemplateFacade.republishOrganizationTemplate(uuid), CODE_WORKFLOW_WITH_OTHER_CONTENT);

        assertThat(getProjectTemplateEntries(uuid)).doesNotContainKey(AGENT_ENTRY_NAME);
    }

    @Test
    void testPublishCodeWorkflowProjectWithOrdinaryWorkflowRefused() throws IOException {
        long projectId = createPublishedCodeProject("JavaScript project", Language.JAVASCRIPT);

        String uuid = publishProject(projectId);

        addWorkflow(projectId, getDefinition("Lead routing", "first text"));

        assertThat(organizationTemplateFacade.getPublishRefusalReason(TemplateType.PROJECT, projectId, null)).isNull();

        projectFacade.publishProject(projectId, "second", false);

        assertPublishProjectRefused(projectId, CODE_WORKFLOW_WITH_OTHER_CONTENT);
        assertRefused(
            () -> organizationTemplateFacade.republishOrganizationTemplate(uuid), CODE_WORKFLOW_WITH_OTHER_CONTENT);

        projectFacade.deleteProjectVersion(projectId, 1);

        assertPublishProjectRefused(projectId, CODE_WORKFLOW_WITH_OTHER_CONTENT);
    }

    @Test
    void testPublishCodeWorkflowProjectWithCopyOfCodeWorkflowRefused() throws IOException {
        long projectId = createPublishedCodeProject("JavaScript project", Language.JAVASCRIPT);

        ProjectWorkflow draftProjectWorkflow = projectWorkflowService.getProjectWorkflows(projectId, 2)
            .getFirst();

        Workflow workflow = workflowService.getWorkflow(draftProjectWorkflow.getWorkflowId());

        addWorkflow(projectId, workflow.getDefinition());

        projectFacade.publishProject(projectId, "second", false);

        assertPublishProjectRefused(projectId, CODE_WORKFLOW_WITH_OTHER_CONTENT);
    }

    @Test
    void testPublishCodeWorkflowProjectWithReplacedCodeWorkflowRefused() throws IOException {
        long projectId = createProject("Code project");

        saveCodeWorkflowDraft(
            projectId, "source", Language.JAVASCRIPT, List.of(createWorkflowDefinitionWithoutTasks("first")));

        ProjectWorkflow draftProjectWorkflow = projectWorkflowService.getProjectWorkflows(projectId, 1)
            .getFirst();

        projectWorkflowFacade.deleteWorkflow(draftProjectWorkflow.getWorkflowId());

        addWorkflow(projectId, getDefinition("Lead routing", "first text"));

        projectFacade.publishProject(projectId, "first", false);

        assertPublishProjectRefused(projectId, CODE_WORKFLOW_WITH_OTHER_CONTENT);
    }

    @Test
    void testPublishCodeWorkflowProjectWithWorkflowsWithoutTasks() {
        long projectId = createProject("Code project");

        saveCodeWorkflowDraft(
            projectId, "source", Language.JAVASCRIPT,
            List.of(createWorkflowDefinitionWithoutTasks("first"), createWorkflowDefinitionWithoutTasks("second")));

        projectFacade.publishProject(projectId, "first", false);

        assertThat(organizationTemplateFacade.getPublishRefusalReason(TemplateType.PROJECT, projectId, null)).isNull();

        String uuid = publishProject(projectId);

        assertThat(getSingleOrganizationTemplate().getWorkflowCount()).isEqualTo(2);

        projectFacade.publishProject(projectId, "second", false);

        organizationTemplateFacade.republishOrganizationTemplate(uuid);

        projectFacade.deleteProjectVersion(projectId, 1);

        organizationTemplateFacade.republishOrganizationTemplate(uuid);

        assertThat(getCodeWorkflowSource(uuid)).isEqualTo("source");
        assertThat(getSingleOrganizationTemplate().getWorkflowCount()).isEqualTo(2);
    }

    @Test
    void testPublishOrdinaryProjectWithAgent() {
        Source source = createPublishedSource();

        AGENT_PROJECT_IDS.add(source.projectId());

        assertThat(
            organizationTemplateFacade.getPublishRefusalReason(TemplateType.PROJECT, source.projectId(), null))
                .isNull();

        assertThat(getProjectTemplateEntries(publishProject(source.projectId())))
            .containsKeys(AGENT_ENTRY_NAME, "workflow-" + source.workflowUuid() + ".json");
    }

    @Test
    void testProjectTemplateHasTheAgentsOfTheLastPublishedVersion() {
        Source source = createPublishedSource();

        AGENT_PROJECT_IDS.add(source.projectId());

        updateDraftWorkflow(source, getDefinition("Lead routing", "draft text"));

        assertThat(projectService.getProject(source.projectId())
            .getLastProjectVersion()).isEqualTo(2);

        String uuid = publishProject(source.projectId());

        assertThat(getProjectTemplateEntries(uuid)).containsEntry(AGENT_ENTRY_NAME, AGENT_CONTENT.formatted(1));

        projectFacade.publishProject(source.projectId(), "second", false);

        organizationTemplateFacade.republishOrganizationTemplate(uuid);

        assertThat(getProjectTemplateEntries(uuid)).containsEntry(AGENT_ENTRY_NAME, AGENT_CONTENT.formatted(2));
    }

    @ParameterizedTest
    @MethodSource("getNestedPerformTaskDefinitions")
    void testPublishOrdinaryProjectWithNestedCodeWorkflowTaskRefused(String definition) throws IOException {
        long projectId = createProject("Ordinary project");

        String workflowUuid = addWorkflow(projectId, definition);

        projectFacade.publishProject(projectId, "first", false);

        assertPublishProjectRefused(projectId, CODE_WORKFLOW_SOURCE_MISSING);
        assertPublishWorkflowRefused(projectId, workflowUuid, CODE_WORKFLOW_ONLY_WITH_PROJECT);
    }

    @Test
    void testPublishWithCodeWorkflowTaskOnlyInTheDraft() {
        Source source = createPublishedSource();

        updateDraftWorkflow(source, getDefinitionWithTask(PERFORM_TASK));

        assertThat(publishProject(source.projectId())).isNotNull();
        assertThat(publishWorkflow(source)).isNotNull();
    }

    @Test
    void testRepublishWithCodeWorkflowWithoutItsSourceRefused() throws IOException {
        Source source = createPublishedSource();

        String projectTemplateUuid = publishProject(source.projectId());
        String workflowTemplateUuid = publishWorkflow(source);

        updateDraftWorkflow(source, getDefinitionWithTask(PERFORM_TASK));

        projectFacade.publishProject(source.projectId(), "second", false);

        List<Path> storedFilePaths = getStoredFilePaths();

        assertRefused(
            () -> organizationTemplateFacade.republishOrganizationTemplate(projectTemplateUuid),
            CODE_WORKFLOW_SOURCE_MISSING);
        assertRefused(
            () -> organizationTemplateFacade.republishOrganizationTemplate(workflowTemplateUuid),
            CODE_WORKFLOW_ONLY_WITH_PROJECT);
        assertRefused(() -> publishProject(source.projectId()), CODE_WORKFLOW_SOURCE_MISSING);
        assertRefused(() -> publishWorkflow(source), CODE_WORKFLOW_ONLY_WITH_PROJECT);

        assertThat(getStoredFilePaths()).isEqualTo(storedFilePaths);
        assertThat(getTemplateWorkflowDefinition(workflowTemplateUuid, source.workflowUuid()))
            .isEqualTo(getDefinition("Lead routing", "first text"));
        assertThat(organizationTemplateRepository.findAll())
            .extracting(OrganizationTemplate::getSourceProjectVersion)
            .containsOnly(1);
    }

    @Test
    void testExportProjectHasTheCodeOfTheExportedVersion() {
        Source source = createSource("Code project");

        long projectId = source.projectId();

        saveCodeWorkflowDraft(projectId, "v1 source");

        projectFacade.publishProject(projectId, "first", false);

        saveCodeWorkflowDraft(projectId, "v2 draft source");

        assertThat(readEntries(projectFacade.exportProject(projectId, 1)))
            .containsEntry(CODE_WORKFLOW_ENTRY_NAME, "v1 source");
        assertThat(readEntries(projectFacade.exportProject(projectId, 2)))
            .containsEntry(CODE_WORKFLOW_ENTRY_NAME, "v2 draft source");
        assertThat(readEntries(projectFacade.exportProject(projectId, null)))
            .containsEntry(CODE_WORKFLOW_ENTRY_NAME, "v2 draft source");
    }

    @Test
    void testRepublishAfterSourceProjectDeletedRefused() {
        Source source = createPublishedSource();

        String workflowTemplateUuid = publishWorkflow(source);
        String projectTemplateUuid = publishProject(source.projectId());

        projectFacade.deleteProject(source.projectId());

        for (String uuid : List.of(workflowTemplateUuid, projectTemplateUuid)) {
            OrganizationTemplateDTO organizationTemplateDTO = organizationTemplateFacade.getOrganizationTemplate(uuid);

            assertThat(organizationTemplateDTO.republishable()).isFalse();
            assertThat(organizationTemplateDTO.sourceProjectId()).isNull();
            assertThat(organizationTemplateDTO.sourceProjectName()).isNull();
            assertThat(organizationTemplateDTO.sourceWorkspaceId()).isNull();
            assertThat(organizationTemplateDTO.sourceWorkspaceName()).isNull();
            assertThat(organizationTemplateDTO.sourceLastPublishedVersion()).isNull();

            assertRefused(() -> organizationTemplateFacade.republishOrganizationTemplate(uuid), SOURCE_GONE);

            assertThat(fetchContent(uuid, organizationTemplateDTO.type())).isPresent();
        }
    }

    @Test
    void testRepublishAfterSourceWorkflowDeletedRefused() {
        Source source = createPublishedSource();

        String uuid = publishWorkflow(source);

        projectWorkflowFacade.deleteWorkflow(getDraftProjectWorkflow(source).getWorkflowId());

        assertThat(organizationTemplateFacade.getOrganizationTemplate(uuid)
            .republishable()).isTrue();

        projectFacade.publishProject(source.projectId(), "second", false);

        assertThat(organizationTemplateFacade.getOrganizationTemplate(uuid)
            .republishable()).isFalse();

        assertRefused(() -> organizationTemplateFacade.republishOrganizationTemplate(uuid), SOURCE_GONE);

        assertThat(fetchContent(uuid, TemplateType.WORKFLOW)).isPresent();
    }

    @Test
    void testUnpublishRemovesTheTemplate() {
        String uuid = publishWorkflow(createPublishedSource());

        organizationTemplateFacade.unpublishOrganizationTemplate(uuid);

        assertThat(organizationTemplateRepository.findAll()).isEmpty();
        assertThat(fetchContent(uuid, TemplateType.WORKFLOW)).isEmpty();
    }

    @Test
    void testUnknownUuidIsNotFound() {
        for (String uuid : List.of(UNKNOWN_UUID, "not-a-uuid")) {
            List<ThrowingCallable> calls = List.of(
                () -> organizationTemplateFacade.getOrganizationTemplate(uuid),
                () -> organizationTemplateFacade.republishOrganizationTemplate(uuid),
                () -> organizationTemplateFacade.unpublishOrganizationTemplate(uuid),
                () -> organizationTemplateFacade.updateOrganizationTemplate(uuid, NAME, DESCRIPTION, CATEGORIES));

            for (ThrowingCallable call : calls) {
                assertThatThrownBy(call)
                    .isInstanceOf(NotFoundException.class)
                    .hasMessage("Organization template uuid=%s not found".formatted(uuid));
            }
        }
    }

    @Test
    void testGetOrganizationTemplatesFilters() {
        Source source = createPublishedSource();
        Source otherSource = createPublishedSource("Other project");

        publishWorkflow(source);
        publishProject(source.projectId());

        organizationTemplateFacade.publishWorkflow(
            otherSource.projectId(), otherSource.workflowUuid(), "Invoice export", "Sends INVOICES",
            List.of("finance"));

        assertThat(getTemplateNames(null, null)).containsExactly("Invoice export", NAME);
        assertThat(getTemplateNames("", "")).containsExactly("Invoice export", NAME);
        assertThat(getTemplateNames("LEAD", null)).containsExactly(NAME);
        assertThat(getTemplateNames("invoices", null)).containsExactly("Invoice export");
        assertThat(getTemplateNames(null, "finance")).containsExactly("Invoice export");
        assertThat(getTemplateNames(null, "fin")).isEmpty();
        assertThat(getTemplateNames(null, "Finance")).isEmpty();
        assertThat(getTemplateNames("lead", "finance")).isEmpty();
        assertThat(organizationTemplateFacade.getOrganizationTemplates(TemplateType.PROJECT, null, null)).hasSize(1);
    }

    @Test
    void testFetchOrganizationTemplateBySource() {
        Source source = createPublishedSource();

        assertThat(
            organizationTemplateFacade.fetchOrganizationTemplateBySource(
                TemplateType.WORKFLOW, source.projectId(), source.workflowUuid()))
                    .isNull();
        assertThat(
            organizationTemplateFacade.fetchOrganizationTemplateBySource(
                TemplateType.WORKFLOW, source.projectId(), "not-a-uuid"))
                    .isNull();

        String uuid = publishWorkflow(source);

        assertThat(
            organizationTemplateFacade.fetchOrganizationTemplateBySource(
                TemplateType.WORKFLOW, source.projectId(), source.workflowUuid()))
                    .isEqualTo(organizationTemplateFacade.getOrganizationTemplate(uuid));
        assertThat(
            organizationTemplateFacade.fetchOrganizationTemplateBySource(
                TemplateType.PROJECT, source.projectId(), null))
                    .isNull();
    }

    @Test
    void testFetchContentOfAnotherTypeIsEmpty() {
        Source source = createPublishedSource();

        String uuid = publishWorkflow(source);

        OrganizationTemplateContentDTO organizationTemplateContentDTO = fetchContent(uuid, TemplateType.WORKFLOW)
            .orElseThrow();

        assertThat(organizationTemplateContentDTO.name()).isEqualTo(NAME);
        assertThat(organizationTemplateContentDTO.description()).isEqualTo(DESCRIPTION);
        assertThat(organizationTemplateContentDTO.categories()).isEqualTo(CATEGORIES);
        assertThat(organizationTemplateContentDTO.sourceProjectVersion()).isEqualTo(1);
        assertThat(organizationTemplateContentDTO.snapshotDate()).isNotNull();

        assertThat(fetchContent(uuid, TemplateType.PROJECT)).isEmpty();
        assertThat(fetchContent(UNKNOWN_UUID, TemplateType.WORKFLOW)).isEmpty();
    }

    @Test
    void testProvenanceHiddenFromNonAdmins() {
        Source source = createPublishedSource();

        String uuid = publishWorkflow(source);

        OrganizationTemplateDTO adminOrganizationTemplateDTO = organizationTemplateFacade.getOrganizationTemplate(uuid);

        authenticate(AuthorityConstants.USER);

        List<OrganizationTemplateDTO> organizationTemplateDTOs = organizationTemplateFacade.getOrganizationTemplates(
            TemplateType.WORKFLOW, null, null);

        OrganizationTemplateDTO expectedOrganizationTemplateDTO = new OrganizationTemplateDTO(
            uuid, TemplateType.WORKFLOW, NAME, DESCRIPTION, CATEGORIES, List.of("slack"), 1, null, null, null, null,
            null, 1, null, false, adminOrganizationTemplateDTO.snapshotDate(), null,
            adminOrganizationTemplateDTO.lastModifiedDate());

        assertThat(organizationTemplateDTOs).containsExactly(expectedOrganizationTemplateDTO);
        assertThat(organizationTemplateFacade.getOrganizationTemplate(uuid)).isEqualTo(expectedOrganizationTemplateDTO);
    }

    @Test
    void testImportPublishedWorkflowTemplate() {
        Source source = createPublishedSource();

        updateDraftWorkflow(source, getDefinition("Lead routing", "draft text"));

        String uuid = publishWorkflow(source);

        Source targetSource = createSource("Target project");

        long projectWorkflowId = projectWorkflowFacade.importWorkflowTemplate(
            targetSource.projectId(), uuid, TemplateSource.ORGANIZATION);

        ProjectWorkflow projectWorkflow = projectWorkflowService.getProjectWorkflow(projectWorkflowId);

        assertThat(projectWorkflow.getProjectId()).isEqualTo(targetSource.projectId());

        Map<String, ?> expectedDefinition = JsonUtils.readMap(getDefinition(NAME, "first text"));

        assertThat(getDefinitionMap(projectWorkflow)).isEqualTo(expectedDefinition);
    }

    @Test
    void testImportPublishedProjectTemplate() {
        Source source = createPublishedSource();

        updateDraftWorkflow(source, getDefinition("Lead routing", "draft text"));

        String uuid = publishProject(source.projectId());

        long projectId = projectFacade.importProjectTemplate(uuid, workspace.getId(), TemplateSource.ORGANIZATION);

        Project project = projectService.getProject(projectId);

        assertThat(project.getName()).isEqualTo(NAME);

        List<ProjectWorkflow> projectWorkflows = projectWorkflowService.getProjectWorkflows(projectId, 1);

        assertThat(projectWorkflows).hasSize(1);

        Map<String, ?> expectedDefinition = JsonUtils.readMap(getDefinition("Lead routing", "first text"));

        assertThat(getDefinitionMap(projectWorkflows.getFirst())).isEqualTo(expectedDefinition);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
        Say "hello"    | "Code project"
        Back\\slash     | "Code project"
        Sales' leads   | 'Code project'
        Plain template | ["Code", "project"].join(" ")
        """)
    void testImportCodeProjectTemplateKeepsTheNameOfItsSource(String templateName, String nameExpression) {
        String source = getCodeProjectSource(nameExpression);

        long projectId = createPublishedCodeProject("Code project", source);

        String uuid = organizationTemplateFacade.publishProject(projectId, templateName, DESCRIPTION, CATEGORIES);

        long importedProjectId = projectFacade.importProjectTemplate(
            uuid, workspace.getId(), TemplateSource.ORGANIZATION);

        Project importedProject = projectService.getProject(importedProjectId);

        assertThat(importedProjectId).isNotEqualTo(projectId);
        assertThat(importedProject.getName()).isEqualTo("Code project");
        assertThat(projectCodeWorkflowFacade.getCodeWorkflowSource(importedProjectId)).isEqualTo(source);
        assertThat(projectWorkflowService.getProjectWorkflows(importedProjectId, 1)).hasSize(1);
    }

    @Test
    void testImportTemplateOfCodeProjectRenamedAfterItsLastPublish() {
        long projectId = createPublishedCodeProject("Code project", getCodeProjectSource("\"Code project\""));

        Project project = projectService.getProject(projectId);

        projectFacade.updateProject(
            ProjectDTO.builder()
                .id(projectId)
                .name("Renamed project")
                .tags(List.of())
                .version(project.getVersion())
                .workspaceId(workspace.getId())
                .build());

        String uuid = publishProject(projectId);

        assertThat(getCodeWorkflowSource(uuid)).isEqualTo(getCodeProjectSource("\"Code project\""));

        long importedProjectId = projectFacade.importProjectTemplate(
            uuid, workspace.getId(), TemplateSource.ORGANIZATION);

        Project importedProject = projectService.getProject(importedProjectId);

        assertThat(importedProject.getName()).isEqualTo("Renamed project");
        assertThat(projectCodeWorkflowFacade.getCodeWorkflowSource(importedProjectId))
            .isEqualTo(getCodeProjectSource("\"Renamed project\""));
    }

    @Test
    void testImportCodeProjectTemplateByNonAdminCreatesNothing() {
        String codeTemplateUuid = publishProject(
            createPublishedCodeProject("Code project", getCodeProjectSource("\"Code project\"")));

        User user = mock(User.class);

        when(user.getId()).thenReturn(USER_ID);
        when(userService.fetchUserByLogin(ADMIN_LOGIN)).thenReturn(Optional.of(user));

        workspaceUserRepository.save(WorkspaceUser.forRole(USER_ID, workspace.getId(), WorkspaceRole.ADMIN));

        long projectCount = projectRepository.count();
        long workflowCount = projectWorkflowRepository.count();

        authenticate(AuthorityConstants.USER);

        assertThat(permissionService.hasWorkspaceScope(workspace.getId(), "PROJECT_CREATE")).isTrue();

        assertThatThrownBy(
            () -> projectFacade.importProjectTemplate(
                codeTemplateUuid, workspace.getId(), TemplateSource.ORGANIZATION))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasStackTraceContaining("ProjectCodeWorkflowInfoSupplierImpl.deployCodeWorkflowSource");

        assertThat(projectRepository.count()).isEqualTo(projectCount);
        assertThat(projectWorkflowRepository.count()).isEqualTo(workflowCount);
    }

    @Test
    void testTenantIsolation() {
        String firstTenantUuid = TenantContext.callWithTenantId(
            OrganizationTemplateIntTestConfiguration.FIRST_TENANT_ID, () -> {
                workspace = workspaceRepository.save(new Workspace("Tenant workspace"));

                String uuid = publishWorkflow(createPublishedSource());

                assertThat(organizationTemplateFacade.getOrganizationTemplates(TemplateType.WORKFLOW, null, null))
                    .extracting(OrganizationTemplateDTO::uuid)
                    .containsExactly(uuid);
                assertThat(fetchContent(uuid, TemplateType.WORKFLOW)).isPresent();

                return uuid;
            });

        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);

        assertThat(
            jdbcTemplate.queryForObject("SELECT COUNT(*) FROM bytechef_acme.organization_template", Integer.class))
                .isEqualTo(1);
        assertThat(
            jdbcTemplate.queryForObject("SELECT COUNT(*) FROM bytechef_globex.organization_template", Integer.class))
                .isZero();

        TenantContext.runWithTenantId(OrganizationTemplateIntTestConfiguration.SECOND_TENANT_ID, () -> {
            workspace = workspaceRepository.save(new Workspace("Other tenant workspace"));

            Source source = createSource("Other tenant project");

            assertThat(organizationTemplateFacade.getOrganizationTemplates(TemplateType.WORKFLOW, null, null))
                .isEmpty();
            assertThat(fetchContent(firstTenantUuid, TemplateType.WORKFLOW)).isEmpty();

            List<ThrowingCallable> calls = List.of(
                () -> organizationTemplateFacade.getOrganizationTemplate(firstTenantUuid),
                () -> organizationTemplateFacade.republishOrganizationTemplate(firstTenantUuid),
                () -> organizationTemplateFacade.unpublishOrganizationTemplate(firstTenantUuid),
                () -> organizationTemplateFacade.updateOrganizationTemplate(
                    firstTenantUuid, NAME, DESCRIPTION, CATEGORIES));

            for (ThrowingCallable call : calls) {
                assertThatThrownBy(call).isInstanceOf(NotFoundException.class);
            }

            assertThatThrownBy(
                () -> projectWorkflowFacade.importWorkflowTemplate(
                    source.projectId(), firstTenantUuid, TemplateSource.ORGANIZATION))
                        .isInstanceOf(ConfigurationException.class)
                        .hasMessageContaining("not found");
        });
    }

    @Test
    void testAuditEventsRecorded() {
        Source source = createPublishedSource();

        String sourceProjectId = String.valueOf(source.projectId());

        persistenceAuditEventRepository.deleteAll();

        String workflowTemplateUuid = publishWorkflow(source);

        assertAuditEvent(
            OrganizationTemplateAuditEvents.ORGANIZATION_TEMPLATE_PUBLISHED, "publishWorkflow",
            Map.of(
                "result", "SUCCESS", "templateUuid", workflowTemplateUuid, "type", "WORKFLOW", "sourceProjectId",
                sourceProjectId));

        String projectTemplateUuid = publishProject(source.projectId());

        assertAuditEvent(
            OrganizationTemplateAuditEvents.ORGANIZATION_TEMPLATE_PUBLISHED, "publishProject",
            Map.of(
                "result", "SUCCESS", "templateUuid", projectTemplateUuid, "type", "PROJECT", "sourceProjectId",
                sourceProjectId));

        Map<String, String> expectedData = Map.of(
            "result", "SUCCESS", "templateUuid", workflowTemplateUuid, "type", "WORKFLOW", "sourceProjectId",
            sourceProjectId);

        publishWorkflow(source);

        assertAuditEvent(
            OrganizationTemplateAuditEvents.ORGANIZATION_TEMPLATE_PUBLISHED, "publishWorkflow", expectedData);

        organizationTemplateFacade.updateOrganizationTemplate(workflowTemplateUuid, NAME, DESCRIPTION, CATEGORIES);

        assertAuditEvent(
            OrganizationTemplateAuditEvents.ORGANIZATION_TEMPLATE_UPDATED, "updateOrganizationTemplate", expectedData);

        organizationTemplateFacade.republishOrganizationTemplate(workflowTemplateUuid);

        assertAuditEvent(
            OrganizationTemplateAuditEvents.ORGANIZATION_TEMPLATE_REPUBLISHED, "republishOrganizationTemplate",
            expectedData);

        organizationTemplateFacade.unpublishOrganizationTemplate(workflowTemplateUuid);

        assertAuditEvent(
            OrganizationTemplateAuditEvents.ORGANIZATION_TEMPLATE_UNPUBLISHED, "unpublishOrganizationTemplate",
            expectedData);

        projectFacade.deleteProject(source.projectId());

        persistenceAuditEventRepository.deleteAll();

        organizationTemplateFacade.unpublishOrganizationTemplate(projectTemplateUuid);

        assertAuditEvent(
            OrganizationTemplateAuditEvents.ORGANIZATION_TEMPLATE_UNPUBLISHED, "unpublishOrganizationTemplate",
            Map.of("result", "SUCCESS", "templateUuid", projectTemplateUuid, "type", "PROJECT"));
    }

    @Test
    void testRefusedCallsAreRecordedInTheAuditLog() {
        Source source = createSource("Lead project");

        persistenceAuditEventRepository.deleteAll();

        assertRefused(() -> publishProject(source.projectId()), NOT_PUBLISHED);

        assertAuditEvent(
            OrganizationTemplateAuditEvents.ORGANIZATION_TEMPLATE_PUBLISHED, "publishProject",
            Map.of(
                "result", "ERROR", "errorClass", ConfigurationException.class.getName(), "type", "PROJECT",
                "sourceProjectId", String.valueOf(source.projectId())));

        assertThatThrownBy(() -> organizationTemplateFacade.unpublishOrganizationTemplate("not-a-uuid"))
            .isInstanceOf(NotFoundException.class);

        assertAuditEvent(
            OrganizationTemplateAuditEvents.ORGANIZATION_TEMPLATE_UNPUBLISHED, "unpublishOrganizationTemplate",
            Map.of(
                "result", "ERROR", "errorClass", NotFoundException.class.getName(), "templateUuid", "not-a-uuid"));

        authenticate(AuthorityConstants.USER);

        assertThatThrownBy(() -> organizationTemplateFacade.unpublishOrganizationTemplate(UNKNOWN_UUID))
            .isInstanceOf(AccessDeniedException.class);

        assertAuditEvent(
            OrganizationTemplateAuditEvents.ORGANIZATION_TEMPLATE_UNPUBLISHED, "unpublishOrganizationTemplate",
            Map.of("result", "DENIED", "templateUuid", UNKNOWN_UUID));
    }

    private String addWorkflow(long projectId, String definition) {
        ProjectWorkflow projectWorkflow = projectWorkflowFacade.addWorkflow(projectId, definition);

        return projectWorkflow.getUuidAsString();
    }

    private static void assertAccessDenied(List<ThrowingCallable> calls) {
        SoftAssertions.assertSoftly(softAssertions -> {
            for (int index = 0; index < calls.size(); index++) {
                softAssertions.assertThatThrownBy(calls.get(index))
                    .as("call %s, skip checks %s", index, AutomationAuthorizationContext.isSkipChecks())
                    .isInstanceOf(AccessDeniedException.class);
            }
        });
    }

    private void assertAuditEvent(String eventType, String methodName, Map<String, String> expectedData) {
        Page<PersistentAuditEvent> page = persistenceAuditEventRepository.findAllFiltered(
            AuditEventFilter.empty(), PageRequest.of(0, 25));

        assertThat(page.getContent()).hasSize(1);

        PersistentAuditEvent persistentAuditEvent = page.getContent()
            .getFirst();

        assertThat(persistentAuditEvent.getEventType()).isEqualTo(eventType);
        assertThat(persistentAuditEvent.getPlatform()).isEqualTo(PlatformType.AUTOMATION);
        assertThat(persistentAuditEvent.getPrincipal()).isEqualTo(ADMIN_LOGIN);

        Map<String, String> data = new HashMap<>(persistentAuditEvent.getData());

        assertThat(data.remove("method")).endsWith("." + methodName);
        assertThat(data).isEqualTo(expectedData);

        persistenceAuditEventRepository.deleteAll();
    }

    private void assertPublishProjectRefused(long projectId, String message) throws IOException {
        long count = organizationTemplateRepository.count();
        List<Path> storedFilePaths = getStoredFilePaths();

        assertRefused(() -> publishProject(projectId), message);

        assertThat(organizationTemplateFacade.getPublishRefusalReason(TemplateType.PROJECT, projectId, null))
            .isEqualTo(message);
        assertThat(organizationTemplateRepository.count()).isEqualTo(count);
        assertThat(getStoredFilePaths()).isEqualTo(storedFilePaths);
    }

    private void assertPublishWorkflowRefused(long projectId, String workflowUuid, String message)
        throws IOException {

        long count = organizationTemplateRepository.count();
        List<Path> storedFilePaths = getStoredFilePaths();

        assertRefused(
            () -> organizationTemplateFacade.publishWorkflow(projectId, workflowUuid, NAME, DESCRIPTION, CATEGORIES),
            message);

        assertThat(organizationTemplateFacade.getPublishRefusalReason(TemplateType.WORKFLOW, projectId, workflowUuid))
            .isEqualTo(message);
        assertThat(organizationTemplateRepository.count()).isEqualTo(count);
        assertThat(getStoredFilePaths()).isEqualTo(storedFilePaths);
    }

    private static void assertRefused(ThrowingCallable call, String message) {
        assertThatThrownBy(call)
            .isInstanceOf(ConfigurationException.class)
            .hasMessage(message);
    }

    private static void authenticate(String authority) {
        SecurityContextHolder.setContext(
            new SecurityContextImpl(
                new UsernamePasswordAuthenticationToken(
                    ADMIN_LOGIN, "n/a", List.of(new SimpleGrantedAuthority(authority)))));
    }

    private long createProject(String projectName) {
        return projectFacade.createProject(
            ProjectDTO.builder()
                .name(projectName)
                .workspaceId(workspace.getId())
                .build());
    }

    private long createPublishedCodeProject(String projectName, Language language) {
        long projectId = createProject(projectName);

        TaskDefinition taskDefinition = mock(TaskDefinition.class);

        when(taskDefinition.getName()).thenReturn("perform_1");

        WorkflowDefinition workflowDefinition = mock(WorkflowDefinition.class);

        when(workflowDefinition.getName()).thenReturn("workflow");
        doReturn(Optional.of(List.of(taskDefinition))).when(workflowDefinition)
            .getTasks();

        saveCodeWorkflowDraft(projectId, "source", language, List.of(workflowDefinition));

        projectFacade.publishProject(projectId, "first", false);

        return projectId;
    }

    private long createPublishedCodeProject(String projectName, String source) {
        long projectId = createProject(projectName);

        projectCodeWorkflowFacade.deployCodeWorkflowSource(projectId, Language.JAVASCRIPT, source);

        projectFacade.publishProject(projectId, "first", false);

        return projectId;
    }

    private static WorkflowDefinition createWorkflowDefinitionWithoutTasks(String name) {
        WorkflowDefinition workflowDefinition = mock(WorkflowDefinition.class);

        when(workflowDefinition.getName()).thenReturn(name);

        return workflowDefinition;
    }

    private Source createPublishedSource() {
        return createPublishedSource("Lead project");
    }

    private Source createPublishedSource(String projectName) {
        Source source = createSource(projectName);

        projectFacade.publishProject(source.projectId(), "first", false);

        return source;
    }

    private Source createSource(String projectName) {
        long projectId = createProject(projectName);

        return new Source(projectId, addWorkflow(projectId, getDefinition("Lead routing", "first text")));
    }

    private void deleteAll() {
        AGENT_PROJECT_IDS.clear();

        organizationTemplateRepository.deleteAll();
        projectCodeWorkflowRepository.deleteAll();
        codeWorkflowContainerRepository.deleteAll();
        projectWorkflowRepository.deleteAll();
        projectRepository.deleteAll();

        for (Workflow workflow : workflowCrudRepository.findAll()) {
            workflowCrudRepository.deleteById(workflow.getId());
        }

        workspaceUserRepository.deleteAll();
        workspaceRepository.deleteAll();
        persistenceAuditEventRepository.deleteAll();
    }

    private Optional<OrganizationTemplateContentDTO> fetchContent(String uuid, TemplateType type) {
        return organizationTemplateReader.fetchOrganizationTemplateContent(UUID.fromString(uuid), type);
    }

    private List<ThrowingCallable> getAdminCalls(Source source, String uuid) {
        long projectId = source.projectId();
        String workflowUuid = source.workflowUuid();

        return List.of(
            () -> organizationTemplateFacade.fetchOrganizationTemplateBySource(
                TemplateType.WORKFLOW, projectId, workflowUuid),
            () -> organizationTemplateFacade.getPublishRefusalReason(TemplateType.WORKFLOW, projectId, workflowUuid),
            () -> organizationTemplateFacade.publishProject(projectId, NAME, DESCRIPTION, CATEGORIES),
            () -> organizationTemplateFacade.publishWorkflow(projectId, workflowUuid, NAME, DESCRIPTION, CATEGORIES),
            () -> organizationTemplateFacade.republishOrganizationTemplate(uuid),
            () -> organizationTemplateFacade.unpublishOrganizationTemplate(uuid),
            () -> organizationTemplateFacade.updateOrganizationTemplate(uuid, "Changed", DESCRIPTION, CATEGORIES));
    }

    private List<ThrowingCallable> getAllCalls(Source source, String uuid) {
        List<ThrowingCallable> readCalls = List.of(
            () -> organizationTemplateFacade.getOrganizationTemplate(uuid),
            () -> organizationTemplateFacade.getOrganizationTemplates(TemplateType.WORKFLOW, null, null),
            () -> fetchContent(uuid, TemplateType.WORKFLOW));

        return Stream.concat(readCalls.stream(), getAdminCalls(source, uuid).stream())
            .toList();
    }

    private static String getDefinition(String label, String text) {
        String definition = """
            {
              "label": "$label",
              "description": "Workflow description",
              "inputs": [{"name": "channel", "type": "string"}],
              "triggers": [],
              "tasks": [
                {"name": "slack_1", "type": "slack/v1/sendMessage", "parameters": {"text": "$text"}}
              ]
            }
            """;

        return definition.replace("$label", label)
            .replace("$text", text);
    }

    private Map<String, ?> getDefinitionMap(ProjectWorkflow projectWorkflow) {
        Workflow workflow = workflowService.getWorkflow(projectWorkflow.getWorkflowId());

        return JsonUtils.readMap(workflow.getDefinition());
    }

    private Throwable getConcurrentFailure(Runnable firstChange, Runnable secondChange) throws Exception {
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            Future<Throwable> future = transactionTemplate.execute(transactionStatus -> {
                firstChange.run();

                Future<Throwable> secondFailure = executorService.submit(() -> {
                    authenticate(AuthorityConstants.ADMIN);

                    try {
                        secondChange.run();

                        return null;
                    } catch (RuntimeException exception) {
                        return exception;
                    } finally {
                        SecurityContextHolder.clearContext();
                    }
                });

                waitForBlockedTransaction(jdbcTemplate);

                return secondFailure;
            });

            return Objects.requireNonNull(future)
                .get(30, TimeUnit.SECONDS);
        }
    }

    private static String getCodeProjectSource(String nameExpression) {
        String source = """
            ({name: $name, version: "1", workflows: [{name: "lead_workflow", label: "Leads", tasks: [
              {name: "my_task", label: "My Task", perform: function() { return "hello"; }}]}]})
            """;

        return source.replace("$name", nameExpression);
    }

    private String getCodeWorkflowSource(String uuid) {
        return getProjectTemplateEntries(uuid).get(CODE_WORKFLOW_ENTRY_NAME);
    }

    private String getCodeWorkflowUuid(long projectId) {
        List<ProjectWorkflow> projectWorkflows = projectWorkflowService.getProjectWorkflows(projectId, 1);

        assertThat(projectWorkflows).hasSize(1);

        ProjectWorkflow projectWorkflow = projectWorkflows.getFirst();

        Workflow workflow = workflowService.getWorkflow(projectWorkflow.getWorkflowId());

        assertThat(workflow.getDefinition()).contains("codeWorkflow/v1/perform", "codeWorkflowContainerUuid");

        return projectWorkflow.getUuidAsString();
    }

    private static String getDefinitionWithTask(String task) {
        String definition = """
            {"label": "Code", "triggers": [], "tasks": [$task]}
            """;

        return definition.replace("$task", task);
    }

    private static List<String> getNestedPerformTaskDefinitions() {
        String loopTask = """
            {"name": "loop_1", "type": "loop/v1", "parameters": {"items": [1], "iteratee": [$task]}}
            """;
        String branchTask = """
            {
              "name": "branch_1",
              "type": "branch/v1",
              "parameters": {"expression": "a", "cases": [{"key": "a", "tasks": [$task]}], "default": []}
            }
            """;

        String branchWithoutTasksTask = """
            {
              "name": "branch_1",
              "type": "branch/v1",
              "parameters": {"expression": "a", "cases": [{"key": "a"}, {"key": "b", "tasks": [$task]}]}
            }
            """;
        String forkJoinTask = """
            {"name": "forkJoin_1", "type": "fork-join/v1", "parameters": {"branches": [[], [$task]]}}
            """;
        String parallelTask = """
            {"name": "parallel_1", "type": "parallel/v1", "parameters": {"tasks": [$task]}}
            """;
        String surroundedTask = """
            {"name": "logger_1", "type": "logger/v1/info", "$position": [$task]}
            """;

        String nestedLoopTask = loopTask.replace("$task", PERFORM_TASK);
        String nestedBranchTask = branchTask.replace("$task", PERFORM_TASK);

        return Stream.of(
            nestedLoopTask, nestedBranchTask, branchTask.replace("$task", nestedLoopTask),
            branchWithoutTasksTask.replace("$task", PERFORM_TASK), forkJoinTask.replace("$task", PERFORM_TASK),
            parallelTask.replace("$task", PERFORM_TASK),
            surroundedTask.replace("$position", "pre")
                .replace("$task", PERFORM_TASK),
            surroundedTask.replace("$position", "post")
                .replace("$task", PERFORM_TASK),
            surroundedTask.replace("$position", "finalize")
                .replace("$task", PERFORM_TASK))
            .map(OrganizationTemplateFacadeIntTest::getDefinitionWithTask)
            .toList();
    }

    private static List<Path> getStoredFilePaths() throws IOException {
        try (Stream<Path> paths = Files.walk(tempDirPath)) {
            return paths.filter(Files::isRegularFile)
                .sorted()
                .toList();
        }
    }

    private ProjectWorkflow getDraftProjectWorkflow(Source source) {
        return projectWorkflowService.getLastProjectWorkflow(source.projectId(), source.workflowUuid());
    }

    private Map<String, String> getProjectTemplateEntries(String uuid) {
        OrganizationTemplateContentDTO organizationTemplateContentDTO = fetchContent(uuid, TemplateType.PROJECT)
            .orElseThrow();

        return readEntries(organizationTemplateContentDTO.data());
    }

    private OrganizationTemplate getSingleOrganizationTemplate() {
        List<OrganizationTemplate> organizationTemplates = organizationTemplateRepository.findAll();

        assertThat(organizationTemplates).hasSize(1);

        return organizationTemplates.getFirst();
    }

    private List<String> getTemplateNames(String query, String category) {
        return organizationTemplateFacade.getOrganizationTemplates(TemplateType.WORKFLOW, query, category)
            .stream()
            .map(OrganizationTemplateDTO::name)
            .toList();
    }

    private String getTemplateWorkflowDefinition(String uuid, String workflowUuid) {
        OrganizationTemplateContentDTO organizationTemplateContentDTO = fetchContent(uuid, TemplateType.WORKFLOW)
            .orElseThrow();

        Map<String, String> entries = readEntries(organizationTemplateContentDTO.data());

        assertThat(entries).containsOnlyKeys("template.json", "workflow-" + workflowUuid + ".json");

        return entries.get("workflow-" + workflowUuid + ".json");
    }

    private String publishProject(long projectId) {
        return organizationTemplateFacade.publishProject(projectId, NAME, DESCRIPTION, CATEGORIES);
    }

    private String publishWorkflow(Source source) {
        return organizationTemplateFacade.publishWorkflow(
            source.projectId(), source.workflowUuid(), NAME, DESCRIPTION, CATEGORIES);
    }

    private static Map<String, String> readEntries(byte[] data) {
        Map<String, String> entries = new HashMap<>();

        try (ZipInputStream zipInputStream = new ZipInputStream(new ByteArrayInputStream(data))) {
            ZipEntry zipEntry = zipInputStream.getNextEntry();

            while (zipEntry != null) {
                entries.put(zipEntry.getName(), new String(zipInputStream.readAllBytes(), StandardCharsets.UTF_8));

                zipEntry = zipInputStream.getNextEntry();
            }
        } catch (IOException ioException) {
            throw new UncheckedIOException(ioException);
        }

        return entries;
    }

    private void saveCodeWorkflowDraft(long projectId, String source) {
        saveCodeWorkflowDraft(projectId, source, Language.JAVASCRIPT, List.of());
    }

    private void saveCodeWorkflowDraft(
        long projectId, String source, Language language, List<WorkflowDefinition> workflowDefinitions) {

        ProjectDefinition projectDefinition = mock(ProjectDefinition.class);

        when(projectDefinition.getName()).thenReturn("Code project");
        when(projectDefinition.getVersion()).thenReturn("1");
        when(projectDefinition.getWorkflows()).thenReturn(workflowDefinitions);

        projectCodeWorkflowDraftFacade.saveDraft(
            projectService.getProject(projectId), projectDefinition, source.getBytes(StandardCharsets.UTF_8),
            language);
    }

    private void updateDraftWorkflow(Source source, String definition) {
        ProjectWorkflow draftProjectWorkflow = getDraftProjectWorkflow(source);

        Workflow workflow = workflowService.getWorkflow(draftProjectWorkflow.getWorkflowId());

        workflowService.update(workflow.getId(), definition, workflow.getVersion());
    }

    private static void waitForBlockedTransaction(JdbcTemplate jdbcTemplate) {
        Instant deadline = Instant.now()
            .plus(Duration.ofSeconds(30));

        while (Instant.now()
            .isBefore(deadline)) {

            Integer blockedCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pg_locks WHERE NOT granted", Integer.class);

            if (blockedCount != null && blockedCount > 0) {
                return;
            }

            Thread.onSpinWait();
        }

        throw new IllegalStateException("The second change did not wait for the first one");
    }

    private record InvalidDetails(String name, String description, String message) {
    }

    private record Source(long projectId, String workflowUuid) {
    }

    @Import({
        CodeWorkflowContainerFacadeImpl.class, CodeWorkflowContainerServiceImpl.class,
        OrganizationTemplateAuditMapper.class, OrganizationTemplateFacadeImpl.class,
        OrganizationTemplateReaderImpl.class, OrganizationTemplateServiceImpl.class,
        ProjectCodeWorkflowDraftFacadeImpl.class, ProjectCodeWorkflowFacadeImpl.class,
        ProjectCodeWorkflowInfoSupplierImpl.class,
        ProjectCodeWorkflowServiceImpl.class, ProjectPermissionScopeProvider.class,
        WorkflowPermissionScopeProvider.class
    })
    @TestConfiguration
    static class Config {

        @Bean
        ProjectContentContributor agentProjectContentContributor() {
            ProjectContentContributor projectContentContributor = mock(ProjectContentContributor.class);

            when(projectContentContributor.getContentDirectory()).thenReturn("agents/");
            when(projectContentContributor.exportProjectContent(anyLong(), anyInt()))
                .thenAnswer(invocation -> AGENT_PROJECT_IDS.contains(invocation.<Long>getArgument(0))
                    ? Map.of(AGENT_ENTRY_NAME, getAgentContent(invocation.getArgument(1))) : Map.of());

            return projectContentContributor;
        }

        @Bean
        CodeWorkflowFileStorage codeWorkflowFileStorage() {
            return new CodeWorkflowFileStorageImpl(new FilesystemFileStorageService(tempDirPath.toString()));
        }

        @Bean
        OrganizationTemplateFileStorage organizationTemplateFileStorage() {
            return new OrganizationTemplateFileStorageImpl(new FilesystemFileStorageService(tempDirPath.toString()));
        }

        private static byte[] getAgentContent(int projectVersion) {
            String content = AGENT_CONTENT.formatted(projectVersion);

            return content.getBytes(StandardCharsets.UTF_8);
        }
    }
}

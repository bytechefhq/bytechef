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

package com.bytechef.automation.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.context.NestedTestConfiguration.EnclosingConfiguration.OVERRIDE;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.repository.WorkflowCrudRepository;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.automation.configuration.config.ProjectIntTestConfiguration;
import com.bytechef.automation.configuration.config.ProjectIntTestConfigurationSharedMocks;
import com.bytechef.automation.configuration.config.TestOwnerContributors;
import com.bytechef.automation.configuration.contributor.ProjectContentChangeChecker;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.dto.DeployProjectResultDTO;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.exception.ProjectDeploymentErrorType;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade.DeployedProject;
import com.bytechef.automation.configuration.listener.ProjectDeploymentChange;
import com.bytechef.automation.configuration.listener.ProjectDeploymentChangeListener;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwner;
import com.bytechef.automation.configuration.repository.ProjectDeploymentRepository;
import com.bytechef.automation.configuration.repository.ProjectDeploymentWorkflowRepository;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.ProjectWorkflowRepository;
import com.bytechef.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.automation.configuration.util.ProjectDeploymentFacadeHelper;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.category.repository.CategoryRepository;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.tag.domain.Tag;
import com.bytechef.platform.tag.repository.TagRepository;
import com.bytechef.platform.workflow.execution.facade.TriggerLifecycleFacade;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.NestedTestConfiguration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = ProjectIntTestConfiguration.class, properties = "bytechef.workflow.repository.jdbc.enabled=true")
@Import({
    PostgreSQLContainerConfiguration.class, ProjectDeploymentChangeListenerIntTest.RecordingListenerConfiguration.class
})
@ProjectIntTestConfigurationSharedMocks
@WithMockUser(username = "admin@localhost.com", authorities = AuthorityConstants.ADMIN)
class ProjectDeploymentChangeListenerIntTest {

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ComponentDefinitionService componentDefinitionService;

    @Autowired
    private JobFacade jobFacade;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    @Autowired
    private PrincipalJobService principalJobService;

    @Autowired
    private ObjectProvider<ProjectContentChangeChecker> projectContentChangeCheckerProvider;

    @Autowired
    private ProjectDeploymentFacade projectDeploymentFacade;

    @Autowired
    private ProjectDeploymentFacadeHelper projectDeploymentFacadeHelper;

    @Autowired
    private ProjectDeploymentRepository projectDeploymentRepository;

    @Autowired
    private ProjectDeploymentWorkflowRepository projectDeploymentWorkflowRepository;

    @Autowired
    private ProjectFacade projectFacade;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectWorkflowFacade projectWorkflowFacade;

    @Autowired
    private ProjectWorkflowRepository projectWorkflowRepository;

    @Autowired
    private ObjectProvider<RecordingProjectDeploymentChangeListener> recordingListenerProvider;

    @Autowired
    private TagRepository tagRepository;

    @Autowired
    private TestOwnerContributors testOwnerContributors;

    @Autowired
    private TriggerDefinitionService triggerDefinitionService;

    @Autowired
    private TriggerLifecycleFacade triggerLifecycleFacade;

    @Autowired
    private WorkflowCrudRepository workflowRepository;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    private long workspaceId;

    @BeforeEach
    void beforeEach() {
        Workspace workspace = workspaceRepository.save(new Workspace("test"));

        workspaceId = Objects.requireNonNull(workspace.getId());

        recordingListenerProvider.ifAvailable(RecordingProjectDeploymentChangeListener::reset);

        when(principalJobService.getJobIds(any(), any(), any(), any(), any(), any(), anyBoolean(), anyInt()))
            .thenReturn(Page.empty());
        when(componentDefinitionService.fetchComponentDefinition(anyString(), anyInt()))
            .thenReturn(Optional.of(mock(ComponentDefinition.class)));
        when(triggerDefinitionService.getTriggerDefinition(anyString(), anyInt(), anyString()))
            .thenThrow(new IllegalArgumentException("Trigger definition not found"));
    }

    @AfterEach
    void afterEach() {
        projectDeploymentWorkflowRepository.deleteAll();
        projectWorkflowRepository.deleteAll();
        projectDeploymentRepository.deleteAll();
        projectRepository.deleteAll();

        for (Workflow workflow : workflowRepository.findAll()) {
            workflowRepository.deleteById(workflow.getId());
        }

        workspaceRepository.deleteAll();
        categoryRepository.deleteAll();
        tagRepository.deleteAll();
    }

    @Test
    void testListenerIsCalledOnEveryWritePath() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspaceId);

        long projectId = Objects.requireNonNull(projectDTO.id());

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacadeHelper.createProjectDeployment(
            workspaceId, projectDTO);

        long projectDeploymentId = Objects.requireNonNull(projectDeploymentDTO.id());

        assertCalls(
            new ProjectDeploymentChange(projectId, null, Environment.DEVELOPMENT, null, 1),
            new ProjectDeploymentChange(projectId, projectDeploymentId, Environment.DEVELOPMENT, null, 1));

        projectDeploymentFacade.updateProjectDeployment(projectDeploymentDTO);

        assertCalls(new ProjectDeploymentChange(projectId, projectDeploymentId, Environment.DEVELOPMENT, 1, 1));

        projectFacade.publishProject(projectId, "second", false);

        projectDeploymentFacade.changeProjectDeploymentVersion(projectDeploymentId, 2);

        assertCalls(new ProjectDeploymentChange(projectId, projectDeploymentId, Environment.DEVELOPMENT, 1, 2));

        projectDeploymentFacade.changeProjectDeploymentVersion(projectDeploymentId, 1);

        assertCalls(new ProjectDeploymentChange(projectId, projectDeploymentId, Environment.DEVELOPMENT, 2, 1));
    }

    @Test
    void testListenerIsCalledWhenAProjectIsDeployedToDevelopment() {
        long projectId = createPublishedProject();

        long projectDeploymentId = deployProject(projectId, null);

        assertCalls(
            new ProjectDeploymentChange(projectId, null, Environment.DEVELOPMENT, null, 1),
            new ProjectDeploymentChange(projectId, projectDeploymentId, Environment.DEVELOPMENT, null, 1));

        deployProject(projectId, projectDeploymentId);

        assertCalls(new ProjectDeploymentChange(projectId, projectDeploymentId, Environment.DEVELOPMENT, 1, 1));

        projectFacade.publishProject(projectId, "second", false);

        deployProject(projectId, projectDeploymentId);

        assertCalls(new ProjectDeploymentChange(projectId, projectDeploymentId, Environment.DEVELOPMENT, 1, 2));
    }

    @Test
    void testListenerGetsTheStoredEnvironment() {
        long projectId = createPublishedProject();

        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            projectId, 1, Environment.PRODUCTION, "name", null);

        long projectDeploymentId = deployedProject.projectDeploymentId();

        assertCalls(
            new ProjectDeploymentChange(projectId, null, Environment.PRODUCTION, null, 1),
            new ProjectDeploymentChange(projectId, projectDeploymentId, Environment.PRODUCTION, null, 1));

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacade.getProjectDeployment(projectDeploymentId);

        projectDeploymentFacade.updateProjectDeployment(
            ProjectDeploymentDTO.builder()
                .environment(Environment.DEVELOPMENT)
                .id(projectDeploymentId)
                .name("name")
                .projectDeploymentWorkflows(projectDeploymentDTO.projectDeploymentWorkflows())
                .projectId(projectId)
                .projectVersion(1)
                .version(projectDeploymentDTO.version())
                .build());

        assertCalls(new ProjectDeploymentChange(projectId, projectDeploymentId, Environment.PRODUCTION, 1, 1));
    }

    @Test
    void testListenerCanRefuse() {
        ProjectDeploymentDTO projectDeploymentDTO = createRunningProjectDeployment();

        long projectDeploymentId = Objects.requireNonNull(projectDeploymentDTO.id());
        long projectId = Objects.requireNonNull(projectDeploymentDTO.projectId());

        projectFacade.publishProject(projectId, "second", false);

        StoredProjectDeployment storedProjectDeployment = getStoredProjectDeployment(projectDeploymentId);

        clearInvocations(triggerLifecycleFacade);

        RecordingProjectDeploymentChangeListener recordingListener = recordingListenerProvider.getObject();

        recordingListener.failBeforeChange();

        assertRefused(() -> projectDeploymentFacade.changeProjectDeploymentVersion(projectDeploymentId, 2));
        assertRefused(() -> deployProject(projectId, projectDeploymentId));

        assertThat(getStoredProjectDeployment(projectDeploymentId)).isEqualTo(storedProjectDeployment);

        verifyNoInteractions(triggerLifecycleFacade);
    }

    @Test
    void testListenerCanRefuseANewDeployment() {
        long projectId = createPublishedProject();
        long tagCount = tagRepository.count();

        RecordingProjectDeploymentChangeListener recordingListener = recordingListenerProvider.getObject();

        recordingListener.failBeforeChange();

        ProjectDeploymentDTO projectDeploymentDTO = ProjectDeploymentDTO.builder()
            .environment(Environment.DEVELOPMENT)
            .name("name")
            .projectDeploymentWorkflows(List.of())
            .projectId(projectId)
            .projectVersion(1)
            .tags(List.of(new Tag("new tag")))
            .build();

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            assertRefused(() -> projectDeploymentFacade.createProjectDeployment(projectDeploymentDTO));

            assertThat(projectDeploymentRepository.count()).isZero();
            assertThat(tagRepository.count()).isEqualTo(tagCount);

            transactionStatus.setRollbackOnly();
        });

        assertRefused(() -> deployProject(projectId, null));

        assertThat(projectDeploymentRepository.count()).isZero();
    }

    @Test
    void testFailureInAfterCallRollsBack() {
        ProjectDeploymentDTO projectDeploymentDTO = createRunningProjectDeployment();

        long projectDeploymentId = Objects.requireNonNull(projectDeploymentDTO.id());
        long projectId = Objects.requireNonNull(projectDeploymentDTO.projectId());

        ProjectWorkflow draftProjectWorkflow = getProjectWorkflow(projectId, 2);

        String draftWorkflowId = draftProjectWorkflow.getWorkflowId();

        ProjectWorkflowDTO projectWorkflowDTO = projectWorkflowFacade.getProjectWorkflow(draftWorkflowId);

        projectWorkflowFacade.updateWorkflow(draftWorkflowId, """
            {"label": "Test Workflow", "description": "changed",
             "triggers": [{"label": "Schedule", "name": "trigger_1", "type": "schedule/v1/schedule"}],
             "tasks": []}""", projectWorkflowDTO.getVersion());

        projectFacade.publishProject(projectId, "second", false);

        StoredProjectDeployment storedProjectDeployment = getStoredProjectDeployment(projectDeploymentId);

        RecordingProjectDeploymentChangeListener recordingListener = recordingListenerProvider.getObject();

        recordingListener.reset();
        recordingListener.failAfterChange();

        clearInvocations(jobFacade, triggerLifecycleFacade);

        assertRefused(() -> projectDeploymentFacade.changeProjectDeploymentVersion(projectDeploymentId, 2));

        assertThat(getStoredProjectDeployment(projectDeploymentId)).isEqualTo(storedProjectDeployment);
        verifyNoInteractions(jobFacade, triggerLifecycleFacade);

        assertRefused(() -> deployProject(projectId, projectDeploymentId));

        assertThat(getStoredProjectDeployment(projectDeploymentId)).isEqualTo(storedProjectDeployment);
        verifyNoInteractions(jobFacade, triggerLifecycleFacade);

        assertThat(recordingListener.getAfterChanges()).hasSize(2);
    }

    @Test
    void testFailureInAfterCallRollsBackANewDeployment() {
        long projectId = createPublishedProject();

        RecordingProjectDeploymentChangeListener recordingListener = recordingListenerProvider.getObject();

        recordingListener.failAfterChange();

        assertRefused(
            () -> projectDeploymentFacade.deployProject(projectId, 1, Environment.PRODUCTION, "name", null));
        assertRefused(() -> deployProject(projectId, null));

        assertThat(projectDeploymentRepository.count()).isZero();
        assertThat(projectDeploymentWorkflowRepository.count()).isZero();
    }

    @Test
    void testAfterCallSeesTheChangeAndCanWaitForTheCommit() {
        long projectId = createPublishedProject();

        long deployedProjectDeploymentId = deployProject(projectId, null);

        projectFacade.publishProject(projectId, "second", false);

        List<String> events = new ArrayList<>();

        RecordingProjectDeploymentChangeListener recordingListener = recordingListenerProvider.getObject();

        recordingListener.runAfterChange(change -> {
            long projectDeploymentId = Objects.requireNonNull(change.projectDeploymentId());

            ProjectDeployment projectDeployment = getProjectDeployment(projectDeploymentId);

            events.add("version " + projectDeployment.getProjectVersion());

            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

                @Override
                public void afterCommit() {
                    events.add("committed");
                }
            });
        });

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            deployProject(projectId, deployedProjectDeploymentId);

            assertThat(events).containsExactly("version 2");
        });

        assertThat(events).containsExactly("version 2", "committed");
    }

    @ParameterizedTest
    @EnumSource(ProjectDeploymentOwner.class)
    void testFeatureOwnedDeploymentsAreSkipped(ProjectDeploymentOwner projectDeploymentOwner) {
        long projectId = createPublishedProject();

        DeployedProject deployedProject = projectDeploymentFacade.deployProject(
            projectId, 1, Environment.DEVELOPMENT, "name", null);

        long projectDeploymentId = deployedProject.projectDeploymentId();

        testOwnerContributors.addDeploymentId(projectDeploymentOwner, projectDeploymentId);

        projectFacade.publishProject(projectId, "second", false);

        RecordingProjectDeploymentChangeListener recordingListener = recordingListenerProvider.getObject();

        recordingListener.reset();

        projectDeploymentFacade.changeProjectDeploymentVersion(projectDeploymentId, 2);

        ProjectDeployment projectDeployment = getProjectDeployment(projectDeploymentId);

        assertThat(projectDeployment.getProjectVersion()).isEqualTo(2);
        assertThat(recordingListener.getBeforeChanges()).isEmpty();
        assertThat(recordingListener.getAfterChanges()).isEmpty();
    }

    @Test
    void testContentOnlyChangeCountsAsUnpublished() {
        long projectId = createPublishedProject();

        ProjectContentChangeChecker projectContentChangeChecker = projectContentChangeCheckerProvider.getObject();

        when(projectContentChangeChecker.hasUnpublishedChanges(projectId, 2, 1)).thenReturn(true);

        assertThatThrownBy(() -> deployProject(projectId, null))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                configurationException -> assertThat(configurationException.getErrorKey())
                    .isEqualTo(ProjectDeploymentErrorType.UNPUBLISHED_CHANGES.getErrorKey()));

        assertThat(projectDeploymentRepository.count()).isZero();

        when(projectContentChangeChecker.hasUnpublishedChanges(projectId, 2, 1)).thenReturn(false);

        deployProject(projectId, null);

        assertThat(projectDeploymentRepository.count()).isEqualTo(1);
    }

    private void assertCalls(ProjectDeploymentChange change) {
        assertCalls(change, change);
    }

    private void assertCalls(ProjectDeploymentChange beforeChange, ProjectDeploymentChange afterChange) {
        RecordingProjectDeploymentChangeListener recordingListener = recordingListenerProvider.getObject();

        assertThat(recordingListener.getBeforeChanges()).containsExactly(beforeChange);
        assertThat(recordingListener.getAfterChanges()).containsExactly(afterChange);

        recordingListener.reset();
    }

    private static void assertRefused(ThrowingCallable throwingCallable) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("refused");
    }

    private long createPublishedProject() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspaceId);

        projectDeploymentFacadeHelper.addTestWorkflow(projectDTO);

        long projectId = Objects.requireNonNull(projectDTO.id());

        projectFacade.publishProject(projectId, "first", false);

        return projectId;
    }

    private ProjectDeploymentDTO createRunningProjectDeployment() {
        ProjectDTO projectDTO = projectDeploymentFacadeHelper.createProject(workspaceId);

        ProjectDeploymentDTO projectDeploymentDTO = projectDeploymentFacadeHelper.createProjectDeploymentWithTriggers(
            workspaceId, projectDTO);

        projectDeploymentFacade.enableProjectDeployment(Objects.requireNonNull(projectDeploymentDTO.id()), true);

        return projectDeploymentDTO;
    }

    private long deployProject(long projectId, @Nullable Long projectDeploymentId) {
        DeployProjectResultDTO deployProjectResultDTO = projectDeploymentFacade.deployProject(
            projectId, projectDeploymentId, List.of(), List.of(), Map.of());

        return Objects.requireNonNull(deployProjectResultDTO.projectDeploymentId());
    }

    private ProjectDeployment getProjectDeployment(long projectDeploymentId) {
        return projectDeploymentRepository.findById(projectDeploymentId)
            .orElseThrow();
    }

    private ProjectWorkflow getProjectWorkflow(long projectId, int projectVersion) {
        List<ProjectWorkflow> projectWorkflows = projectWorkflowRepository.findAllByProjectIdAndProjectVersion(
            projectId, projectVersion);

        return projectWorkflows.getFirst();
    }

    private StoredProjectDeployment getStoredProjectDeployment(long projectDeploymentId) {
        ProjectDeployment projectDeployment = getProjectDeployment(projectDeploymentId);

        List<StoredProjectDeploymentWorkflow> storedProjectDeploymentWorkflows = projectDeploymentWorkflowRepository
            .findAllByProjectDeploymentId(projectDeploymentId)
            .stream()
            .map(StoredProjectDeploymentWorkflow::of)
            .toList();

        return new StoredProjectDeployment(
            projectDeployment.getProjectVersion(), projectDeployment.isEnabled(), projectDeployment.getVersion(),
            storedProjectDeploymentWorkflows);
    }

    @Nested
    @NestedTestConfiguration(OVERRIDE)
    @SpringBootTest(
        classes = ProjectIntTestConfiguration.class, properties = "bytechef.workflow.repository.jdbc.enabled=true")
    @Import(PostgreSQLContainerConfiguration.class)
    @ProjectIntTestConfigurationSharedMocks
    @WithMockUser(username = "admin@localhost.com", authorities = AuthorityConstants.ADMIN)
    class WithoutListeners {

        @Autowired
        private ObjectProvider<ProjectDeploymentChangeListener> projectDeploymentChangeListenerProvider;

        @Test
        void testWithoutListenersNothingChanges() {
            assertThat(projectDeploymentChangeListenerProvider.stream()).isEmpty();
            assertThat(projectContentChangeCheckerProvider.stream()).isEmpty();

            ProjectDeploymentDTO projectDeploymentDTO = createRunningProjectDeployment();

            long projectDeploymentId = Objects.requireNonNull(projectDeploymentDTO.id());
            long projectId = Objects.requireNonNull(projectDeploymentDTO.projectId());

            ProjectWorkflow firstProjectWorkflow = getProjectWorkflow(projectId, 1);

            projectFacade.publishProject(projectId, "second", false);

            ProjectWorkflow secondProjectWorkflow = getProjectWorkflow(projectId, 2);

            String firstWorkflowId = firstProjectWorkflow.getWorkflowId();
            String secondWorkflowId = secondProjectWorkflow.getWorkflowId();

            clearInvocations(triggerLifecycleFacade);

            projectDeploymentFacade.changeProjectDeploymentVersion(projectDeploymentId, 2);

            StoredProjectDeployment storedProjectDeployment = getStoredProjectDeployment(projectDeploymentId);

            assertThat(storedProjectDeployment.projectVersion()).isEqualTo(2);
            assertThat(storedProjectDeployment.enabled()).isTrue();
            assertThat(storedProjectDeployment.workflows())
                .extracting(StoredProjectDeploymentWorkflow::workflowId, StoredProjectDeploymentWorkflow::enabled)
                .containsExactly(tuple(secondWorkflowId, true));

            verify(triggerLifecycleFacade).executeTriggerDisable(
                eq(firstWorkflowId), any(), any(), any(), any());
            verify(triggerLifecycleFacade).executeTriggerEnable(
                eq(secondWorkflowId), any(), any(), any(), any(), any(), anyLong());

            deployProject(projectId, projectDeploymentId);

            storedProjectDeployment = getStoredProjectDeployment(projectDeploymentId);

            assertThat(storedProjectDeployment.projectVersion()).isEqualTo(2);
            assertThat(storedProjectDeployment.enabled()).isFalse();
        }
    }

    static class RecordingListenerConfiguration {

        @Bean
        ProjectContentChangeChecker projectContentChangeChecker() {
            return mock(ProjectContentChangeChecker.class);
        }

        @Bean
        RecordingProjectDeploymentChangeListener recordingProjectDeploymentChangeListener() {
            return new RecordingProjectDeploymentChangeListener();
        }
    }

    static class RecordingProjectDeploymentChangeListener implements ProjectDeploymentChangeListener {

        private final List<ProjectDeploymentChange> afterChanges = new ArrayList<>();
        private final List<ProjectDeploymentChange> beforeChanges = new ArrayList<>();
        private Consumer<ProjectDeploymentChange> afterChangeConsumer = change -> {};
        private Consumer<ProjectDeploymentChange> beforeChangeConsumer = change -> {};

        @Override
        public void onBeforeProjectDeploymentChange(ProjectDeploymentChange change) {
            beforeChanges.add(change);

            beforeChangeConsumer.accept(change);
        }

        @Override
        public void onProjectDeploymentChanged(ProjectDeploymentChange change) {
            afterChanges.add(change);

            afterChangeConsumer.accept(change);
        }

        private void failAfterChange() {
            afterChangeConsumer = change -> refuse();
        }

        private void failBeforeChange() {
            beforeChangeConsumer = change -> refuse();
        }

        private List<ProjectDeploymentChange> getAfterChanges() {
            return afterChanges;
        }

        private List<ProjectDeploymentChange> getBeforeChanges() {
            return beforeChanges;
        }

        private void reset() {
            afterChanges.clear();
            beforeChanges.clear();

            afterChangeConsumer = change -> {};
            beforeChangeConsumer = change -> {};
        }

        private void runAfterChange(Consumer<ProjectDeploymentChange> consumer) {
            afterChangeConsumer = consumer;
        }

        private static void refuse() {
            throw new IllegalStateException("refused");
        }
    }

    private record StoredProjectDeployment(
        int projectVersion, boolean enabled, int version, List<StoredProjectDeploymentWorkflow> workflows) {
    }

    private record StoredProjectDeploymentWorkflow(long id, String workflowId, boolean enabled, int version) {

        private static StoredProjectDeploymentWorkflow of(ProjectDeploymentWorkflow projectDeploymentWorkflow) {
            return new StoredProjectDeploymentWorkflow(
                Objects.requireNonNull(projectDeploymentWorkflow.getId()), projectDeploymentWorkflow.getWorkflowId(),
                projectDeploymentWorkflow.isEnabled(), projectDeploymentWorkflow.getVersion());
        }
    }
}

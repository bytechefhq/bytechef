/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.configuration.domain.ProjectCodeWorkflow;
import com.bytechef.ee.automation.configuration.dto.CodeWorkflowSourceDTO;
import com.bytechef.ee.automation.configuration.exception.CodeWorkflowErrorType;
import com.bytechef.ee.automation.configuration.service.ProjectCodeWorkflowService;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer.Language;
import com.bytechef.ee.platform.codeworkflow.configuration.facade.CodeWorkflowContainerFacade;
import com.bytechef.ee.platform.codeworkflow.configuration.facade.CodeWorkflowContainerFacade.CodeWorkflowReconciliation;
import com.bytechef.ee.platform.codeworkflow.configuration.service.CodeWorkflowContainerService;
import com.bytechef.ee.platform.codeworkflow.file.storage.CodeWorkflowFileStorage;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.tag.service.TagService;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.stubbing.Answer;
import org.springframework.cache.CacheManager;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.InvalidDataAccessResourceUsageException;
import org.springframework.dao.OptimisticLockingFailureException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ProjectCodeWorkflowFacadeSourceTest {

    private final ProjectOwnershipService projectOwnershipService = mock(ProjectOwnershipService.class);

    @Test
    void testGetCodeWorkflowSourceReturnsSourceForNonJavaLanguage() {
        FileEntry workflowsFile = new FileEntry("my-code-project.js", "file:///my-code-project.js");

        ProjectCodeWorkflow projectCodeWorkflow = mock(ProjectCodeWorkflow.class);

        when(projectCodeWorkflow.getCodeWorkflowContainerId()).thenReturn(5L);

        CodeWorkflowContainer codeWorkflowContainer = mock(CodeWorkflowContainer.class);

        when(codeWorkflowContainer.getLanguage()).thenReturn(Language.JAVASCRIPT);
        when(codeWorkflowContainer.getWorkflows()).thenReturn(workflowsFile);

        ProjectCodeWorkflowService projectCodeWorkflowService = mock(ProjectCodeWorkflowService.class);

        when(projectCodeWorkflowService.getProjectCodeWorkflow(42L)).thenReturn(projectCodeWorkflow);
        when(projectCodeWorkflowService.getProjectCodeWorkflows(42L)).thenReturn(List.of(projectCodeWorkflow));

        CodeWorkflowContainerService codeWorkflowContainerService = mock(CodeWorkflowContainerService.class);

        when(codeWorkflowContainerService.getCodeWorkflowContainer(5L)).thenReturn(codeWorkflowContainer);

        CodeWorkflowFileStorage codeWorkflowFileStorage = mock(CodeWorkflowFileStorage.class);

        when(codeWorkflowFileStorage.readCodeWorkflowFileContent(workflowsFile))
            .thenReturn("({name:'my-code-project'})");

        ProjectCodeWorkflowFacadeImpl projectCodeWorkflowFacade = newFacade(
            mock(ProjectService.class), mock(ProjectWorkflowService.class), mock(CodeWorkflowContainerFacade.class),
            projectCodeWorkflowService, codeWorkflowContainerService, codeWorkflowFileStorage,
            mock(WorkflowService.class));

        CodeWorkflowSourceDTO codeWorkflowSourceDTO = projectCodeWorkflowFacade.getCodeWorkflowSource(42L);

        assertThat(codeWorkflowSourceDTO.source()).isEqualTo("({name:'my-code-project'})");
    }

    @Test
    void testGetSourceReturnsVersion() {
        FileEntry workflowsFile = new FileEntry("my-code-project.js", "file:///my-code-project.js");

        ProjectCodeWorkflow publishedProjectCodeWorkflow = mock(ProjectCodeWorkflow.class);

        when(publishedProjectCodeWorkflow.getCodeWorkflowContainerId()).thenReturn(4L);

        ProjectCodeWorkflow draftProjectCodeWorkflow = mock(ProjectCodeWorkflow.class);

        when(draftProjectCodeWorkflow.getCodeWorkflowContainerId()).thenReturn(5L);

        CodeWorkflowContainer publishedCodeWorkflowContainer = mock(CodeWorkflowContainer.class);

        when(publishedCodeWorkflowContainer.getVersion()).thenReturn(2);

        CodeWorkflowContainer draftCodeWorkflowContainer = mock(CodeWorkflowContainer.class);

        when(draftCodeWorkflowContainer.getLanguage()).thenReturn(Language.JAVASCRIPT);
        when(draftCodeWorkflowContainer.getVersion()).thenReturn(3);
        when(draftCodeWorkflowContainer.getWorkflows()).thenReturn(workflowsFile);

        ProjectCodeWorkflowService projectCodeWorkflowService = mock(ProjectCodeWorkflowService.class);

        when(projectCodeWorkflowService.getProjectCodeWorkflow(42L)).thenReturn(draftProjectCodeWorkflow);
        when(projectCodeWorkflowService.getProjectCodeWorkflows(42L))
            .thenReturn(List.of(publishedProjectCodeWorkflow, draftProjectCodeWorkflow));

        CodeWorkflowContainerService codeWorkflowContainerService = mock(CodeWorkflowContainerService.class);

        when(codeWorkflowContainerService.getCodeWorkflowContainer(4L)).thenReturn(publishedCodeWorkflowContainer);
        when(codeWorkflowContainerService.getCodeWorkflowContainer(5L)).thenReturn(draftCodeWorkflowContainer);

        CodeWorkflowFileStorage codeWorkflowFileStorage = mock(CodeWorkflowFileStorage.class);

        when(codeWorkflowFileStorage.readCodeWorkflowFileContent(workflowsFile))
            .thenReturn("({name:'my-code-project'})");

        ProjectCodeWorkflowFacadeImpl projectCodeWorkflowFacade = newFacade(
            mock(ProjectService.class), mock(ProjectWorkflowService.class), mock(CodeWorkflowContainerFacade.class),
            projectCodeWorkflowService, codeWorkflowContainerService, codeWorkflowFileStorage,
            mock(WorkflowService.class));

        CodeWorkflowSourceDTO codeWorkflowSourceDTO = projectCodeWorkflowFacade.getCodeWorkflowSource(42L);

        assertThat(codeWorkflowSourceDTO).isEqualTo(
            new CodeWorkflowSourceDTO(42L, Language.JAVASCRIPT, "({name:'my-code-project'})", 5));
    }

    @Test
    void testUpdateSourceSavesAndRaisesVersion() {
        DraftFixture draftFixture = draftFixture(2);

        ProjectCodeWorkflowFacadeImpl projectCodeWorkflowFacade = draftFixture.projectCodeWorkflowFacade();

        int version = projectCodeWorkflowFacade.updateCodeWorkflowSource(1L, jsScript("my-code-project"), 2);

        assertThat(version).isEqualTo(3);

        ArgumentCaptor<byte[]> bytesCaptor = ArgumentCaptor.forClass(byte[].class);

        verify(draftFixture.codeWorkflowContainerFacade()).update(
            eq(draftFixture.draftCodeWorkflowContainer()), eq("1"), any(), bytesCaptor.capture(),
            eq(PlatformType.AUTOMATION));

        assertThat(new String(bytesCaptor.getValue(), StandardCharsets.UTF_8))
            .isEqualTo(jsScript("my-code-project"));
    }

    @Test
    void testUpdateSourceRefusesStaleVersion() {
        DraftFixture draftFixture = draftFixture(3);

        ProjectCodeWorkflowFacadeImpl projectCodeWorkflowFacade = draftFixture.projectCodeWorkflowFacade();

        assertThatThrownBy(
            () -> projectCodeWorkflowFacade.updateCodeWorkflowSource(1L, jsScript("my-renamed-project"), 2))
                .isInstanceOf(ConfigurationException.class)
                .hasMessage(
                    "Code workflow project 1 was modified after version 2 was read (current version 3), so " +
                        "nothing was written. Call getCodeWorkflowSource to read the source again, re-apply your " +
                        "changes to it and retry updateCodeWorkflowSource with the version it returns.")
                .extracting(thrown -> ((ConfigurationException) thrown).getErrorKey())
                .isEqualTo(CodeWorkflowErrorType.SOURCE_VERSION_CONFLICT.getErrorKey());

        verifyNoInteractions(draftFixture.codeWorkflowContainerFacade());
        verify(draftFixture.projectService(), never()).update(any(Project.class));
    }

    @Test
    void testUpdateSourceWithoutVersionStillSaves() {
        DraftFixture draftFixture = draftFixture(3);

        ProjectCodeWorkflowFacadeImpl projectCodeWorkflowFacade = draftFixture.projectCodeWorkflowFacade();

        int version = projectCodeWorkflowFacade.updateCodeWorkflowSource(1L, jsScript("my-code-project"), null);

        assertThat(version).isEqualTo(4);

        verify(draftFixture.codeWorkflowContainerFacade()).update(
            eq(draftFixture.draftCodeWorkflowContainer()), eq("1"), any(), any(), eq(PlatformType.AUTOMATION));
    }

    @Test
    void testUpdateSourceRefusesSourceThatDoesNotLoad() {
        DraftFixture draftFixture = draftFixture(3);

        ProjectCodeWorkflowFacadeImpl projectCodeWorkflowFacade = draftFixture.projectCodeWorkflowFacade();

        assertThatThrownBy(
            () -> projectCodeWorkflowFacade.updateCodeWorkflowSource(1L, "this is not { valid javascript (", 3))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageStartingWith("Failed to load code workflow source: ")
                .hasMessageContaining("SyntaxError")
                .extracting(thrown -> ((ConfigurationException) thrown).getErrorKey())
                .isEqualTo(CodeWorkflowErrorType.SOURCE_LOAD_FAILED.getErrorKey());

        verifyNoInteractions(draftFixture.codeWorkflowContainerFacade());
        verify(draftFixture.projectService(), never()).update(any(Project.class));
    }

    @Test
    void testUpdateSourceReportsAConcurrentSaveAsAVersionConflict() {
        DraftFixture draftFixture = draftFixture(3);

        CodeWorkflowContainerFacade codeWorkflowContainerFacade = draftFixture.codeWorkflowContainerFacade();
        AtomicInteger draftVersion = draftFixture.draftVersion();

        when(codeWorkflowContainerFacade.update(
            eq(draftFixture.draftCodeWorkflowContainer()), any(), any(), any(), eq(PlatformType.AUTOMATION)))
                .thenAnswer(invocation -> {
                    draftVersion.incrementAndGet();

                    throw new RuntimeException(new OptimisticLockingFailureException("stale code workflow"));
                });

        ProjectCodeWorkflowFacadeImpl projectCodeWorkflowFacade = draftFixture.projectCodeWorkflowFacade();

        assertThatThrownBy(() -> projectCodeWorkflowFacade.updateCodeWorkflowSource(1L, jsScript("my-code-project"), 3))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage(
                "Code workflow project 1 was modified after version 3 was read (current version 4), so " +
                    "nothing was written. Call getCodeWorkflowSource to read the source again, re-apply your " +
                    "changes to it and retry updateCodeWorkflowSource with the version it returns.");
    }

    @Test
    void testUpdateSourceRefusesASaveCommittedBetweenTheCheckAndTheWrite() {
        AtomicInteger storedVersion = new AtomicInteger(3);
        AtomicReference<byte[]> storedSource = new AtomicReference<>();

        CodeWorkflowContainer checkedCodeWorkflowContainer = containerSnapshot(5L, 3);
        CodeWorkflowContainer committedCodeWorkflowContainer = containerSnapshot(5L, 4);

        ProjectCodeWorkflow projectCodeWorkflow = projectCodeWorkflow(5L, 1);

        ProjectCodeWorkflowService projectCodeWorkflowService = mock(ProjectCodeWorkflowService.class);

        when(projectCodeWorkflowService.getProjectCodeWorkflow(1L)).thenReturn(projectCodeWorkflow);
        when(projectCodeWorkflowService.getProjectCodeWorkflows(1L)).thenReturn(List.of(projectCodeWorkflow));
        when(projectCodeWorkflowService.fetchProjectCodeWorkflow(1L)).thenAnswer(invocation -> {
            storedVersion.set(4);

            return Optional.of(projectCodeWorkflow);
        });

        CodeWorkflowContainerService codeWorkflowContainerService = mock(CodeWorkflowContainerService.class);

        when(codeWorkflowContainerService.getCodeWorkflowContainer(5L)).thenAnswer(
            invocation -> storedVersion.get() == 3 ? checkedCodeWorkflowContainer : committedCodeWorkflowContainer);

        CodeWorkflowContainerFacade codeWorkflowContainerFacade = mock(CodeWorkflowContainerFacade.class);

        when(codeWorkflowContainerFacade.update(any(), any(), any(), any(), eq(PlatformType.AUTOMATION)))
            .thenAnswer(invocation -> {
                CodeWorkflowContainer codeWorkflowContainer = invocation.getArgument(0);

                if (codeWorkflowContainer.getVersion() != storedVersion.get()) {
                    throw new RuntimeException(new OptimisticLockingFailureException("stale code workflow"));
                }

                storedVersion.incrementAndGet();

                storedSource.set(invocation.getArgument(3));

                return new CodeWorkflowReconciliation(codeWorkflowContainer, Map.of(), Map.of());
            });

        ProjectCodeWorkflowFacadeImpl projectCodeWorkflowFacade = newFacade(
            codeProjectService(), mock(ProjectWorkflowService.class), codeWorkflowContainerFacade,
            projectCodeWorkflowService, codeWorkflowContainerService, mock(CodeWorkflowFileStorage.class),
            mock(WorkflowService.class));

        assertThatThrownBy(() -> projectCodeWorkflowFacade.updateCodeWorkflowSource(1L, jsScript("my-code-project"), 3))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage(
                "Code workflow project 1 was modified after version 3 was read (current version 4), so " +
                    "nothing was written. Call getCodeWorkflowSource to read the source again, re-apply your " +
                    "changes to it and retry updateCodeWorkflowSource with the version it returns.")
            .extracting(thrown -> ((ConfigurationException) thrown).getErrorKey())
            .isEqualTo(CodeWorkflowErrorType.SOURCE_VERSION_CONFLICT.getErrorKey());

        assertThat(storedVersion.get()).isEqualTo(4);
        assertThat(storedSource.get()).isNull();
    }

    @Test
    void testUpdateSourceRefusesWhenADraftContainerWasAddedAfterTheCheck() {
        CodeWorkflowContainer checkedCodeWorkflowContainer = containerSnapshot(5L, 3);
        CodeWorkflowContainer addedCodeWorkflowContainer = containerSnapshot(6L, 1);

        ProjectCodeWorkflow publishedProjectCodeWorkflow = projectCodeWorkflow(5L, 0);
        ProjectCodeWorkflow addedProjectCodeWorkflow = projectCodeWorkflow(6L, 1);

        List<ProjectCodeWorkflow> storedProjectCodeWorkflows = new ArrayList<>(List.of(publishedProjectCodeWorkflow));

        ProjectCodeWorkflowService projectCodeWorkflowService = mock(ProjectCodeWorkflowService.class);

        when(projectCodeWorkflowService.getProjectCodeWorkflow(1L)).thenReturn(publishedProjectCodeWorkflow);
        when(projectCodeWorkflowService.getProjectCodeWorkflows(1L))
            .thenAnswer(invocation -> List.copyOf(storedProjectCodeWorkflows));
        when(projectCodeWorkflowService.fetchProjectCodeWorkflow(1L)).thenAnswer(invocation -> {
            storedProjectCodeWorkflows.add(addedProjectCodeWorkflow);

            return Optional.of(addedProjectCodeWorkflow);
        });

        CodeWorkflowContainerService codeWorkflowContainerService = mock(CodeWorkflowContainerService.class);

        when(codeWorkflowContainerService.getCodeWorkflowContainer(5L)).thenReturn(checkedCodeWorkflowContainer);
        when(codeWorkflowContainerService.getCodeWorkflowContainer(6L)).thenReturn(addedCodeWorkflowContainer);

        CodeWorkflowContainerFacade codeWorkflowContainerFacade = mock(CodeWorkflowContainerFacade.class);

        when(codeWorkflowContainerFacade.update(any(), any(), any(), any(), eq(PlatformType.AUTOMATION)))
            .thenAnswer(invocation -> new CodeWorkflowReconciliation(invocation.getArgument(0), Map.of(), Map.of()));

        ProjectCodeWorkflowFacadeImpl projectCodeWorkflowFacade = newFacade(
            codeProjectService(), mock(ProjectWorkflowService.class), codeWorkflowContainerFacade,
            projectCodeWorkflowService, codeWorkflowContainerService, mock(CodeWorkflowFileStorage.class),
            mock(WorkflowService.class));

        assertThatThrownBy(() -> projectCodeWorkflowFacade.updateCodeWorkflowSource(1L, jsScript("my-code-project"), 3))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage(
                "Code workflow project 1 was modified after version 3 was read (current version 4), so " +
                    "nothing was written. Call getCodeWorkflowSource to read the source again, re-apply your " +
                    "changes to it and retry updateCodeWorkflowSource with the version it returns.")
            .extracting(thrown -> ((ConfigurationException) thrown).getErrorKey())
            .isEqualTo(CodeWorkflowErrorType.SOURCE_VERSION_CONFLICT.getErrorKey());

        verifyNoInteractions(codeWorkflowContainerFacade);
    }

    @Test
    void testUpdateSourceRefusesWhenAConcurrentSaveCreatedTheDraftContainerFirst() {
        AtomicBoolean transactionAborted = new AtomicBoolean();

        CodeWorkflowContainer publishedCodeWorkflowContainer = containerSnapshot(5L, 3);
        CodeWorkflowContainer createdCodeWorkflowContainer = containerSnapshot(6L, 1);

        ProjectCodeWorkflow publishedProjectCodeWorkflow = projectCodeWorkflow(5L, 0);

        ProjectCodeWorkflowService projectCodeWorkflowService = mock(ProjectCodeWorkflowService.class);

        when(projectCodeWorkflowService.getProjectCodeWorkflow(1L))
            .thenAnswer(unlessAborted(transactionAborted, () -> publishedProjectCodeWorkflow));
        when(projectCodeWorkflowService.getProjectCodeWorkflows(1L))
            .thenAnswer(unlessAborted(transactionAborted, () -> List.of(publishedProjectCodeWorkflow)));
        when(projectCodeWorkflowService.fetchProjectCodeWorkflow(1L))
            .thenAnswer(unlessAborted(transactionAborted, () -> Optional.of(publishedProjectCodeWorkflow)));
        when(projectCodeWorkflowService.fetchPublishedProjectCodeWorkflow(anyLong(), anyInt()))
            .thenAnswer(unlessAborted(transactionAborted, () -> Optional.of(publishedProjectCodeWorkflow)));
        when(projectCodeWorkflowService.create(any(), any())).thenAnswer(invocation -> {
            transactionAborted.set(true);

            throw new DuplicateKeyException("duplicate key value violates unique constraint");
        });

        CodeWorkflowContainerService codeWorkflowContainerService = mock(CodeWorkflowContainerService.class);

        when(codeWorkflowContainerService.getCodeWorkflowContainer(anyLong()))
            .thenAnswer(unlessAborted(transactionAborted, () -> publishedCodeWorkflowContainer));

        CodeWorkflowContainerFacade codeWorkflowContainerFacade = mock(CodeWorkflowContainerFacade.class);

        when(codeWorkflowContainerFacade.create(any(), any(), any(), any(), any(), any(), any()))
            .thenReturn(new CodeWorkflowReconciliation(createdCodeWorkflowContainer, Map.of(), Map.of()));

        ProjectService projectService = mock(ProjectService.class);

        when(projectService.getProject(1L)).thenAnswer(unlessAborted(transactionAborted, () -> codeProject()));

        ProjectWorkflowService projectWorkflowService = mock(ProjectWorkflowService.class);

        when(projectWorkflowService.getProjectWorkflows(anyLong(), anyInt()))
            .thenAnswer(unlessAborted(transactionAborted, List::of));

        ProjectCodeWorkflowFacadeImpl projectCodeWorkflowFacade = newFacade(
            projectService, projectWorkflowService, codeWorkflowContainerFacade, projectCodeWorkflowService,
            codeWorkflowContainerService, mock(CodeWorkflowFileStorage.class), mock(WorkflowService.class));

        assertThatThrownBy(() -> projectCodeWorkflowFacade.updateCodeWorkflowSource(1L, jsScript("my-code-project"), 3))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage(
                "Code workflow project 1 was modified after version 3 was read, so nothing was written. Call " +
                    "getCodeWorkflowSource to read the source again, re-apply your changes to it and retry " +
                    "updateCodeWorkflowSource with the version it returns.")
            .extracting(thrown -> ((ConfigurationException) thrown).getErrorKey())
            .isEqualTo(CodeWorkflowErrorType.SOURCE_VERSION_CONFLICT.getErrorKey());
    }

    @Test
    void testGetSourcePairsTheSourceWithTheVersionOfTheSameRead() {
        FileEntry readWorkflowsFile = new FileEntry("my-code-project.js", "file:///read/my-code-project.js");
        FileEntry committedWorkflowsFile = new FileEntry("my-code-project.js", "file:///committed/my-code-project.js");

        CodeWorkflowContainer readCodeWorkflowContainer = containerSnapshot(5L, 3);

        when(readCodeWorkflowContainer.getWorkflows()).thenReturn(readWorkflowsFile);

        CodeWorkflowContainer committedCodeWorkflowContainer = containerSnapshot(5L, 4);

        when(committedCodeWorkflowContainer.getWorkflows()).thenReturn(committedWorkflowsFile);

        ProjectCodeWorkflow projectCodeWorkflow = projectCodeWorkflow(5L, 1);

        ProjectCodeWorkflowService projectCodeWorkflowService = mock(ProjectCodeWorkflowService.class);

        when(projectCodeWorkflowService.getProjectCodeWorkflow(1L)).thenReturn(projectCodeWorkflow);
        when(projectCodeWorkflowService.getProjectCodeWorkflows(1L)).thenReturn(List.of(projectCodeWorkflow));

        CodeWorkflowContainerService codeWorkflowContainerService = mock(CodeWorkflowContainerService.class);

        when(codeWorkflowContainerService.getCodeWorkflowContainer(5L))
            .thenReturn(readCodeWorkflowContainer, committedCodeWorkflowContainer);

        CodeWorkflowFileStorage codeWorkflowFileStorage = mock(CodeWorkflowFileStorage.class);

        when(codeWorkflowFileStorage.readCodeWorkflowFileContent(readWorkflowsFile)).thenReturn("source at version 3");
        when(codeWorkflowFileStorage.readCodeWorkflowFileContent(committedWorkflowsFile))
            .thenReturn("source at version 4");

        ProjectCodeWorkflowFacadeImpl projectCodeWorkflowFacade = newFacade(
            mock(ProjectService.class), mock(ProjectWorkflowService.class), mock(CodeWorkflowContainerFacade.class),
            projectCodeWorkflowService, codeWorkflowContainerService, codeWorkflowFileStorage,
            mock(WorkflowService.class));

        CodeWorkflowSourceDTO codeWorkflowSourceDTO = projectCodeWorkflowFacade.getCodeWorkflowSource(1L);

        assertThat(codeWorkflowSourceDTO)
            .isEqualTo(new CodeWorkflowSourceDTO(1L, Language.JAVASCRIPT, "source at version 3", 3));
    }

    @Test
    void testGetCodeWorkflowSourceThrowsForJavaLanguage() {
        ProjectCodeWorkflow projectCodeWorkflow = mock(ProjectCodeWorkflow.class);

        when(projectCodeWorkflow.getCodeWorkflowContainerId()).thenReturn(5L);

        CodeWorkflowContainer codeWorkflowContainer = mock(CodeWorkflowContainer.class);

        when(codeWorkflowContainer.getLanguage()).thenReturn(Language.JAVA);

        ProjectCodeWorkflowService projectCodeWorkflowService = mock(ProjectCodeWorkflowService.class);

        when(projectCodeWorkflowService.getProjectCodeWorkflow(42L)).thenReturn(projectCodeWorkflow);
        when(projectCodeWorkflowService.getProjectCodeWorkflows(42L)).thenReturn(List.of(projectCodeWorkflow));

        CodeWorkflowContainerService codeWorkflowContainerService = mock(CodeWorkflowContainerService.class);

        when(codeWorkflowContainerService.getCodeWorkflowContainer(5L)).thenReturn(codeWorkflowContainer);

        CodeWorkflowFileStorage codeWorkflowFileStorage = mock(CodeWorkflowFileStorage.class);

        ProjectCodeWorkflowFacadeImpl projectCodeWorkflowFacade = newFacade(
            mock(ProjectService.class), mock(ProjectWorkflowService.class), mock(CodeWorkflowContainerFacade.class),
            projectCodeWorkflowService, codeWorkflowContainerService, codeWorkflowFileStorage,
            mock(WorkflowService.class));

        assertThatThrownBy(() -> projectCodeWorkflowFacade.getCodeWorkflowSource(42L))
            .isInstanceOf(ConfigurationException.class)
            .extracting(thrown -> ((ConfigurationException) thrown).getErrorKey())
            .isEqualTo(CodeWorkflowErrorType.LANGUAGE_NOT_SUPPORTED.getErrorKey());

        verifyNoInteractions(codeWorkflowFileStorage);
    }

    @Test
    void testUpdateCodeWorkflowSourceWithSameNameRedeploys() {
        ProjectCodeWorkflow projectCodeWorkflow = mock(ProjectCodeWorkflow.class);

        when(projectCodeWorkflow.getCodeWorkflowContainerId()).thenReturn(5L);
        when(projectCodeWorkflow.getProjectVersion()).thenReturn(1);

        CodeWorkflowContainer existingCodeWorkflowContainer = mock(CodeWorkflowContainer.class);

        when(existingCodeWorkflowContainer.getLanguage()).thenReturn(Language.JAVASCRIPT);

        ProjectCodeWorkflowService projectCodeWorkflowService = mock(ProjectCodeWorkflowService.class);

        when(projectCodeWorkflowService.getProjectCodeWorkflow(1L)).thenReturn(projectCodeWorkflow);
        when(projectCodeWorkflowService.fetchProjectCodeWorkflow(1L)).thenReturn(Optional.of(projectCodeWorkflow));

        CodeWorkflowContainerService codeWorkflowContainerService = mock(CodeWorkflowContainerService.class);

        when(codeWorkflowContainerService.getCodeWorkflowContainer(5L)).thenReturn(existingCodeWorkflowContainer);

        Project project = new Project();

        project.setId(1L);
        project.setName("my-code-project");

        ProjectService projectService = mock(ProjectService.class);

        when(projectService.getProject(1L)).thenReturn(project);

        ProjectWorkflowService projectWorkflowService = mock(ProjectWorkflowService.class);

        CodeWorkflowContainer redeployedCodeWorkflowContainer = mock(CodeWorkflowContainer.class);

        CodeWorkflowReconciliation reconciliation = new CodeWorkflowReconciliation(
            redeployedCodeWorkflowContainer, Map.of(), Map.of());

        CodeWorkflowContainerFacade codeWorkflowContainerFacade = mock(CodeWorkflowContainerFacade.class);

        when(codeWorkflowContainerFacade.update(
            eq(existingCodeWorkflowContainer), any(), any(), any(), eq(PlatformType.AUTOMATION)))
                .thenReturn(reconciliation);

        CodeWorkflowFileStorage codeWorkflowFileStorage = mock(CodeWorkflowFileStorage.class);

        ProjectCodeWorkflowFacadeImpl projectCodeWorkflowFacade = newFacade(
            projectService, projectWorkflowService, codeWorkflowContainerFacade, projectCodeWorkflowService,
            codeWorkflowContainerService, codeWorkflowFileStorage, mock(WorkflowService.class));

        projectCodeWorkflowFacade.updateCodeWorkflowSource(1L, jsScript("my-code-project"), null);

        ArgumentCaptor<byte[]> bytesCaptor = ArgumentCaptor.forClass(byte[].class);

        verify(codeWorkflowContainerFacade).update(
            eq(existingCodeWorkflowContainer), eq("1"), any(), bytesCaptor.capture(), eq(PlatformType.AUTOMATION));

        assertThat(new String(bytesCaptor.getValue(), StandardCharsets.UTF_8))
            .isEqualTo(jsScript("my-code-project"));

        verify(codeWorkflowContainerFacade, never()).create(any(), any(), any(), any(), any(), any());
        verify(codeWorkflowContainerFacade, never()).create(any(), any(), any(), any(), any(), any(), any());
        verify(projectCodeWorkflowService, never()).create(any(), any());
        verify(projectService, never()).publishProject(anyLong(), any(), anyBoolean());
    }

    @Test
    void testUpdateCodeWorkflowSourceWithUnparseableScriptThrowsSourceLoadFailed() {
        ProjectCodeWorkflow projectCodeWorkflow = mock(ProjectCodeWorkflow.class);

        when(projectCodeWorkflow.getCodeWorkflowContainerId()).thenReturn(5L);

        CodeWorkflowContainer existingCodeWorkflowContainer = mock(CodeWorkflowContainer.class);

        when(existingCodeWorkflowContainer.getLanguage()).thenReturn(Language.JAVASCRIPT);

        ProjectCodeWorkflowService projectCodeWorkflowService = mock(ProjectCodeWorkflowService.class);

        when(projectCodeWorkflowService.getProjectCodeWorkflow(1L)).thenReturn(projectCodeWorkflow);

        CodeWorkflowContainerService codeWorkflowContainerService = mock(CodeWorkflowContainerService.class);

        when(codeWorkflowContainerService.getCodeWorkflowContainer(5L)).thenReturn(existingCodeWorkflowContainer);

        Project project = new Project();

        project.setId(1L);
        project.setName("my-code-project");

        ProjectService projectService = mock(ProjectService.class);

        when(projectService.getProject(1L)).thenReturn(project);

        CodeWorkflowContainerFacade codeWorkflowContainerFacade = mock(CodeWorkflowContainerFacade.class);

        ProjectCodeWorkflowFacadeImpl projectCodeWorkflowFacade = newFacade(
            projectService, mock(ProjectWorkflowService.class), codeWorkflowContainerFacade,
            projectCodeWorkflowService, codeWorkflowContainerService, mock(CodeWorkflowFileStorage.class),
            mock(WorkflowService.class));

        assertThatThrownBy(
            () -> projectCodeWorkflowFacade.updateCodeWorkflowSource(1L, "this is not { valid javascript (", null))
                .isInstanceOf(ConfigurationException.class)
                .extracting(thrown -> ((ConfigurationException) thrown).getErrorKey())
                .isEqualTo(CodeWorkflowErrorType.SOURCE_LOAD_FAILED.getErrorKey());

        verifyNoInteractions(codeWorkflowContainerFacade);
    }

    @Test
    void testUpdateCodeWorkflowSourceOnEmbeddedBridgeProjectIsRejected() {
        ProjectCodeWorkflow projectCodeWorkflow = mock(ProjectCodeWorkflow.class);

        when(projectCodeWorkflow.getCodeWorkflowContainerId()).thenReturn(5L);

        CodeWorkflowContainer existingCodeWorkflowContainer = mock(CodeWorkflowContainer.class);

        when(existingCodeWorkflowContainer.getLanguage()).thenReturn(Language.JAVASCRIPT);

        ProjectCodeWorkflowService projectCodeWorkflowService = mock(ProjectCodeWorkflowService.class);

        when(projectCodeWorkflowService.getProjectCodeWorkflow(1L)).thenReturn(projectCodeWorkflow);

        CodeWorkflowContainerService codeWorkflowContainerService = mock(CodeWorkflowContainerService.class);

        when(codeWorkflowContainerService.getCodeWorkflowContainer(5L)).thenReturn(existingCodeWorkflowContainer);

        Project project = new Project();

        project.setId(1L);
        project.setName("catalog-project");

        when(projectOwnershipService.getOwnedProjectIds(List.of(1L),
            Set.of(ProjectOwner.EMBEDDED_AUTOMATION_PROJECT)))
                .thenReturn(Set.of(1L));

        ProjectService projectService = mock(ProjectService.class);

        when(projectService.getProject(1L)).thenReturn(project);

        CodeWorkflowContainerFacade codeWorkflowContainerFacade = mock(CodeWorkflowContainerFacade.class);

        ProjectCodeWorkflowFacadeImpl projectCodeWorkflowFacade = newFacade(
            projectService, mock(ProjectWorkflowService.class), codeWorkflowContainerFacade,
            projectCodeWorkflowService, codeWorkflowContainerService, mock(CodeWorkflowFileStorage.class),
            mock(WorkflowService.class));

        assertThatThrownBy(() -> projectCodeWorkflowFacade.updateCodeWorkflowSource(
            1L, jsScript("catalog-project"), null))
                .isInstanceOf(ConfigurationException.class)
                .extracting(thrown -> ((ConfigurationException) thrown).getErrorKey())
                .isEqualTo(CodeWorkflowErrorType.EMBEDDED_BRIDGE_PROJECT_NOT_EDITABLE.getErrorKey());

        verifyNoInteractions(codeWorkflowContainerFacade);
    }

    @Test
    void testUpdateCodeWorkflowSourceWithDifferentNameRenamesTheProject() {
        ProjectCodeWorkflow projectCodeWorkflow = mock(ProjectCodeWorkflow.class);

        when(projectCodeWorkflow.getCodeWorkflowContainerId()).thenReturn(5L);
        when(projectCodeWorkflow.getProjectVersion()).thenReturn(1);

        CodeWorkflowContainer existingCodeWorkflowContainer = mock(CodeWorkflowContainer.class);

        when(existingCodeWorkflowContainer.getLanguage()).thenReturn(Language.JAVASCRIPT);

        ProjectCodeWorkflowService projectCodeWorkflowService = mock(ProjectCodeWorkflowService.class);

        when(projectCodeWorkflowService.getProjectCodeWorkflow(1L)).thenReturn(projectCodeWorkflow);
        when(projectCodeWorkflowService.fetchProjectCodeWorkflow(1L)).thenReturn(Optional.of(projectCodeWorkflow));

        CodeWorkflowContainerService codeWorkflowContainerService = mock(CodeWorkflowContainerService.class);

        when(codeWorkflowContainerService.getCodeWorkflowContainer(5L)).thenReturn(existingCodeWorkflowContainer);

        ProjectService projectService = mock(ProjectService.class);

        when(projectService.getProject(1L)).thenReturn(codeProject());
        when(projectService.fetchProject("my-renamed-project", 7L)).thenReturn(Optional.empty());
        when(projectService.update(any(Project.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CodeWorkflowContainerFacade codeWorkflowContainerFacade = mock(CodeWorkflowContainerFacade.class);

        when(codeWorkflowContainerFacade.update(
            eq(existingCodeWorkflowContainer), any(), any(), any(), eq(PlatformType.AUTOMATION)))
                .thenReturn(new CodeWorkflowReconciliation(mock(CodeWorkflowContainer.class), Map.of(), Map.of()));

        ProjectCodeWorkflowFacadeImpl projectCodeWorkflowFacade = newFacade(
            projectService, mock(ProjectWorkflowService.class), codeWorkflowContainerFacade,
            projectCodeWorkflowService, codeWorkflowContainerService, mock(CodeWorkflowFileStorage.class),
            mock(WorkflowService.class));

        projectCodeWorkflowFacade.updateCodeWorkflowSource(1L, jsScript("my-renamed-project"), null);

        ArgumentCaptor<Project> projectCaptor = ArgumentCaptor.forClass(Project.class);

        verify(projectService).update(projectCaptor.capture());

        Project renamedProject = projectCaptor.getValue();

        assertThat(renamedProject.getName()).isEqualTo("my-renamed-project");

        ArgumentCaptor<byte[]> bytesCaptor = ArgumentCaptor.forClass(byte[].class);

        verify(codeWorkflowContainerFacade).update(
            eq(existingCodeWorkflowContainer), eq("1"), any(), bytesCaptor.capture(), eq(PlatformType.AUTOMATION));

        assertThat(new String(bytesCaptor.getValue(), StandardCharsets.UTF_8))
            .isEqualTo(jsScript("my-renamed-project"));
    }

    @Test
    void testUpdateCodeWorkflowSourceWithTheNameOfAnotherProjectIsRejected() {
        ProjectCodeWorkflow projectCodeWorkflow = mock(ProjectCodeWorkflow.class);

        when(projectCodeWorkflow.getCodeWorkflowContainerId()).thenReturn(5L);

        CodeWorkflowContainer existingCodeWorkflowContainer = mock(CodeWorkflowContainer.class);

        when(existingCodeWorkflowContainer.getLanguage()).thenReturn(Language.JAVASCRIPT);

        ProjectCodeWorkflowService projectCodeWorkflowService = mock(ProjectCodeWorkflowService.class);

        when(projectCodeWorkflowService.getProjectCodeWorkflow(1L)).thenReturn(projectCodeWorkflow);

        CodeWorkflowContainerService codeWorkflowContainerService = mock(CodeWorkflowContainerService.class);

        when(codeWorkflowContainerService.getCodeWorkflowContainer(5L)).thenReturn(existingCodeWorkflowContainer);

        Project otherProject = new Project();

        otherProject.setId(2L);
        otherProject.setName("another-project");

        ProjectService projectService = mock(ProjectService.class);

        when(projectService.getProject(1L)).thenReturn(codeProject());
        when(projectService.fetchProject("another-project", 7L)).thenReturn(Optional.of(otherProject));

        CodeWorkflowContainerFacade codeWorkflowContainerFacade = mock(CodeWorkflowContainerFacade.class);

        ProjectCodeWorkflowFacadeImpl projectCodeWorkflowFacade = newFacade(
            projectService, mock(ProjectWorkflowService.class), codeWorkflowContainerFacade,
            projectCodeWorkflowService, codeWorkflowContainerService, mock(CodeWorkflowFileStorage.class),
            mock(WorkflowService.class));

        assertThatThrownBy(() -> projectCodeWorkflowFacade.updateCodeWorkflowSource(
            1L, jsScript("another-project"), null))
                .isInstanceOf(ConfigurationException.class)
                .extracting(thrown -> ((ConfigurationException) thrown).getErrorKey())
                .isEqualTo(CodeWorkflowErrorType.CODE_WORKFLOW_ALREADY_EXISTS.getErrorKey());

        verify(projectService, never()).update(any(Project.class));
        verifyNoInteractions(codeWorkflowContainerFacade);
    }

    @Test
    void testDeployCodeWorkflowSourceRewritesTheDeclaredNameToTheProjectName() {
        ProjectCodeWorkflowService projectCodeWorkflowService = mock(ProjectCodeWorkflowService.class);

        when(projectCodeWorkflowService.fetchProjectCodeWorkflow(2L)).thenReturn(Optional.empty());

        Project project = new Project();

        project.setId(2L);
        project.setName("my-code-project (2)");

        ProjectService projectService = mock(ProjectService.class);

        when(projectService.getProject(2L)).thenReturn(project);

        CodeWorkflowContainer newCodeWorkflowContainer = mock(CodeWorkflowContainer.class);

        CodeWorkflowReconciliation reconciliation = new CodeWorkflowReconciliation(
            newCodeWorkflowContainer, Map.of(), Map.of());

        CodeWorkflowContainerFacade codeWorkflowContainerFacade = mock(CodeWorkflowContainerFacade.class);

        when(codeWorkflowContainerFacade.create(
            any(), any(), any(), any(), any(), eq(PlatformType.AUTOMATION), any()))
                .thenReturn(reconciliation);

        ProjectCodeWorkflowFacadeImpl projectCodeWorkflowFacade = newFacade(
            projectService, mock(ProjectWorkflowService.class), codeWorkflowContainerFacade, projectCodeWorkflowService,
            mock(CodeWorkflowContainerService.class), mock(CodeWorkflowFileStorage.class), mock(WorkflowService.class));

        projectCodeWorkflowFacade.deployCodeWorkflowSource(
            2L, Language.JAVASCRIPT, jsScript("my-code-project"));

        ArgumentCaptor<byte[]> bytesCaptor = ArgumentCaptor.forClass(byte[].class);

        verify(codeWorkflowContainerFacade).create(
            eq("my-code-project (2)"), eq("1"), any(), eq(Language.JAVASCRIPT), bytesCaptor.capture(),
            eq(PlatformType.AUTOMATION), any());

        assertThat(new String(bytesCaptor.getValue(), StandardCharsets.UTF_8))
            .isEqualTo(jsScript("my-code-project (2)"));
    }

    @Test
    void testDeployCodeWorkflowSourceThrowsWhenTheNameIsNotAStringLiteral() {
        Project project = new Project();

        project.setId(2L);
        project.setName("renamed");

        ProjectService projectService = mock(ProjectService.class);

        when(projectService.getProject(2L)).thenReturn(project);

        ProjectCodeWorkflowFacadeImpl projectCodeWorkflowFacade = newFacade(
            projectService, mock(ProjectWorkflowService.class), mock(CodeWorkflowContainerFacade.class),
            mock(ProjectCodeWorkflowService.class), mock(CodeWorkflowContainerService.class),
            mock(CodeWorkflowFileStorage.class), mock(WorkflowService.class));

        String computedNameScript = "({name: [\"my\", \"code\"].join(\"-\"), version: \"1\", workflows: []})";

        assertThatThrownBy(
            () -> projectCodeWorkflowFacade.deployCodeWorkflowSource(2L, Language.JAVASCRIPT, computedNameScript))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("plain string literal");
    }

    private static String jsScript(String name) {
        return "({name: \"" + name + "\", version: \"1\", workflows: [{name: \"my-workflow\", "
            + "label: \"My Workflow\", tasks: [{name: \"my-task\", label: \"My Task\", "
            + "perform: function() { return \"hello\"; }}]}]})";
    }

    private static CodeWorkflowContainer containerSnapshot(long id, int version) {
        CodeWorkflowContainer codeWorkflowContainer = mock(CodeWorkflowContainer.class);

        when(codeWorkflowContainer.getId()).thenReturn(id);
        when(codeWorkflowContainer.getLanguage()).thenReturn(Language.JAVASCRIPT);
        when(codeWorkflowContainer.getVersion()).thenReturn(version);

        return codeWorkflowContainer;
    }

    private static ProjectCodeWorkflow projectCodeWorkflow(long codeWorkflowContainerId, int projectVersion) {
        ProjectCodeWorkflow projectCodeWorkflow = mock(ProjectCodeWorkflow.class);

        when(projectCodeWorkflow.getId()).thenReturn(codeWorkflowContainerId);
        when(projectCodeWorkflow.getCodeWorkflowContainerId()).thenReturn(codeWorkflowContainerId);
        when(projectCodeWorkflow.getProjectVersion()).thenReturn(projectVersion);

        return projectCodeWorkflow;
    }

    private static <T> Answer<T> unlessAborted(AtomicBoolean transactionAborted, Supplier<T> supplier) {
        return invocation -> {
            if (transactionAborted.get()) {
                throw new InvalidDataAccessResourceUsageException(
                    "ERROR: current transaction is aborted, commands ignored until end of transaction block");
            }

            return supplier.get();
        };
    }

    private static ProjectService codeProjectService() {
        ProjectService projectService = mock(ProjectService.class);

        when(projectService.getProject(1L)).thenReturn(codeProject());

        return projectService;
    }

    private DraftFixture draftFixture(int initialDraftVersion) {
        AtomicInteger draftVersion = new AtomicInteger(initialDraftVersion);

        ProjectCodeWorkflow projectCodeWorkflow = mock(ProjectCodeWorkflow.class);

        when(projectCodeWorkflow.getCodeWorkflowContainerId()).thenReturn(5L);
        when(projectCodeWorkflow.getProjectVersion()).thenReturn(1);

        CodeWorkflowContainer draftCodeWorkflowContainer = mock(CodeWorkflowContainer.class);

        when(draftCodeWorkflowContainer.getId()).thenReturn(5L);
        when(draftCodeWorkflowContainer.getLanguage()).thenReturn(Language.JAVASCRIPT);
        when(draftCodeWorkflowContainer.getVersion()).thenAnswer(invocation -> draftVersion.get());

        ProjectCodeWorkflowService projectCodeWorkflowService = mock(ProjectCodeWorkflowService.class);

        when(projectCodeWorkflowService.getProjectCodeWorkflow(1L)).thenReturn(projectCodeWorkflow);
        when(projectCodeWorkflowService.fetchProjectCodeWorkflow(1L)).thenReturn(Optional.of(projectCodeWorkflow));
        when(projectCodeWorkflowService.getProjectCodeWorkflows(1L)).thenReturn(List.of(projectCodeWorkflow));

        CodeWorkflowContainerService codeWorkflowContainerService = mock(CodeWorkflowContainerService.class);

        when(codeWorkflowContainerService.getCodeWorkflowContainer(5L)).thenReturn(draftCodeWorkflowContainer);

        ProjectService projectService = mock(ProjectService.class);

        when(projectService.getProject(1L)).thenReturn(codeProject());
        when(projectService.fetchProject("my-renamed-project", 7L)).thenReturn(Optional.empty());
        when(projectService.update(any(Project.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CodeWorkflowContainerFacade codeWorkflowContainerFacade = mock(CodeWorkflowContainerFacade.class);

        when(codeWorkflowContainerFacade.update(
            eq(draftCodeWorkflowContainer), any(), any(), any(), eq(PlatformType.AUTOMATION)))
                .thenAnswer(invocation -> {
                    draftVersion.incrementAndGet();

                    return new CodeWorkflowReconciliation(draftCodeWorkflowContainer, Map.of(), Map.of());
                });

        ProjectCodeWorkflowFacadeImpl projectCodeWorkflowFacade = newFacade(
            projectService, mock(ProjectWorkflowService.class), codeWorkflowContainerFacade,
            projectCodeWorkflowService, codeWorkflowContainerService, mock(CodeWorkflowFileStorage.class),
            mock(WorkflowService.class));

        return new DraftFixture(
            codeWorkflowContainerFacade, draftCodeWorkflowContainer, draftVersion, projectCodeWorkflowFacade,
            projectService);
    }

    private ProjectCodeWorkflowFacadeImpl newFacade(
        ProjectService projectService, ProjectWorkflowService projectWorkflowService,
        CodeWorkflowContainerFacade codeWorkflowContainerFacade,
        ProjectCodeWorkflowService projectCodeWorkflowService,
        CodeWorkflowContainerService codeWorkflowContainerService, CodeWorkflowFileStorage codeWorkflowFileStorage,
        WorkflowService workflowService) {

        return new ProjectCodeWorkflowFacadeImpl(
            applicationProperties(true), mock(CacheManager.class), projectService, projectWorkflowService,
            mock(ProjectFacade.class), projectCodeWorkflowService, codeWorkflowContainerService,
            codeWorkflowFileStorage,
            new ProjectCodeWorkflowDraftFacadeImpl(
                codeWorkflowContainerFacade, codeWorkflowContainerService, projectCodeWorkflowService,
                projectWorkflowService, workflowService, List.of()),
            mock(TagService.class), mock(ProjectDeploymentFacade.class), mock(ProjectDeploymentService.class),
            mock(ProjectDeploymentWorkflowService.class), mock(ComponentConnectionFacade.class),
            mock(WorkflowService.class), projectOwnershipService, mock(PermissionService.class));
    }

    private static ApplicationProperties applicationProperties(boolean javaEnabled) {
        ApplicationProperties.Workflow workflow = new ApplicationProperties.Workflow();

        ApplicationProperties.Workflow.CodeWorkflow codeWorkflow = workflow.getCodeWorkflow();

        ApplicationProperties.Workflow.CodeWorkflow.Java java = codeWorkflow.getJava();

        java.setEnabled(javaEnabled);

        ApplicationProperties applicationProperties = mock(ApplicationProperties.class);

        when(applicationProperties.getWorkflow()).thenReturn(workflow);

        return applicationProperties;
    }

    private static Project codeProject() {
        Project project = new Project();

        project.setId(1L);
        project.setName("my-code-project");
        project.setWorkspaceId(7L);

        return project;
    }

    private record DraftFixture(
        CodeWorkflowContainerFacade codeWorkflowContainerFacade, CodeWorkflowContainer draftCodeWorkflowContainer,
        AtomicInteger draftVersion, ProjectCodeWorkflowFacadeImpl projectCodeWorkflowFacade,
        ProjectService projectService) {
    }
}

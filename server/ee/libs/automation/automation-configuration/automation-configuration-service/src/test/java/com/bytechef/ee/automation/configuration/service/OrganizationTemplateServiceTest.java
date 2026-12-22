/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.TemplateType;
import com.bytechef.automation.configuration.exception.ProjectErrorType;
import com.bytechef.ee.automation.configuration.domain.OrganizationTemplate;
import com.bytechef.ee.automation.configuration.file.storage.OrganizationTemplateFileStorage;
import com.bytechef.ee.automation.configuration.repository.OrganizationTemplateRepository;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.file.storage.exception.FileStorageException;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class, OutputCaptureExtension.class
})
class OrganizationTemplateServiceTest {

    private static final byte[] DATA = {
        1, 2, 3
    };
    private static final FileEntry NEW_FILE_ENTRY = new FileEntry("new.zip", "file://organization_templates/new.zip");
    private static final FileEntry OLD_FILE_ENTRY = new FileEntry("old.zip", "file://organization_templates/old.zip");

    @Mock
    private OrganizationTemplateFileStorage organizationTemplateFileStorage;

    @Mock
    private OrganizationTemplateRepository organizationTemplateRepository;

    private OrganizationTemplateService organizationTemplateService;

    @BeforeEach
    void beforeEach() {
        TransactionSynchronizationManager.initSynchronization();

        organizationTemplateService = new OrganizationTemplateServiceImpl(
            organizationTemplateFileStorage, organizationTemplateRepository);
    }

    @AfterEach
    void afterEach() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    void testCreateStoresFileAndSavesRow() {
        mockStoreAndSave();

        OrganizationTemplate organizationTemplate = createOrganizationTemplate(TemplateType.PROJECT);

        OrganizationTemplate createdOrganizationTemplate = organizationTemplateService.create(
            organizationTemplate, DATA);

        UUID uuid = createdOrganizationTemplate.getUuid();

        assertThat(uuid).isNotNull();
        assertThat(createdOrganizationTemplate.getTemplate()).isEqualTo(NEW_FILE_ENTRY);
        assertThat(createdOrganizationTemplate.getSnapshotDate()).isNotNull();

        verify(organizationTemplateFileStorage).storeFileContent("organization_template_" + uuid + ".zip", DATA);
        verify(organizationTemplateRepository).save(organizationTemplate);
    }

    @Test
    void testCreateKeepsProvidedUuidAndSnapshotDate() {
        mockStoreAndSave();

        UUID uuid = UUID.randomUUID();
        Instant snapshotDate = Instant.parse("2026-12-17T10:15:30Z");

        OrganizationTemplate organizationTemplate = createOrganizationTemplate(TemplateType.PROJECT);

        organizationTemplate.setUuid(uuid);
        organizationTemplate.setSnapshotDate(snapshotDate);

        organizationTemplateService.create(organizationTemplate, DATA);

        assertThat(organizationTemplate.getUuid()).isEqualTo(uuid);
        assertThat(organizationTemplate.getSnapshotDate()).isEqualTo(snapshotDate);
    }

    @Test
    void testCreateStoresNullDescriptionAsEmpty() {
        mockStoreAndSave();

        OrganizationTemplate organizationTemplate = createOrganizationTemplate(TemplateType.PROJECT);

        organizationTemplate.setDescription(null);

        organizationTemplateService.create(organizationTemplate, DATA);

        assertThat(organizationTemplate.getDescription()).isEmpty();
    }

    @Test
    void testCreateRejectsWorkflowTemplateWithoutSourceWorkflowUuid() {
        OrganizationTemplate organizationTemplate = createOrganizationTemplate(TemplateType.WORKFLOW);

        assertThatThrownBy(() -> organizationTemplateService.create(organizationTemplate, DATA))
            .isInstanceOf(IllegalArgumentException.class);

        verify(organizationTemplateFileStorage, never()).storeFileContent(anyString(), any());
        verify(organizationTemplateRepository, never()).save(any());
    }

    @Test
    void testCreateRollbackDeletesNewFile() {
        mockStoreAndSave();

        organizationTemplateService.create(createOrganizationTemplate(TemplateType.PROJECT), DATA);

        completeTransaction(TransactionSynchronization.STATUS_ROLLED_BACK);

        verify(organizationTemplateFileStorage).deleteFile(NEW_FILE_ENTRY);
    }

    @Test
    void testCreateCommitKeepsNewFile() {
        mockStoreAndSave();

        organizationTemplateService.create(createOrganizationTemplate(TemplateType.PROJECT), DATA);

        commitTransaction();

        verify(organizationTemplateFileStorage, never()).deleteFile(any());
    }

    @Test
    void testReplaceSnapshotUpdatesRow() {
        OrganizationTemplate organizationTemplate = mockExistingOrganizationTemplate();

        mockStoreAndSave();

        Instant previousSnapshotDate = organizationTemplate.getSnapshotDate();

        OrganizationTemplate updatedOrganizationTemplate = organizationTemplateService.replaceSnapshot(
            1L, DATA, 4, List.of("slack"), 2);

        assertThat(updatedOrganizationTemplate.getTemplate()).isEqualTo(NEW_FILE_ENTRY);
        assertThat(updatedOrganizationTemplate.getSourceProjectVersion()).isEqualTo(4);
        assertThat(updatedOrganizationTemplate.getComponentNames()).containsExactly("slack");
        assertThat(updatedOrganizationTemplate.getWorkflowCount()).isEqualTo(2);
        assertThat(updatedOrganizationTemplate.getSnapshotDate()).isAfter(previousSnapshotDate);

        verify(organizationTemplateFileStorage).storeFileContent(
            "organization_template_" + organizationTemplate.getUuid() + ".zip", DATA);
        verify(organizationTemplateRepository).save(organizationTemplate);
    }

    @Test
    void testReplaceSnapshotDeletesOldFileOnlyAfterCommit() {
        mockExistingOrganizationTemplate();
        mockStoreAndSave();

        organizationTemplateService.replaceSnapshot(1L, DATA, 4, List.of(), 1);

        verify(organizationTemplateFileStorage, never()).deleteFile(any());

        commitTransaction();

        verify(organizationTemplateFileStorage).deleteFile(OLD_FILE_ENTRY);
        verify(organizationTemplateFileStorage, never()).deleteFile(NEW_FILE_ENTRY);
    }

    @Test
    void testReplaceSnapshotRollbackKeepsOldFile() {
        mockExistingOrganizationTemplate();
        mockStoreAndSave();

        organizationTemplateService.replaceSnapshot(1L, DATA, 4, List.of(), 1);

        completeTransaction(TransactionSynchronization.STATUS_ROLLED_BACK);

        verify(organizationTemplateFileStorage, never()).deleteFile(OLD_FILE_ENTRY);
        verify(organizationTemplateFileStorage).deleteFile(NEW_FILE_ENTRY);
    }

    @Test
    void testReplaceSnapshotDoesNotFailWhenOldFileCannotBeDeleted() {
        mockExistingOrganizationTemplate();
        mockStoreAndSave();

        doThrow(new FileStorageException("boom"))
            .when(organizationTemplateFileStorage)
            .deleteFile(OLD_FILE_ENTRY);

        organizationTemplateService.replaceSnapshot(1L, DATA, 4, List.of(), 1);

        assertThatCode(this::commitTransaction).doesNotThrowAnyException();
    }

    @Test
    void testReplaceSnapshotOfUnknownTemplateStoresNothing() {
        assertThatThrownBy(() -> organizationTemplateService.replaceSnapshot(1L, DATA, 4, List.of(), 1))
            .isInstanceOf(NotFoundException.class);

        verify(organizationTemplateFileStorage, never()).storeFileContent(anyString(), any());
    }

    @Test
    void testUpdateDetails() {
        mockExistingOrganizationTemplate();
        mockSave();

        OrganizationTemplate organizationTemplate = organizationTemplateService.updateDetails(
            1L, "Renamed", "Described", List.of("Sales"));

        assertThat(organizationTemplate.getName()).isEqualTo("Renamed");
        assertThat(organizationTemplate.getDescription()).isEqualTo("Described");
        assertThat(organizationTemplate.getCategories()).containsExactly("Sales");

        verify(organizationTemplateRepository).save(organizationTemplate);
    }

    @Test
    void testUpdateDetailsAcceptsNullDescriptionAndCategories() {
        mockExistingOrganizationTemplate();
        mockSave();

        OrganizationTemplate organizationTemplate = organizationTemplateService.updateDetails(
            1L, "Renamed", null, null);

        assertThat(organizationTemplate.getDescription()).isEmpty();
        assertThat(organizationTemplate.getCategories()).isEmpty();
    }

    @Test
    void testDeleteRemovesFileAfterCommit() {
        OrganizationTemplate organizationTemplate = mockExistingOrganizationTemplate();

        organizationTemplateService.delete(1L);

        verify(organizationTemplateRepository).delete(organizationTemplate);
        verify(organizationTemplateFileStorage, never()).deleteFile(any());

        commitTransaction();

        verify(organizationTemplateFileStorage).deleteFile(OLD_FILE_ENTRY);
    }

    @Test
    void testDeleteRollbackKeepsFile() {
        mockExistingOrganizationTemplate();

        organizationTemplateService.delete(1L);

        completeTransaction(TransactionSynchronization.STATUS_ROLLED_BACK);

        verify(organizationTemplateFileStorage, never()).deleteFile(any());
    }

    @Test
    void testFetchOrganizationTemplate() {
        UUID uuid = UUID.randomUUID();
        OrganizationTemplate organizationTemplate = createOrganizationTemplate(TemplateType.PROJECT);

        when(organizationTemplateRepository.findByUuid(uuid)).thenReturn(Optional.of(organizationTemplate));

        assertThat(organizationTemplateService.fetchOrganizationTemplate(uuid)).containsSame(organizationTemplate);
        assertThat(organizationTemplateService.getOrganizationTemplate(uuid)).isSameAs(organizationTemplate);
    }

    @Test
    void testGetOrganizationTemplateThrowsNotFoundForUnknownUuid() {
        UUID uuid = UUID.randomUUID();

        assertThatThrownBy(() -> organizationTemplateService.getOrganizationTemplate(uuid))
            .isInstanceOfSatisfying(
                NotFoundException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(ProjectErrorType.ORGANIZATION_TEMPLATE_NOT_FOUND.getErrorKey()));
    }

    @Test
    void testGetOrganizationTemplates() {
        List<OrganizationTemplate> organizationTemplates = List.of(createOrganizationTemplate(TemplateType.WORKFLOW));

        when(organizationTemplateRepository.findAllByTypeOrderByName("WORKFLOW")).thenReturn(organizationTemplates);

        assertThat(organizationTemplateService.getOrganizationTemplates(TemplateType.WORKFLOW))
            .isEqualTo(organizationTemplates);
    }

    @Test
    void testFetchBySource() {
        UUID sourceWorkflowUuid = UUID.randomUUID();
        OrganizationTemplate projectTemplate = createOrganizationTemplate(TemplateType.PROJECT);
        OrganizationTemplate workflowTemplate = createOrganizationTemplate(TemplateType.WORKFLOW);

        when(organizationTemplateRepository.findByTypeAndSourceProjectId("PROJECT", 5L))
            .thenReturn(Optional.of(projectTemplate));
        when(
            organizationTemplateRepository.findByTypeAndSourceProjectIdAndSourceWorkflowUuid(
                "WORKFLOW", 5L, sourceWorkflowUuid))
                    .thenReturn(Optional.of(workflowTemplate));

        assertThat(organizationTemplateService.fetchBySource(TemplateType.PROJECT, 5L, null))
            .containsSame(projectTemplate);
        assertThat(organizationTemplateService.fetchBySource(TemplateType.WORKFLOW, 5L, sourceWorkflowUuid))
            .containsSame(workflowTemplate);
        assertThatThrownBy(() -> organizationTemplateService.fetchBySource(TemplateType.WORKFLOW, 5L, null))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testGetTemplateData() {
        OrganizationTemplate organizationTemplate = createOrganizationTemplate(TemplateType.PROJECT);

        organizationTemplate.setTemplate(OLD_FILE_ENTRY);

        when(organizationTemplateFileStorage.readFileToBytes(OLD_FILE_ENTRY)).thenReturn(DATA);

        assertThat(organizationTemplateService.getTemplateData(organizationTemplate)).isEqualTo(DATA);
    }

    @Test
    void testGetTemplateDataOfUnreadableFile(CapturedOutput capturedOutput) {
        UUID uuid = UUID.randomUUID();
        OrganizationTemplate organizationTemplate = createOrganizationTemplate(TemplateType.PROJECT);

        organizationTemplate.setTemplate(OLD_FILE_ENTRY);
        organizationTemplate.setUuid(uuid);

        when(organizationTemplateFileStorage.readFileToBytes(OLD_FILE_ENTRY))
            .thenThrow(new FileStorageException("The file is gone"));

        assertThatThrownBy(() -> organizationTemplateService.getTemplateData(organizationTemplate))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorMessageCode())
                    .isEqualTo("error.organizationTemplate.111"))
            .hasMessage(
                "The template content could not be read. Try again. If it keeps failing, ask an organization admin to "
                    +
                    "republish or remove the template.")
            .hasNoCause();

        assertThat(capturedOutput).contains(String.valueOf(uuid), "The file is gone");
    }

    @Test
    void testFileFailuresDoNotLogTheTemplateContent(CapturedOutput capturedOutput) {
        String url = "base64://" + "A".repeat(500) + "CONTENT_END";

        FileEntry fileEntry = new FileEntry("template.zip", "zip", "application/zip", url);

        OrganizationTemplate organizationTemplate = createOrganizationTemplate(TemplateType.PROJECT);

        when(organizationTemplateFileStorage.storeFileContent(anyString(), any())).thenReturn(fileEntry);
        when(organizationTemplateRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(organizationTemplateFileStorage.readFileToBytes(fileEntry))
            .thenThrow(new FileStorageException("Failed to open " + url, new IllegalStateException(url)));
        doThrow(new FileStorageException("Failed to delete " + url, new IllegalStateException(url)))
            .when(organizationTemplateFileStorage)
            .deleteFile(fileEntry);

        organizationTemplateService.create(organizationTemplate, DATA);

        completeTransaction(TransactionSynchronization.STATUS_UNKNOWN);
        completeTransaction(TransactionSynchronization.STATUS_ROLLED_BACK);

        assertThatThrownBy(() -> organizationTemplateService.getTemplateData(organizationTemplate))
            .isInstanceOf(ConfigurationException.class);

        assertThat(capturedOutput)
            .contains("Kept the organization template file", "Failed to delete organization template file",
                "Failed to read organization template file")
            .doesNotContain("CONTENT_END");
    }

    @Test
    void testCreateWithUnknownCommitOutcomeKeepsAndLogsTheNewFile(CapturedOutput capturedOutput) {
        mockStoreAndSave();

        organizationTemplateService.create(createOrganizationTemplate(TemplateType.PROJECT), DATA);

        completeTransaction(TransactionSynchronization.STATUS_UNKNOWN);

        assertThat(capturedOutput).contains("WARN", NEW_FILE_ENTRY.getUrl());

        verify(organizationTemplateFileStorage, never()).deleteFile(any());
    }

    @Test
    void testServiceNeverSwitchesTenant() {
        mockExistingOrganizationTemplate();
        mockStoreAndSave();

        try (MockedStatic<TenantContext> tenantContextMockedStatic = mockStatic(TenantContext.class)) {
            organizationTemplateService.create(createOrganizationTemplate(TemplateType.PROJECT), DATA);
            organizationTemplateService.replaceSnapshot(1L, DATA, 4, List.of(), 1);
            organizationTemplateService.updateDetails(1L, "Renamed", "", List.of());
            organizationTemplateService.delete(1L);
            organizationTemplateService.fetchOrganizationTemplate(UUID.randomUUID());
            organizationTemplateService.getOrganizationTemplates(TemplateType.PROJECT);

            commitTransaction();
            completeTransaction(TransactionSynchronization.STATUS_ROLLED_BACK);

            tenantContextMockedStatic.verify(() -> TenantContext.callWithTenantId(anyString(), any()), never());
            tenantContextMockedStatic.verify(() -> TenantContext.runWithTenantId(anyString(), any()), never());
            tenantContextMockedStatic.verify(() -> TenantContext.setCurrentTenantId(anyString()), never());
        }
    }

    private void commitTransaction() {
        for (TransactionSynchronization synchronization : TransactionSynchronizationManager.getSynchronizations()) {
            synchronization.afterCommit();
        }

        completeTransaction(TransactionSynchronization.STATUS_COMMITTED);
    }

    private void completeTransaction(int status) {
        for (TransactionSynchronization synchronization : TransactionSynchronizationManager.getSynchronizations()) {
            synchronization.afterCompletion(status);
        }
    }

    private OrganizationTemplate mockExistingOrganizationTemplate() {
        OrganizationTemplate organizationTemplate = createOrganizationTemplate(TemplateType.PROJECT);

        organizationTemplate.setId(1L);
        organizationTemplate.setUuid(UUID.randomUUID());
        organizationTemplate.setSnapshotDate(Instant.parse("2026-12-17T10:15:30Z"));
        organizationTemplate.setTemplate(OLD_FILE_ENTRY);

        when(organizationTemplateRepository.findById(1L)).thenReturn(Optional.of(organizationTemplate));

        return organizationTemplate;
    }

    private void mockSave() {
        when(organizationTemplateRepository.save(any()))
            .thenAnswer(invocation -> invocation.getArgument(0));
    }

    private void mockStoreAndSave() {
        when(organizationTemplateFileStorage.storeFileContent(anyString(), any())).thenReturn(NEW_FILE_ENTRY);

        mockSave();
    }

    private static OrganizationTemplate createOrganizationTemplate(TemplateType type) {
        return OrganizationTemplate.builder()
            .type(type)
            .name("Lead routing")
            .description("Routes leads")
            .sourceProjectId(5L)
            .sourceProjectVersion(1)
            .workflowCount(1)
            .build();
    }
}

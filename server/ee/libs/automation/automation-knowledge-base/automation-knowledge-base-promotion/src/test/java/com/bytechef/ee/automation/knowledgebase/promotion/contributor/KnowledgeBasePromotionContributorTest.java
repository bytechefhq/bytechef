/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.knowledgebase.promotion.contributor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.knowledgebase.facade.WorkspaceKnowledgeBaseFacade;
import com.bytechef.automation.knowledgebase.service.WorkspaceKnowledgeBaseService;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionPreview;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionResult;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.exception.EnvironmentPromotionErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBase;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
class KnowledgeBasePromotionContributorTest {

    private static final long SOURCE_ID = 1L;
    private static final long TARGET_ID = 2L;
    private static final long WORKSPACE_ID = 10L;

    @Mock
    private KnowledgeBaseService knowledgeBaseService;

    @Mock
    private WorkspaceKnowledgeBaseFacade workspaceKnowledgeBaseFacade;

    @Mock
    private WorkspaceKnowledgeBaseService workspaceKnowledgeBaseService;

    private KnowledgeBasePromotionContributor knowledgeBasePromotionContributor;

    @BeforeEach
    void beforeEach() {
        knowledgeBasePromotionContributor = new KnowledgeBasePromotionContributor(
            knowledgeBaseService, workspaceKnowledgeBaseFacade, workspaceKnowledgeBaseService);
    }

    @Test
    void testPreviewCreatesKnowledgeBaseWhenTargetIsMissing() {
        stubSource(knowledgeBase(SOURCE_ID, Environment.DEVELOPMENT, "Docs", 1024, List.of()));

        when(knowledgeBaseService.fetchKnowledgeBase("Docs", Environment.PRODUCTION.ordinal()))
            .thenReturn(Optional.empty());

        EnvironmentPromotionPreview preview = knowledgeBasePromotionContributor.preview(
            SOURCE_ID, Environment.DEVELOPMENT, Environment.PRODUCTION);

        assertThat(preview.existingTargetId()).isNull();
        assertThat(preview.changes()).singleElement()
            .satisfies(change -> {
                assertThat(change.kind()).isEqualTo(PromotionChange.Kind.CREATE);
                assertThat(change.assetType()).isEqualTo("KNOWLEDGE_BASE");
                assertThat(change.name()).isEqualTo("Docs");
            });
        assertThat(preview.warnings())
            .containsExactly("The knowledge base is created empty in Production; documents are not promoted.");
    }

    @Test
    void testPreviewUpdatesKnowledgeBaseWhenSettingsDiffer() {
        stubSource(knowledgeBase(SOURCE_ID, Environment.DEVELOPMENT, "Docs", 2048, List.of(5L)));
        stubTarget(knowledgeBase(TARGET_ID, Environment.PRODUCTION, "Docs", 1024, List.of()), WORKSPACE_ID);

        EnvironmentPromotionPreview preview = knowledgeBasePromotionContributor.preview(
            SOURCE_ID, Environment.DEVELOPMENT, Environment.PRODUCTION);

        assertThat(preview.existingTargetId()).isEqualTo(TARGET_ID);
        assertThat(preview.changes()).singleElement()
            .satisfies(change -> {
                assertThat(change.kind()).isEqualTo(PromotionChange.Kind.UPDATE);
                assertThat(change.detail()).isEqualTo("chunk settings, tags");
            });
        assertThat(preview.warnings()).containsExactly(
            "Existing documents in Production keep their current chunking; only new documents use the new settings.");
    }

    @Test
    void testPreviewHasNoChangesWhenTargetMatches() {
        stubSource(knowledgeBase(SOURCE_ID, Environment.DEVELOPMENT, "Docs", 1024, List.of(5L)));
        stubTarget(knowledgeBase(TARGET_ID, Environment.PRODUCTION, "Docs", 1024, List.of(5L)), WORKSPACE_ID);

        EnvironmentPromotionPreview preview = knowledgeBasePromotionContributor.preview(
            SOURCE_ID, Environment.DEVELOPMENT, Environment.PRODUCTION);

        assertThat(preview.changes()).isEmpty();
        assertThat(preview.warnings()).isEmpty();
    }

    @Test
    void testPreviewWarnsWhenNameIsTakenByAnotherWorkspace() {
        stubSource(knowledgeBase(SOURCE_ID, Environment.DEVELOPMENT, "Docs", 1024, List.of()));
        stubTarget(knowledgeBase(TARGET_ID, Environment.PRODUCTION, "Docs", 1024, List.of()), 99L);

        EnvironmentPromotionPreview preview = knowledgeBasePromotionContributor.preview(
            SOURCE_ID, Environment.DEVELOPMENT, Environment.PRODUCTION);

        assertThat(preview.existingTargetId()).isNull();
        assertThat(preview.changes()).isEmpty();
        assertThat(preview.warnings()).containsExactly(
            "Another workspace already has a knowledge base named 'Docs' in Production; the promotion will fail.");
    }

    @Test
    void testPreviewRejectsTheSameEnvironment() {
        assertThatThrownBy(
            () -> knowledgeBasePromotionContributor.preview(SOURCE_ID, Environment.STAGING, Environment.STAGING))
                .isInstanceOf(ConfigurationException.class)
                .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(EnvironmentPromotionErrorType.SAME_ENVIRONMENT.getErrorKey()));
    }

    @Test
    void testPreviewRejectsASourceOutsideTheSourceEnvironment() {
        when(knowledgeBaseService.getKnowledgeBases(List.of(SOURCE_ID)))
            .thenReturn(List.of(knowledgeBase(SOURCE_ID, Environment.STAGING, "Docs", 1024, List.of())));

        assertThatThrownBy(
            () -> knowledgeBasePromotionContributor.preview(
                SOURCE_ID, Environment.DEVELOPMENT, Environment.PRODUCTION))
                    .isInstanceOf(ConfigurationException.class)
                    .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                        .isEqualTo(EnvironmentPromotionErrorType.SOURCE_NOT_FOUND.getErrorKey()));
    }

    @Test
    void testPromoteClonesKnowledgeBaseAndCopiesTags() {
        stubSource(knowledgeBase(SOURCE_ID, Environment.DEVELOPMENT, "Docs", 1024, List.of(5L, 6L)));

        when(knowledgeBaseService.fetchKnowledgeBase("Docs", Environment.PRODUCTION.ordinal()))
            .thenReturn(Optional.empty());
        when(workspaceKnowledgeBaseFacade.cloneWorkspaceKnowledgeBase(
            SOURCE_ID, WORKSPACE_ID, Environment.PRODUCTION.ordinal(), null))
                .thenReturn(knowledgeBase(TARGET_ID, Environment.PRODUCTION, "Docs", 1024, List.of()));

        EnvironmentPromotionResult result = knowledgeBasePromotionContributor.promote(
            SOURCE_ID, Environment.DEVELOPMENT, Environment.PRODUCTION, Map.of(), null);

        assertThat(result.targetId()).isEqualTo(TARGET_ID);
        assertThat(result.created()).isTrue();

        verify(knowledgeBaseService).updateKnowledgeBaseTagIds(TARGET_ID, List.of(5L, 6L));
    }

    @Test
    void testPromoteUpdatesTheExistingKnowledgeBase() {
        KnowledgeBase sourceKnowledgeBase = knowledgeBase(SOURCE_ID, Environment.DEVELOPMENT, "Docs", 2048, List.of());

        sourceKnowledgeBase.setDescription("Product docs");

        stubSource(sourceKnowledgeBase);
        stubTarget(knowledgeBase(TARGET_ID, Environment.PRODUCTION, "Docs", 1024, List.of(5L)), WORKSPACE_ID);

        EnvironmentPromotionResult result = knowledgeBasePromotionContributor.promote(
            SOURCE_ID, Environment.DEVELOPMENT, Environment.PRODUCTION, Map.of(), null);

        assertThat(result.targetId()).isEqualTo(TARGET_ID);
        assertThat(result.created()).isFalse();

        ArgumentCaptor<KnowledgeBase> knowledgeBaseArgumentCaptor = ArgumentCaptor.forClass(KnowledgeBase.class);

        verify(workspaceKnowledgeBaseFacade).updateKnowledgeBase(eq(TARGET_ID), knowledgeBaseArgumentCaptor.capture());

        KnowledgeBase updatedKnowledgeBase = knowledgeBaseArgumentCaptor.getValue();

        assertThat(updatedKnowledgeBase.getName()).isEqualTo("Docs");
        assertThat(updatedKnowledgeBase.getDescription()).isEqualTo("Product docs");
        assertThat(updatedKnowledgeBase.getMaxChunkSize()).isEqualTo(2048);

        verify(knowledgeBaseService).updateKnowledgeBaseTagIds(TARGET_ID, List.of());
        verify(workspaceKnowledgeBaseFacade, never()).cloneWorkspaceKnowledgeBase(any(), any(), anyLong(), any());
    }

    @Test
    void testPromoteDoesNotWriteWhenTargetMatches() {
        stubSource(knowledgeBase(SOURCE_ID, Environment.DEVELOPMENT, "Docs", 1024, List.of()));
        stubTarget(knowledgeBase(TARGET_ID, Environment.PRODUCTION, "Docs", 1024, List.of()), WORKSPACE_ID);

        EnvironmentPromotionResult result = knowledgeBasePromotionContributor.promote(
            SOURCE_ID, Environment.DEVELOPMENT, Environment.PRODUCTION, Map.of(), null);

        assertThat(result.created()).isFalse();

        verify(workspaceKnowledgeBaseFacade, never()).updateKnowledgeBase(anyLong(), any());
        verify(knowledgeBaseService, never()).updateKnowledgeBaseTagIds(anyLong(), any());
    }

    @Test
    void testPromoteRejectsANameTakenByAnotherWorkspace() {
        stubSource(knowledgeBase(SOURCE_ID, Environment.DEVELOPMENT, "Docs", 1024, List.of()));
        stubTarget(knowledgeBase(TARGET_ID, Environment.PRODUCTION, "Docs", 1024, List.of()), 99L);

        assertThatThrownBy(
            () -> knowledgeBasePromotionContributor.promote(
                SOURCE_ID, Environment.DEVELOPMENT, Environment.PRODUCTION, Map.of(), null))
                    .isInstanceOf(ConfigurationException.class)
                    .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                        .isEqualTo(EnvironmentPromotionErrorType.TARGET_NAME_CONFLICT.getErrorKey()));

        verify(workspaceKnowledgeBaseFacade, never()).updateKnowledgeBase(anyLong(), any());
    }

    private void stubSource(KnowledgeBase sourceKnowledgeBase) {
        when(knowledgeBaseService.getKnowledgeBases(List.of(SOURCE_ID))).thenReturn(List.of(sourceKnowledgeBase));
        when(workspaceKnowledgeBaseService.fetchWorkspaceId(SOURCE_ID)).thenReturn(Optional.of(WORKSPACE_ID));
    }

    private void stubTarget(KnowledgeBase targetKnowledgeBase, long workspaceId) {
        when(knowledgeBaseService.fetchKnowledgeBase(
            targetKnowledgeBase.getName(), targetKnowledgeBase.getEnvironment()
                .ordinal()))
                    .thenReturn(Optional.of(targetKnowledgeBase));
        when(workspaceKnowledgeBaseService.fetchWorkspaceId(targetKnowledgeBase.getId()))
            .thenReturn(Optional.of(workspaceId));
    }

    private static KnowledgeBase knowledgeBase(
        long id, Environment environment, String name, int maxChunkSize, List<Long> tagIds) {

        KnowledgeBase knowledgeBase = new KnowledgeBase();

        knowledgeBase.setId(id);
        knowledgeBase.setEnvironment(environment);
        knowledgeBase.setName(name);
        knowledgeBase.setMaxChunkSize(maxChunkSize);
        knowledgeBase.setTagIds(tagIds);

        return knowledgeBase;
    }
}

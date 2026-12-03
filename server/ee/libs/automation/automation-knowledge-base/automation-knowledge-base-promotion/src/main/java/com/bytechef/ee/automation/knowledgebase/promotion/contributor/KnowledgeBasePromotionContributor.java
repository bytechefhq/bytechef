/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.knowledgebase.promotion.contributor;

import com.bytechef.automation.knowledgebase.facade.WorkspaceKnowledgeBaseFacade;
import com.bytechef.automation.knowledgebase.service.WorkspaceKnowledgeBaseService;
import com.bytechef.ee.automation.configuration.promotion.connection.PromotionConnectionScope;
import com.bytechef.ee.automation.promotion.contributor.EnvironmentPromotionContributor;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionPreview;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionResult;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.exception.EnvironmentPromotionErrorType;
import com.bytechef.ee.automation.promotion.util.PromotionChangeHashes;
import com.bytechef.ee.automation.promotion.util.PromotionEnvironmentUtils;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBase;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class KnowledgeBasePromotionContributor implements EnvironmentPromotionContributor {

    public static final String RESOURCE_TYPE = "KNOWLEDGE_BASE";

    private static final String KNOWLEDGE_BASE_ASSET_TYPE = "KNOWLEDGE_BASE";

    private final KnowledgeBaseService knowledgeBaseService;
    private final WorkspaceKnowledgeBaseFacade workspaceKnowledgeBaseFacade;
    private final WorkspaceKnowledgeBaseService workspaceKnowledgeBaseService;

    @SuppressFBWarnings("EI")
    public KnowledgeBasePromotionContributor(
        KnowledgeBaseService knowledgeBaseService, WorkspaceKnowledgeBaseFacade workspaceKnowledgeBaseFacade,
        WorkspaceKnowledgeBaseService workspaceKnowledgeBaseService) {

        this.knowledgeBaseService = knowledgeBaseService;
        this.workspaceKnowledgeBaseFacade = workspaceKnowledgeBaseFacade;
        this.workspaceKnowledgeBaseService = workspaceKnowledgeBaseService;
    }

    @Override
    public String getResourceType() {
        return RESOURCE_TYPE;
    }

    @Override
    public PlatformType getPlatformType() {
        return PlatformType.AUTOMATION;
    }

    @Override
    @PreAuthorize("hasPermission(#sourceId, 'KnowledgeBase', 'KNOWLEDGE_BASE_EDIT')")
    @Transactional(readOnly = true)
    public EnvironmentPromotionPreview preview(
        long sourceId, Environment sourceEnvironment, Environment targetEnvironment) {

        checkEnvironments(sourceId, sourceEnvironment, targetEnvironment);

        KnowledgeBase sourceKnowledgeBase = getSourceKnowledgeBase(sourceId, sourceEnvironment);
        long workspaceId = getWorkspaceId(sourceId);

        String environmentName = PromotionEnvironmentUtils.displayName(targetEnvironment);
        String name = sourceKnowledgeBase.getName();
        List<PromotionChange> changes = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        Optional<KnowledgeBase> targetKnowledgeBaseOptional = knowledgeBaseService.fetchKnowledgeBase(
            name, targetEnvironment.ordinal());

        if (targetKnowledgeBaseOptional.isEmpty()) {
            changes.add(
                new PromotionChange(
                    PromotionChange.Kind.CREATE, KNOWLEDGE_BASE_ASSET_TYPE, name, null, name, null, false));

            warnings.add(
                "The knowledge base is created empty in %s; documents are not promoted.".formatted(environmentName));

            return preview(sourceId, sourceEnvironment, targetEnvironment, null, changes, warnings);
        }

        KnowledgeBase targetKnowledgeBase = targetKnowledgeBaseOptional.get();

        if (!belongsToWorkspace(targetKnowledgeBase, workspaceId)) {
            warnings.add(
                "Another workspace already has a knowledge base named '%s' in %s; the promotion will fail."
                    .formatted(name, environmentName));

            return preview(sourceId, sourceEnvironment, targetEnvironment, null, changes, warnings);
        }

        List<String> changedSettings = changedSettings(sourceKnowledgeBase, targetKnowledgeBase);

        if (!changedSettings.isEmpty()) {
            changes.add(
                new PromotionChange(
                    PromotionChange.Kind.UPDATE, KNOWLEDGE_BASE_ASSET_TYPE, name, null, name,
                    String.join(", ", changedSettings), false));
        }

        if (!sameChunkSettings(sourceKnowledgeBase, targetKnowledgeBase)) {
            warnings.add(
                "Existing documents in %s keep their current chunking; only new documents use the new settings."
                    .formatted(environmentName));
        }

        return preview(sourceId, sourceEnvironment, targetEnvironment, targetKnowledgeBase, changes, warnings);
    }

    @Override
    @PreAuthorize("hasPermission(#sourceId, 'KnowledgeBase', 'KNOWLEDGE_BASE_EDIT')")
    @Transactional
    public EnvironmentPromotionResult promote(
        long sourceId, Environment sourceEnvironment, Environment targetEnvironment,
        Map<Long, Long> connectionMappings, @Nullable String expectedDestructiveChangesHash) {

        checkEnvironments(sourceId, sourceEnvironment, targetEnvironment);

        PromotionConnectionScope.checkMappedConnectionsBelongToSource(Set.of(), connectionMappings);

        PromotionChangeHashes.checkNotStale(
            expectedDestructiveChangesHash, PromotionChangeHashes.destructiveChangesHash(List.of()));

        KnowledgeBase sourceKnowledgeBase = getSourceKnowledgeBase(sourceId, sourceEnvironment);
        long workspaceId = getWorkspaceId(sourceId);

        Optional<KnowledgeBase> targetKnowledgeBaseOptional = knowledgeBaseService.fetchKnowledgeBase(
            sourceKnowledgeBase.getName(), targetEnvironment.ordinal());

        if (targetKnowledgeBaseOptional.isEmpty()) {
            KnowledgeBase createdKnowledgeBase = workspaceKnowledgeBaseFacade.cloneWorkspaceKnowledgeBase(
                sourceId, workspaceId, targetEnvironment.ordinal(), null);

            knowledgeBaseService.updateKnowledgeBaseTagIds(
                createdKnowledgeBase.getId(), sourceKnowledgeBase.getTagIds());

            return new EnvironmentPromotionResult(createdKnowledgeBase.getId(), true, null, List.of());
        }

        KnowledgeBase targetKnowledgeBase = targetKnowledgeBaseOptional.get();

        if (!belongsToWorkspace(targetKnowledgeBase, workspaceId)) {
            throw new ConfigurationException(
                "Another workspace already has a knowledge base named '%s' in %s".formatted(
                    sourceKnowledgeBase.getName(), PromotionEnvironmentUtils.displayName(targetEnvironment)),
                EnvironmentPromotionErrorType.TARGET_NAME_CONFLICT);
        }

        if (!changedSettings(sourceKnowledgeBase, targetKnowledgeBase).isEmpty()) {
            workspaceKnowledgeBaseFacade.updateKnowledgeBase(
                targetKnowledgeBase.getId(), settingsOf(sourceKnowledgeBase, targetKnowledgeBase.getName()));

            knowledgeBaseService.updateKnowledgeBaseTagIds(
                targetKnowledgeBase.getId(), sourceKnowledgeBase.getTagIds());
        }

        return new EnvironmentPromotionResult(targetKnowledgeBase.getId(), false, null, List.of());
    }

    private boolean belongsToWorkspace(KnowledgeBase knowledgeBase, long workspaceId) {
        Optional<Long> workspaceIdOptional = workspaceKnowledgeBaseService.fetchWorkspaceId(knowledgeBase.getId());

        return workspaceIdOptional.isPresent() && workspaceIdOptional.get() == workspaceId;
    }

    private static List<String> changedSettings(KnowledgeBase sourceKnowledgeBase, KnowledgeBase targetKnowledgeBase) {
        List<String> changedSettings = new ArrayList<>();

        if (!Objects.equals(
            Objects.requireNonNullElse(sourceKnowledgeBase.getDescription(), ""),
            Objects.requireNonNullElse(targetKnowledgeBase.getDescription(), ""))) {

            changedSettings.add("description");
        }

        if (!sameChunkSettings(sourceKnowledgeBase, targetKnowledgeBase)) {
            changedSettings.add("chunk settings");
        }

        if (!Objects.equals(
            new HashSet<>(sourceKnowledgeBase.getTagIds()), new HashSet<>(targetKnowledgeBase.getTagIds()))) {

            changedSettings.add("tags");
        }

        return changedSettings;
    }

    private static void checkEnvironments(
        long sourceId, Environment sourceEnvironment, Environment targetEnvironment) {

        if (sourceEnvironment == targetEnvironment) {
            throw new ConfigurationException(
                "Knowledge base id=%s is already in %s".formatted(sourceId, targetEnvironment),
                EnvironmentPromotionErrorType.SAME_ENVIRONMENT);
        }
    }

    private KnowledgeBase getSourceKnowledgeBase(long sourceId, Environment sourceEnvironment) {
        List<KnowledgeBase> knowledgeBases = knowledgeBaseService.getKnowledgeBases(List.of(sourceId));

        return knowledgeBases.stream()
            .filter(knowledgeBase -> knowledgeBase.getEnvironment() == sourceEnvironment)
            .findFirst()
            .orElseThrow(() -> new ConfigurationException(
                "Knowledge base id=%s does not exist in %s".formatted(sourceId, sourceEnvironment),
                EnvironmentPromotionErrorType.SOURCE_NOT_FOUND));
    }

    private long getWorkspaceId(long sourceId) {
        Optional<Long> workspaceIdOptional = workspaceKnowledgeBaseService.fetchWorkspaceId(sourceId);

        return workspaceIdOptional.orElseThrow(() -> new ConfigurationException(
            "Knowledge base id=%s does not belong to a workspace".formatted(sourceId),
            EnvironmentPromotionErrorType.SOURCE_NOT_FOUND));
    }

    private static EnvironmentPromotionPreview preview(
        long sourceId, Environment sourceEnvironment, Environment targetEnvironment,
        @Nullable KnowledgeBase targetKnowledgeBase, List<PromotionChange> changes, List<String> warnings) {

        return new EnvironmentPromotionPreview(
            RESOURCE_TYPE, sourceId, sourceEnvironment, targetEnvironment,
            targetKnowledgeBase == null ? null : targetKnowledgeBase.getId(),
            targetKnowledgeBase == null ? null : targetKnowledgeBase.getName(), List.of(), warnings, changes,
            PromotionChangeHashes.destructiveChangesHash(changes));
    }

    private static boolean sameChunkSettings(KnowledgeBase sourceKnowledgeBase, KnowledgeBase targetKnowledgeBase) {
        return sourceKnowledgeBase.getMaxChunkSize() == targetKnowledgeBase.getMaxChunkSize() &&
            sourceKnowledgeBase.getMinChunkSizeChars() == targetKnowledgeBase.getMinChunkSizeChars() &&
            sourceKnowledgeBase.getOverlap() == targetKnowledgeBase.getOverlap();
    }

    private static KnowledgeBase settingsOf(KnowledgeBase sourceKnowledgeBase, String name) {
        KnowledgeBase knowledgeBase = new KnowledgeBase();

        knowledgeBase.setName(name);
        knowledgeBase.setDescription(sourceKnowledgeBase.getDescription());
        knowledgeBase.setMaxChunkSize(sourceKnowledgeBase.getMaxChunkSize());
        knowledgeBase.setMinChunkSizeChars(sourceKnowledgeBase.getMinChunkSizeChars());
        knowledgeBase.setOverlap(sourceKnowledgeBase.getOverlap());

        return knowledgeBase;
    }
}

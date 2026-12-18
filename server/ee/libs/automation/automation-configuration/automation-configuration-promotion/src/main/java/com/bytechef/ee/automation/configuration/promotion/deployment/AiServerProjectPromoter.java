/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.promotion.deployment;

import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.ee.automation.configuration.promotion.deployment.ProjectDeploymentPromoter.SyncResult;
import com.bytechef.ee.automation.configuration.promotion.deployment.ProjectWorkflowMappingReconciler.Mapping;
import com.bytechef.ee.automation.configuration.promotion.deployment.ProjectWorkflowMappingReconciler.MappingPlan;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.dto.PromotionChange.Kind;
import com.bytechef.ee.automation.promotion.util.ExistingTargetConnectionMap;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.LongFunction;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AiServerProjectPromoter {

    private final ProjectDeploymentPromoter projectDeploymentPromoter;
    private final ProjectWorkflowMappingReconciler projectWorkflowMappingReconciler;

    @SuppressFBWarnings("EI")
    public AiServerProjectPromoter(
        ProjectDeploymentPromoter projectDeploymentPromoter,
        ProjectWorkflowMappingReconciler projectWorkflowMappingReconciler) {

        this.projectDeploymentPromoter = projectDeploymentPromoter;
        this.projectWorkflowMappingReconciler = projectWorkflowMappingReconciler;
    }

    public SyncResult promoteProject(
        SourceProjectView sourceProject, long targetServerId,
        Map<Long, Deque<TargetProject>> targetProjectsByProjectId, Map<Long, Long> requestedMappings,
        ExistingTargetConnectionMap existingTargetConnectionMap, Map<Long, Long> suggestedMappings,
        AiServerProjectStore aiServerProjectStore) {

        ProjectDeployment sourceProjectDeployment = sourceProject.projectDeployment();

        long projectId = getProjectId(sourceProjectDeployment);

        TargetProject existingTargetProject = pollTargetProject(targetProjectsByProjectId, projectId);
        boolean projectIsNew = existingTargetProject == null;
        TargetProject targetProject;

        if (existingTargetProject == null) {
            targetProject = aiServerProjectStore.createTargetProject(
                targetServerId, projectId, sourceProjectDeployment.getProjectVersion());
        } else {
            targetProject = existingTargetProject;
        }

        long aiServerProjectId = targetProject.id();
        ProjectDeployment targetProjectDeployment = targetProject.projectDeployment();

        MappingPlan mappingPlan = projectWorkflowMappingReconciler.planMappings(
            sourceProjectDeployment, targetProjectDeployment, aiServerProjectStore.mappings(aiServerProjectId),
            sourceProject.parameters());

        projectWorkflowMappingReconciler.deleteStaleMappings(mappingPlan, aiServerProjectStore::deleteMapping);

        SyncResult syncResult = projectDeploymentPromoter.sync(
            sourceProjectDeployment, targetProjectDeployment, requestedMappings, existingTargetConnectionMap,
            suggestedMappings, projectIsNew);

        projectWorkflowMappingReconciler.syncMappings(
            mappingPlan, syncResult.workflowIdMapping(),
            projectDeploymentWorkflowId -> aiServerProjectStore.createMapping(
                aiServerProjectId, projectDeploymentWorkflowId),
            aiServerProjectStore::updateMappingParameters);

        return syncResult;
    }

    public ExistingTargetConnectionMap existingTargetConnectionMap(
        List<SourceProjectView> sourceProjects, Map<Long, Deque<TargetProject>> targetProjectsByProjectId) {

        Map<Long, Deque<TargetProject>> remainingTargetProjectsByProjectId = copyTargetProjects(
            targetProjectsByProjectId);
        ExistingTargetConnectionMap existingTargetConnectionMap = new ExistingTargetConnectionMap();

        for (SourceProjectView sourceProject : sourceProjects) {
            ProjectDeployment sourceProjectDeployment = sourceProject.projectDeployment();

            TargetProject targetProject = pollTargetProject(
                remainingTargetProjectsByProjectId, getProjectId(sourceProjectDeployment));

            if (targetProject != null) {
                existingTargetConnectionMap.addAll(
                    projectDeploymentPromoter.existingTargetConnectionMap(
                        sourceProjectDeployment, targetProject.projectDeployment()));
            }
        }

        return existingTargetConnectionMap;
    }

    public List<String> predictMissingConnectionWarnings(
        List<SourceProjectView> sourceProjects, Map<Long, Deque<TargetProject>> targetProjectsByProjectId,
        ExistingTargetConnectionMap existingTargetConnectionMap, Map<Long, Long> suggestedMappings) {

        Map<Long, Deque<TargetProject>> remainingTargetProjectsByProjectId = copyTargetProjects(
            targetProjectsByProjectId);
        List<String> warnings = new ArrayList<>();

        for (SourceProjectView sourceProject : sourceProjects) {
            ProjectDeployment sourceProjectDeployment = sourceProject.projectDeployment();

            TargetProject targetProject = pollTargetProject(
                remainingTargetProjectsByProjectId, getProjectId(sourceProjectDeployment));

            warnings.addAll(
                projectDeploymentPromoter.predictMissingConnectionWarnings(
                    sourceProjectDeployment, targetProject == null ? null : targetProject.projectDeployment(),
                    existingTargetConnectionMap, suggestedMappings));
        }

        return warnings;
    }

    private static Map<Long, Deque<TargetProject>> copyTargetProjects(
        Map<Long, Deque<TargetProject>> targetProjectsByProjectId) {

        Map<Long, Deque<TargetProject>> copiedTargetProjectsByProjectId = new LinkedHashMap<>();

        for (Map.Entry<Long, Deque<TargetProject>> entry : targetProjectsByProjectId.entrySet()) {
            copiedTargetProjectsByProjectId.put(entry.getKey(), new ArrayDeque<>(entry.getValue()));
        }

        return copiedTargetProjectsByProjectId;
    }

    public List<PromotionChange> predictProjectChanges(
        List<SourceProjectView> sourceProjects, Map<Long, Deque<TargetProject>> targetProjectsByProjectId,
        String projectAssetType, LongFunction<String> projectNames, AiServerProjectStore aiServerProjectStore) {

        Map<Long, Deque<TargetProject>> remainingTargetProjectsByProjectId = copyTargetProjects(
            targetProjectsByProjectId);
        List<PromotionChange> changes = new ArrayList<>();

        for (SourceProjectView sourceProject : sourceProjects) {
            ProjectDeployment sourceProjectDeployment = sourceProject.projectDeployment();

            long projectId = getProjectId(sourceProjectDeployment);

            String projectName = projectNames.apply(projectId);
            TargetProject targetProject = pollTargetProject(remainingTargetProjectsByProjectId, projectId);

            if (targetProject == null) {
                MappingPlan newProjectMappingPlan = projectWorkflowMappingReconciler.planMappings(
                    sourceProjectDeployment, null, List.of(), sourceProject.parameters());

                changes.add(
                    projectChange(
                        Kind.CREATE, projectAssetType, projectId, sourceProjectDeployment, projectName,
                        ProjectVersionDetails.version(sourceProjectDeployment.getProjectVersion())));
                changes.addAll(
                    keyByDeployment(
                        projectDeploymentPromoter.predictWorkflowChanges(sourceProjectDeployment, null, projectName),
                        sourceProjectDeployment, null));
                changes.addAll(
                    keyByDeployment(
                        projectWorkflowMappingReconciler.predictChanges(newProjectMappingPlan, projectName),
                        sourceProjectDeployment, null));

                continue;
            }

            ProjectDeployment targetProjectDeployment = targetProject.projectDeployment();

            if (targetProjectDeployment.getProjectVersion() != sourceProjectDeployment.getProjectVersion()) {
                changes.add(
                    projectChange(
                        Kind.UPDATE, projectAssetType, projectId, targetProjectDeployment, projectName,
                        ProjectVersionDetails.versionMove(
                            targetProjectDeployment.getProjectVersion(), sourceProjectDeployment.getProjectVersion())));
            }

            changes.addAll(
                keyByDeployment(
                    projectDeploymentPromoter.predictWorkflowChanges(
                        sourceProjectDeployment, targetProjectDeployment, projectName),
                    sourceProjectDeployment, targetProjectDeployment));

            MappingPlan mappingPlan = projectWorkflowMappingReconciler.planMappings(
                sourceProjectDeployment, targetProjectDeployment, aiServerProjectStore.mappings(targetProject.id()),
                sourceProject.parameters());

            changes.addAll(
                keyByDeployment(
                    projectWorkflowMappingReconciler.predictChanges(mappingPlan, projectName), sourceProjectDeployment,
                    targetProjectDeployment));
        }

        for (Deque<TargetProject> staleTargetProjects : remainingTargetProjectsByProjectId.values()) {
            for (TargetProject staleTargetProject : staleTargetProjects) {
                ProjectDeployment staleProjectDeployment = staleTargetProject.projectDeployment();

                long projectId = getProjectId(staleProjectDeployment);

                changes.add(
                    projectChange(
                        Kind.DELETE, projectAssetType, projectId, staleProjectDeployment,
                        projectNames.apply(projectId),
                        ProjectVersionDetails.version(staleProjectDeployment.getProjectVersion())));
            }
        }

        return changes;
    }

    private static List<PromotionChange> keyByDeployment(
        List<PromotionChange> changes, ProjectDeployment sourceProjectDeployment,
        @Nullable ProjectDeployment targetProjectDeployment) {

        List<PromotionChange> keyedChanges = new ArrayList<>();

        for (PromotionChange change : changes) {
            ProjectDeployment keyProjectDeployment =
                change.kind() == Kind.CREATE || targetProjectDeployment == null
                    ? sourceProjectDeployment : targetProjectDeployment;

            keyedChanges.add(
                new PromotionChange(
                    change.kind(), change.assetType(), keyProjectDeployment.getUuid() + ":" + change.key(),
                    change.parentName(), change.name(), change.detail(), change.destructive()));
        }

        return keyedChanges;
    }

    private static PromotionChange projectChange(
        Kind kind, String projectAssetType, long projectId, ProjectDeployment projectDeployment, String projectName,
        @Nullable String detail) {

        return new PromotionChange(
            kind, projectAssetType, projectId + ":" + projectDeployment.getUuid(), null, projectName, detail,
            kind == Kind.DELETE);
    }

    public static Map<Long, Deque<TargetProject>> groupByProjectId(List<TargetProject> targetProjects) {
        Map<Long, Deque<TargetProject>> targetProjectsByProjectId = new LinkedHashMap<>();

        for (TargetProject targetProject : targetProjects) {
            Deque<TargetProject> deque = targetProjectsByProjectId.computeIfAbsent(
                getProjectId(targetProject.projectDeployment()), id -> new ArrayDeque<>());

            deque.addLast(targetProject);
        }

        return targetProjectsByProjectId;
    }

    public static long getProjectId(ProjectDeployment projectDeployment) {
        return Objects.requireNonNull(projectDeployment.getProjectId(), "projectId");
    }

    @Nullable
    public static TargetProject pollTargetProject(
        Map<Long, Deque<TargetProject>> targetProjectsByProjectId, long projectId) {

        Deque<TargetProject> targetProjects = targetProjectsByProjectId.get(projectId);

        return targetProjects == null ? null : targetProjects.pollFirst();
    }

    public static void addAmbiguousSourceProjectWarnings(
        List<String> warnings, List<ProjectDeployment> sourceProjectDeployments, String serverKind) {

        Set<Long> seenProjectIds = new LinkedHashSet<>();
        Set<Long> duplicateProjectIds = new LinkedHashSet<>();

        for (ProjectDeployment sourceProjectDeployment : sourceProjectDeployments) {
            if (!seenProjectIds.add(getProjectId(sourceProjectDeployment))) {
                duplicateProjectIds.add(getProjectId(sourceProjectDeployment));
            }
        }

        for (Long duplicateProjectId : duplicateProjectIds) {
            warnings.add(ambiguousProjectWarning("source", serverKind, duplicateProjectId));
        }
    }

    public static void addAmbiguousTargetProjectWarnings(
        List<String> warnings, Map<Long, Deque<TargetProject>> targetProjectsByProjectId, String serverKind) {

        for (Map.Entry<Long, Deque<TargetProject>> entry : targetProjectsByProjectId.entrySet()) {
            Deque<TargetProject> targetProjects = entry.getValue();

            if (targetProjects.size() > 1) {
                warnings.add(ambiguousProjectWarning("target", serverKind, entry.getKey()));
            }
        }
    }

    private static String ambiguousProjectWarning(String side, String serverKind, long projectId) {
        return "The %s %s exposes project %s more than once; entries are matched in ascending id order"
            .formatted(side, serverKind, projectId);
    }

    @SuppressFBWarnings("EI")
    public record TargetProject(long id, ProjectDeployment projectDeployment) {
    }

    @SuppressFBWarnings("EI")
    public record SourceProjectView(
        ProjectDeployment projectDeployment, Map<Long, Map<String, ?>> parameters) {
    }

    public interface AiServerProjectStore {

        TargetProject createTargetProject(long targetServerId, long projectId, int projectVersion);

        List<Mapping> mappings(long aiServerProjectId);

        long createMapping(long aiServerProjectId, long projectDeploymentWorkflowId);

        void deleteMapping(long mappingId);

        void updateMappingParameters(long mappingId, Map<String, ?> parameters);
    }
}

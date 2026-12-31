/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.assetfile.facade.AssetFileSystemFacade;
import com.bytechef.automation.assetfile.service.AssetFileService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.workflow.CallableWorkflowChecker;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.AppPublishReviewDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.ByteChefAppDraftFiles.StoredDraft;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.service.AppNeedsProposalService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.ee.automation.app.util.AppHashes;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@Transactional
@ConditionalOnEEVersion
public class AppProjectContents {

    public static final String CONTENT_DIRECTORY = AppContentFiles.CONTENT_DIRECTORY;

    private static final Logger log = LoggerFactory.getLogger(AppProjectContents.class);

    private static final int MAX_NAME_LENGTH = 256;
    private static final String PROJECT_ID = "projectId";

    private final AppAuditPublisher appAuditPublisher;
    private final AppNeedNormalizer appNeedNormalizer;
    private final AppNeedsProposalService appNeedsProposalService;
    private final AppPreviews appPreviews;
    private final AppPublishReviews appPublishReviews;
    private final AppProjectAccess appProjectAccess;
    private final AppRemover appRemover;
    private final AppService appService;
    private final AppVersionService appVersionService;
    private final ByteChefAppDraftFiles byteChefAppDraftFiles;
    private final ByteChefAppSourceFiles byteChefAppSourceFiles;
    private final TransactionTemplate nestedTransactionTemplate;
    private final ProjectOwnershipService projectOwnershipService;
    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;
    private final UserService userService;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public AppProjectContents(
        AppAuditPublisher appAuditPublisher, AppFileStorage appFileStorage,
        AppNeedsProposalService appNeedsProposalService, AppPreviews appPreviews,
        AppProjectAccess appProjectAccess, AppRemover appRemover, AppService appService,
        AppVersionService appVersionService, ObjectProvider<AssetFileService> assetFileServiceProvider,
        ObjectProvider<AssetFileSystemFacade> assetFileSystemFacadeProvider,
        CallableWorkflowChecker callableWorkflowChecker, PlatformTransactionManager platformTransactionManager,
        ProjectOwnershipService projectOwnershipService,
        ProjectService projectService, ProjectWorkflowService projectWorkflowService, UserService userService,
        WorkflowService workflowService) {

        this.appAuditPublisher = appAuditPublisher;
        this.appPreviews = appPreviews;
        this.appNeedNormalizer = new AppNeedNormalizer(
            appProjectAccess, callableWorkflowChecker, projectService, projectWorkflowService, workflowService);
        this.appNeedsProposalService = appNeedsProposalService;
        this.appProjectAccess = appProjectAccess;
        this.appRemover = appRemover;
        this.appService = appService;
        this.appVersionService = appVersionService;
        this.byteChefAppDraftFiles = new ByteChefAppDraftFiles(
            assetFileServiceProvider, assetFileSystemFacadeProvider);
        this.appPublishReviews = new AppPublishReviews(
            byteChefAppDraftFiles, callableWorkflowChecker, projectWorkflowService);
        this.byteChefAppSourceFiles = new ByteChefAppSourceFiles(appFileStorage);
        this.nestedTransactionTemplate = new TransactionTemplate(platformTransactionManager);

        this.nestedTransactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_NESTED);

        this.projectOwnershipService = projectOwnershipService;
        this.projectService = projectService;
        this.projectWorkflowService = projectWorkflowService;
        this.userService = userService;
        this.workflowService = workflowService;
    }

    public void duplicate(long sourceProjectId, long duplicateProjectId) {
        List<App> apps = appService.getProjectApps(sourceProjectId);

        if (apps.isEmpty()) {
            return;
        }

        Project sourceProject = projectService.getProject(sourceProjectId);
        Project duplicateProject = projectService.getProject(duplicateProjectId);

        UUID duplicateProjectUuid = getUuid(duplicateProject);

        Map<String, String> workflowLabels = getWorkflowLabels(
            sourceProjectId, sourceProject.getLastProjectVersion());
        DraftNames draftNames = getDraftNames(duplicateProjectId);
        DraftWorkflows draftWorkflows = getDraftWorkflows(duplicateProject);

        for (App app : apps) {
            AppContent draftContent = readDraftContent(app, workflowLabels);

            AppContent appContent = new AppContent(
                String.valueOf(UUID.randomUUID()), draftContent.name(), draftContent.description(),
                draftContent.kind(),
                replaceProject(draftContent.needs(), getUuid(sourceProject), duplicateProjectUuid),
                draftContent.workflowLabels(), draftContent.source());

            App createdApp = create(
                duplicateProject, appContent, storeSource(duplicateProject, null, appContent), draftNames,
                draftWorkflows);

            appService.updateCategory(createdApp.getId(), app.getCategoryId());
            appService.updateTags(createdApp.getId(), app.getTagIds());
        }
    }

    @Transactional(readOnly = true)
    public Map<String, byte[]> export(long projectId, int projectVersion) {
        Project project = projectService.getProject(projectId);

        Map<Long, AppVersion> appVersions = getAppVersions(projectId, projectVersion);
        Map<String, String> workflowLabels = getWorkflowLabels(projectId, projectVersion);

        List<AppContent> appContents = new ArrayList<>();

        for (App app : appService.getAllProjectApps(projectId)) {
            AppVersion appVersion = appVersions.get(app.getId());

            if (appVersion != null) {
                appContents.add(
                    newContent(app, appVersion.getNeeds(), workflowLabels, readVersionSource(app, appVersion)));
            } else if (projectVersion == project.getLastProjectVersion() && app.isInDraft()) {
                appContents.add(readDraftContent(app, workflowLabels));
            }
        }

        return AppContentFiles.write(appContents, getUuid(project));
    }

    public void importFiles(long projectId, Map<String, byte[]> files) {
        appService.lockProject(projectId);

        Project project = projectService.getProject(projectId);

        List<AppContent> appContents = AppContentFiles.read(files, getUuid(project));

        if (appContents.isEmpty()) {
            return;
        }

        AppProjectChecks.checkSupported(projectOwnershipService, projectId);

        Map<String, Long> appIds = new HashMap<>();
        Map<String, StoredDraft> storedDrafts = new HashMap<>();

        for (AppContent appContent : appContents) {
            App app = appService.fetchApp(projectId, appContent.uuid())
                .orElse(null);

            if (app != null) {
                checkKindUnchanged(app, appContent);

                appIds.put(appContent.uuid(), app.getId());
            }

            StoredDraft storedDraft = storeSource(project, app, appContent);

            if (storedDraft != null) {
                storedDrafts.put(appContent.uuid(), storedDraft);
            }
        }

        appService.lockApps(appIds.values());

        DraftNames draftNames = getDraftNames(projectId);
        DraftWorkflows draftWorkflows = getDraftWorkflows(project);

        for (AppContent appContent : appContents) {
            Long appId = appIds.get(appContent.uuid());
            StoredDraft storedDraft = storedDrafts.get(appContent.uuid());

            if (appId == null) {
                create(project, appContent, storedDraft, draftNames, draftWorkflows);
            } else {
                update(appService.getApp(appId), appContent, storedDraft, draftNames, draftWorkflows);
            }
        }
    }

    @Transactional(readOnly = true)
    public Set<Long> getProjectIdsWithApps(@Nullable Long workspaceId) {
        return appService.getProjectIds(workspaceId);
    }

    @Transactional(readOnly = true)
    public Set<Long> getProjectIdsWithAcceptedApps(Collection<Long> projectIds) {
        return appService.getProjectIdsWithAcceptedApps(projectIds);
    }

    public boolean hasVersionApps(long projectId, int projectVersion) {
        List<AppVersion> appVersions = appVersionService.getProjectAppVersions(projectId, projectVersion);

        return !appVersions.isEmpty();
    }

    public List<String> getPublishBlockers(long projectId) {
        Project project = projectService.getProject(projectId);

        return appPublishReviews.review(project, appService.getProjectApps(projectId))
            .stream()
            .filter(appPublishReview -> appPublishReview.contentKey() != null)
            .map(this::toPublishBlocker)
            .toList();
    }

    public void restore(long projectId, int projectVersion) {
        appService.lockProject(projectId);

        List<App> apps = appService.getAllProjectApps(projectId);

        if (apps.isEmpty()) {
            return;
        }

        Map<Long, AppVersion> appVersions = getAppVersions(projectId, projectVersion);
        Map<Long, StoredDraft> storedDrafts = new HashMap<>();

        for (App app : apps) {
            AppVersion appVersion = appVersions.get(app.getId());

            if (appVersion != null && app.getKind() == AppKind.BYTECHEF) {
                ByteChefAppSourceContent content = Objects.requireNonNull(readVersionSource(app, appVersion));

                storedDrafts.put(
                    app.getId(),
                    byteChefAppDraftFiles.store(app, app.getWorkspaceId(), app.getName(), content));
            }
        }

        appService.lockApps(
            apps.stream()
                .map(App::getId)
                .toList());

        boolean appListChanged = false;

        for (App app : appService.getProjectApps(projectId)) {
            if (!appVersions.containsKey(app.getId())) {
                appRemover.removeFromDraftOrDeleteUnused(app);

                appListChanged = true;
            }
        }

        DraftNames draftNames = getDraftNames(projectId);

        for (Map.Entry<Long, AppVersion> entry : appVersions.entrySet()) {
            long appId = entry.getKey();

            App app = appService.getApp(appId);

            if (!app.isInDraft()) {
                returnToDraft(app, app.getName(), draftNames);

                appListChanged = true;
            }

            restore(app, entry.getValue(), storedDrafts.get(appId));
        }

        if (appListChanged) {
            projectService.updateLastModified(projectId);
        }
    }

    private String toPublishBlocker(AppPublishReviewDTO appPublishReview) {
        String publishBlocker = "App '%s': %s".formatted(appPublishReview.name(), appPublishReview.details());

        if (appPublishReview.state() != AppPublishReviewDTO.State.SOURCE_UNREAD) {
            return publishBlocker;
        }

        List<String> unmanagedAppNames = appProjectAccess.isAppManageableInDevelopment(appPublishReview.appId())
            ? List.of() : List.of("'%s'".formatted(appPublishReview.name()));

        return publishBlocker + ". " + AppPublishReviews.getUnreadHint(unmanagedAppNames);
    }

    private static void checkKindUnchanged(App app, AppContent appContent) {
        if (app.getKind() != appContent.kind()) {
            throw new ConfigurationException(
                "The kind of app '%s' cannot change".formatted(app.getName()), AppErrorType.APP_FILE_INVALID);
        }
    }

    private App create(
        Project project, AppContent appContent, @Nullable StoredDraft storedDraft, DraftNames draftNames,
        DraftWorkflows draftWorkflows) {

        long projectId = project.getId();
        AppKind kind = appContent.kind();

        String name = draftNames.getAvailableName(appContent.name(), null);
        User user = userService.getCurrentUser();

        App app = new App();

        app.setDescription(appContent.description());
        app.setKind(kind);
        app.setName(name);
        app.setOwnerUserId(user.getId());
        app.setProjectId(projectId);
        app.setUuid(appContent.uuid());
        app.setWorkspaceId(project.getWorkspaceId());

        App createdApp = appService.create(app);

        appPreviews.getPreview(createdApp);

        draftNames.put(createdApp.getId(), name);

        projectService.updateLastModified(projectId, createdApp.getCreatedBy(), createdApp.getCreatedDate());

        appAuditPublisher.publish(
            AppAuditEvent.APP_CREATED, createdApp.getId(),
            Map.of("kind", kind.name(), "name", name, PROJECT_ID, projectId, "portalDiscoverable", false));

        updateDraft(createdApp, appContent, storedDraft, draftWorkflows);

        return createdApp;
    }

    private @Nullable ByteChefAppSourceContent fetchDraftSource(App app) {
        if (app.hasAcceptedContent() || appVersionService.hasAppVersions(app.getId())) {
            ByteChefAppSourceContent source = byteChefAppDraftFiles.read(app);

            if (source == null && (app.hasAcceptedContent() || app.getSourceAssetFileId() != null)) {
                throw new ConfigurationException(
                    "The source draft of app '%s' does not exist".formatted(app.getName()),
                    AppErrorType.SOURCE_FILE_NOT_FOUND);
            }

            return source;
        }

        try {
            return nestedTransactionTemplate.execute(transactionStatus -> byteChefAppDraftFiles.read(app));
        } catch (ConfigurationException configurationException) {
            log.warn(
                "The source draft of app {} is left out ({})", app.getId(),
                AppErrorType.nameOf(configurationException.getErrorKey()));

            return null;
        }
    }

    private Map<Long, AppVersion> getAppVersions(long projectId, int projectVersion) {
        Map<Long, AppVersion> appVersions = new TreeMap<>();

        for (AppVersion appVersion : appVersionService.getProjectAppVersions(projectId, projectVersion)) {
            appVersions.put(appVersion.getAppId(), appVersion);
        }

        return appVersions;
    }

    private DraftNames getDraftNames(long projectId) {
        DraftNames draftNames = new DraftNames(new HashMap<>());

        for (App app : appService.getProjectApps(projectId)) {
            draftNames.put(app.getId(), app.getName());
        }

        return draftNames;
    }

    private DraftWorkflows getDraftWorkflows(Project project) {
        Map<String, String> workflowLabels = getWorkflowLabels(project.getId(), project.getLastProjectVersion());

        Set<String> ambiguousLabels = new HashSet<>();
        Map<String, String> workflowUuids = new HashMap<>();

        for (Map.Entry<String, String> entry : workflowLabels.entrySet()) {
            if (entry.getValue() == null) {
                continue;
            }

            String previousWorkflowUuid = workflowUuids.put(entry.getValue(), entry.getKey());

            if (previousWorkflowUuid != null) {
                ambiguousLabels.add(entry.getValue());
            }
        }

        for (String ambiguousLabel : ambiguousLabels) {
            workflowUuids.remove(ambiguousLabel);
        }

        return new DraftWorkflows(getUuid(project), workflowLabels.keySet(), workflowUuids);
    }

    private static UUID getUuid(Project project) {
        return UUID.fromString(Objects.requireNonNull(project.getUuid()));
    }

    private Map<String, String> getWorkflowLabels(long projectId, int projectVersion) {
        Map<String, String> workflowLabels = new HashMap<>();

        for (ProjectWorkflow projectWorkflow : projectWorkflowService.getProjectWorkflows(projectId, projectVersion)) {
            Workflow workflow = workflowService.getWorkflow(projectWorkflow.getWorkflowId());

            workflowLabels.put(projectWorkflow.getUuidAsString(), workflow.getLabel());
        }

        return workflowLabels;
    }

    private static AppContent newContent(
        App app, AppNeeds needs, Map<String, String> workflowLabels, @Nullable ByteChefAppSourceContent source) {

        return new AppContent(
            app.getUuid(), app.getName(), app.getDescription(), app.getKind(), needs, workflowLabels, source);
    }

    private AppContent readDraftContent(App app, Map<String, String> workflowLabels) {
        ByteChefAppSourceContent source = app.getKind() == AppKind.BYTECHEF ? fetchDraftSource(app) : null;

        return newContent(app, app.getNeeds(), workflowLabels, source);
    }

    private @Nullable ByteChefAppSourceContent readVersionSource(App app, AppVersion appVersion) {
        FileEntry sourceFile = appVersion.getSourceFile();

        if (sourceFile == null) {
            return null;
        }

        return byteChefAppSourceFiles.read(
            app.getId(), sourceFile, appVersion.getSourceHash(),
            "The source of app '%s' in project version %d".formatted(app.getName(), appVersion.getProjectVersion()));
    }

    private static AppNeeds replaceProject(AppNeeds needs, UUID projectUuid, UUID newProjectUuid) {
        Map<String, WorkflowNeed> workflowNeeds = new TreeMap<>();

        for (Map.Entry<String, WorkflowNeed> entry : needs.workflows()
            .entrySet()) {

            WorkflowNeed need = entry.getValue();

            workflowNeeds.put(
                entry.getKey(),
                projectUuid.equals(need.projectUuid())
                    ? new WorkflowNeed(
                        newProjectUuid, need.workflowUuid(), need.inputSchema(), need.outputSchema())
                    : need);
        }

        Map<String, AgentNeed> agentNeeds = new TreeMap<>();

        for (Map.Entry<String, AgentNeed> entry : needs.agents()
            .entrySet()) {

            AgentNeed need = entry.getValue();

            agentNeeds.put(
                entry.getKey(),
                projectUuid.equals(need.projectUuid())
                    ? new AgentNeed(newProjectUuid, need.workflowUuid(), need.label()) : need);
        }

        return new AppNeeds(workflowNeeds, needs.tables(), needs.connections(), needs.apiCollections(), agentNeeds);
    }

    private void restore(App app, AppVersion appVersion, @Nullable StoredDraft storedDraft) {
        long appId = app.getId();
        FileEntry replacedSourceFile = app.getAcceptedSourceFile();

        if (storedDraft == null) {
            appService.restore(appId, appVersion, null, null, null);
        } else {
            appService.restore(
                appId, appVersion, byteChefAppSourceFiles.store(appId, storedDraft.content()),
                storedDraft.assetFileId(), storedDraft.revision());
        }

        if (replacedSourceFile != null) {
            byteChefAppSourceFiles.deleteAfterCommit(appId, List.of(replacedSourceFile));
        }

        appNeedsProposalService.deleteAppNeedsProposal(appId);

        appPreviews.synchronize(appService.getApp(appId));

        appAuditPublisher.publish(
            AppAuditEvent.APP_DRAFT_RESTORED, appId,
            Map.of(PROJECT_ID, app.getProjectId(), "projectVersion", appVersion.getProjectVersion()));
    }

    private App returnToDraft(App app, String name, DraftNames draftNames) {
        long appId = app.getId();
        long projectId = app.getProjectId();

        App returnedApp = appService.returnToDraft(appId, draftNames.getAvailableName(name, appId));

        draftNames.put(appId, returnedApp.getName());

        appAuditPublisher.publish(
            AppAuditEvent.APP_RETURNED, appId, Map.of("name", returnedApp.getName(), PROJECT_ID, projectId));

        return returnedApp;
    }

    private @Nullable StoredDraft storeSource(Project project, @Nullable App app, AppContent appContent) {
        ByteChefAppSourceContent source = appContent.source();

        if (source == null) {
            return null;
        }

        return byteChefAppDraftFiles.store(app, project.getWorkspaceId(), appContent.name(), source);
    }

    private void update(
        App app, AppContent appContent, @Nullable StoredDraft storedDraft, DraftNames draftNames,
        DraftWorkflows draftWorkflows) {

        long appId = app.getId();
        long projectId = app.getProjectId();
        App updatedApp = app;

        if (!app.isInDraft()) {
            FileEntry acceptedSourceFile = app.getAcceptedSourceFile();

            appService.clearAcceptance(appId);

            appPreviews.synchronize(appService.getApp(appId));

            if (acceptedSourceFile != null) {
                byteChefAppSourceFiles.deleteAfterCommit(appId, List.of(acceptedSourceFile));
            }

            updatedApp = returnToDraft(app, appContent.name(), draftNames);

            projectService.updateLastModified(projectId);
        }

        String currentName = updatedApp.getName();
        String name = draftNames.getAvailableName(appContent.name(), appId);

        draftNames.put(appId, name);

        updatedApp = appService.update(appId, name, StringUtils.defaultString(appContent.description()));

        if (!name.equals(currentName)) {
            projectService.updateLastModified(
                projectId, updatedApp.getLastModifiedBy(), updatedApp.getLastModifiedDate());

            appAuditPublisher.publish(
                AppAuditEvent.APP_UPDATED, appId, Map.of("changedFields", List.of("name"), "name", name));
        }

        updateDraft(updatedApp, appContent, storedDraft, draftWorkflows);
    }

    private void updateDraft(
        App app, AppContent appContent, @Nullable StoredDraft storedDraft, DraftWorkflows draftWorkflows) {

        long appId = app.getId();

        AppNeeds needs = appNeedNormalizer.normalizeImported(
            app, draftWorkflows.replaceWorkflows(appContent.needs(), appContent.workflowLabels()));

        appService.updateNeeds(appId, needs);

        appNeedsProposalService.deleteAppNeedsProposal(appId);

        appPreviews.synchronize(appService.getApp(appId));

        String needsSha256 = AppNeedRules.hash(needs);

        if (!AppHashes.isEqual(needsSha256, AppNeedRules.hash(app.getNeeds()))) {
            appAuditPublisher.publish(
                AppAuditEvent.APP_DRAFT_NEEDS_UPDATED, appId, Map.of("accepted", false, "needsSha256", needsSha256));
        }

        if (storedDraft == null || !storedDraft.changed()) {
            return;
        }

        long assetFileId = storedDraft.assetFileId();
        String acceptedSourceHash = app.getAcceptedSourceHash();
        ByteChefAppSourceContent source = storedDraft.content();

        appService.updateSourceAssetFileId(appId, assetFileId);

        if (acceptedSourceHash != null && source.hasSha256(acceptedSourceHash)) {
            appService.updateAcceptedSourceRevision(appId, storedDraft.revision());
        }

        appAuditPublisher.publish(
            AppAuditEvent.APP_SOURCE_DRAFT_SET, appId,
            Map.of("assetFileId", assetFileId, "sha256", source.getSha256()));
    }

    private record DraftNames(Map<Long, String> names) {

        String getAvailableName(String name, @Nullable Long appId) {
            Set<String> usedNames = new HashSet<>();

            for (Map.Entry<Long, String> entry : names.entrySet()) {
                if (!Objects.equals(entry.getKey(), appId)) {
                    usedNames.add(entry.getValue());
                }
            }

            String availableName = name;

            for (int number = 2; usedNames.contains(availableName); number++) {
                String suffix = " (%d)".formatted(number);

                availableName = StringUtils.left(name, MAX_NAME_LENGTH - suffix.length()) + suffix;
            }

            return availableName;
        }

        void put(long appId, String name) {
            names.put(appId, name);
        }
    }

    private record DraftWorkflows(UUID projectUuid, Set<String> workflowUuids, Map<String, String> uuidsByLabel) {

        AppNeeds replaceWorkflows(AppNeeds needs, Map<String, String> workflowLabels) {
            Map<String, WorkflowNeed> workflowNeeds = new TreeMap<>();

            for (Map.Entry<String, WorkflowNeed> entry : needs.workflows()
                .entrySet()) {

                workflowNeeds.put(entry.getKey(), replaceWorkflow(entry.getValue(), workflowLabels));
            }

            Map<String, AgentNeed> agentNeeds = new TreeMap<>();

            for (Map.Entry<String, AgentNeed> entry : needs.agents()
                .entrySet()) {

                agentNeeds.put(entry.getKey(), replaceAgent(entry.getValue(), workflowLabels));
            }

            return new AppNeeds(
                workflowNeeds, needs.tables(), needs.connections(), needs.apiCollections(), agentNeeds);
        }

        private AgentNeed replaceAgent(AgentNeed need, Map<String, String> workflowLabels) {
            return new AgentNeed(
                need.projectUuid(), replaceWorkflowUuid(need.projectUuid(), need.workflowUuid(), workflowLabels),
                need.label());
        }

        private WorkflowNeed replaceWorkflow(WorkflowNeed need, Map<String, String> workflowLabels) {
            String workflowUuid = replaceWorkflowUuid(need.projectUuid(), need.workflowUuid(), workflowLabels);

            return new WorkflowNeed(need.projectUuid(), workflowUuid, need.inputSchema(), need.outputSchema());
        }

        private String replaceWorkflowUuid(
            UUID needProjectUuid, String workflowUuid, Map<String, String> workflowLabels) {

            String workflowLabel = workflowLabels.get(workflowUuid);

            if (!projectUuid.equals(needProjectUuid) || workflowUuids.contains(workflowUuid) ||
                workflowLabel == null) {

                return workflowUuid;
            }

            return uuidsByLabel.getOrDefault(workflowLabel, workflowUuid);
        }
    }
}

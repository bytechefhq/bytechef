/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.component.definition.ai.agent.BaseToolFunction;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKeyAccess;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.dto.AppCategoryDTO;
import com.bytechef.ee.automation.app.dto.AppComponentOperationsDTO;
import com.bytechef.ee.automation.app.dto.AppDTO;
import com.bytechef.ee.automation.app.dto.AppIconDTO;
import com.bytechef.ee.automation.app.dto.AppInstanceDTO;
import com.bytechef.ee.automation.app.dto.AppTagDTO;
import com.bytechef.ee.automation.app.dto.AppWorkspaceConnectionDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.file.storage.AppFileStorage;
import com.bytechef.ee.automation.app.security.AppConnectionUsability;
import com.bytechef.ee.automation.app.security.AppInstanceClients;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.security.ByteChefAppCallAuthorizer;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.ConflictException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.category.domain.Category;
import com.bytechef.platform.category.service.CategoryService;
import com.bytechef.platform.component.domain.ActionDefinition;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.tag.domain.Tag;
import com.bytechef.platform.tag.service.TagService;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class AppFacadeImpl implements AppFacade {

    private static final String APP_MANAGE = "APP_MANAGE";
    private static final String CATEGORY_ID = "categoryId";
    private static final String TAG_IDS = "tagIds";
    private static final String ICON = "icon";
    private static final int MAX_CATEGORY_NAME_LENGTH = 256;
    private static final String PORTAL_DISCOVERABLE = "portalDiscoverable";
    private static final String PROJECT_ID = "projectId";
    private static final int MAX_ICON_SIZE = 256 * 1024;

    private final ActionDefinitionService actionDefinitionService;
    private final AppAuditPublisher appAuditPublisher;
    private final AppConnectionUsability appConnectionUsability;
    private final AppFileStorage appFileStorage;
    private final AppInstanceClients appInstanceClients;
    private final AppInstanceService appInstanceService;
    private final AppInstanceViewability appInstanceViewability;
    private final AppPreviews appPreviews;
    private final AppProjectAccess appProjectAccess;
    private final AppRemover appRemover;
    private final AppService appService;
    private final ByteChefAppCallAuthorizer byteChefAppCallAuthorizer;
    private final CategoryService categoryService;
    private final ClusterElementDefinitionService clusterElementDefinitionService;
    private final PermissionService permissionService;
    private final ProjectOwnershipService projectOwnershipService;
    private final ProjectService projectService;
    private final TagService tagService;
    private final UserService userService;
    private final WorkspaceConnectionFacade workspaceConnectionFacade;

    @SuppressFBWarnings("EI")
    public AppFacadeImpl(
        ActionDefinitionService actionDefinitionService, AppAuditPublisher appAuditPublisher,
        AppConnectionUsability appConnectionUsability, AppFileStorage appFileStorage,
        AppInstanceClients appInstanceClients, AppInstanceService appInstanceService,
        AppInstanceViewability appInstanceViewability, AppPreviews appPreviews, AppProjectAccess appProjectAccess,
        AppRemover appRemover,
        AppService appService, ByteChefAppCallAuthorizer byteChefAppCallAuthorizer, CategoryService categoryService,
        ClusterElementDefinitionService clusterElementDefinitionService, PermissionService permissionService,
        ProjectOwnershipService projectOwnershipService, ProjectService projectService,
        TagService tagService, UserService userService, WorkspaceConnectionFacade workspaceConnectionFacade) {

        this.actionDefinitionService = actionDefinitionService;
        this.appAuditPublisher = appAuditPublisher;
        this.appConnectionUsability = appConnectionUsability;
        this.appFileStorage = appFileStorage;
        this.appInstanceClients = appInstanceClients;
        this.appInstanceService = appInstanceService;
        this.appInstanceViewability = appInstanceViewability;
        this.appPreviews = appPreviews;
        this.appProjectAccess = appProjectAccess;
        this.appRemover = appRemover;
        this.appService = appService;
        this.byteChefAppCallAuthorizer = byteChefAppCallAuthorizer;
        this.categoryService = categoryService;
        this.clusterElementDefinitionService = clusterElementDefinitionService;
        this.permissionService = permissionService;
        this.projectOwnershipService = projectOwnershipService;
        this.projectService = projectService;
        this.tagService = tagService;
        this.userService = userService;
        this.workspaceConnectionFacade = workspaceConnectionFacade;
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkProjectAccess(#projectId) and hasResourceScopeInEnvironment(#projectId, " +
        "'Project', 'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    public AppDTO createApp(
        long projectId, String name, @Nullable String description, AppKind kind, @Nullable AppCategoryDTO category,
        boolean portalDiscoverable) {

        AppProjectChecks.checkSupported(projectOwnershipService, projectId);

        Project project = projectService.getProject(projectId);

        Long categoryId = category == null ? null : resolveCategoryId(category);

        appService.lockProject(projectId);

        User user = userService.getCurrentUser();

        App app = new App();

        app.setProjectId(projectId);
        app.setWorkspaceId(project.getWorkspaceId());
        app.setName(name);
        app.setDescription(description);
        app.setKind(kind);
        app.setOwnerUserId(user.getId());
        app.setCategoryId(categoryId);
        app.setPortalDiscoverable(portalDiscoverable);

        App createdApp = appService.create(app);

        appPreviews.getPreview(createdApp);

        projectService.updateLastModified(projectId, createdApp.getCreatedBy(), createdApp.getCreatedDate());

        Map<String, Object> createdAuditData = new HashMap<>();

        createdAuditData.put("kind", kind.name());
        createdAuditData.put("name", name);
        createdAuditData.put(PROJECT_ID, projectId);
        createdAuditData.put(PORTAL_DISCOVERABLE, portalDiscoverable);

        if (categoryId != null) {
            createdAuditData.put(CATEGORY_ID, categoryId);
        }

        appAuditPublisher.publish(AppAuditEvent.APP_CREATED, createdApp.getId(), createdAuditData);

        if (portalDiscoverable) {
            appAuditPublisher.publish(AppAuditEvent.APP_PUBLISHED_TO_PORTAL, createdApp.getId());
        }

        return AppDTO.of(createdApp, List.of());
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#id) and hasResourceScopeInEnvironment(#id, 'App', 'APP_MANAGE', " +
        "T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    public void deleteApp(long id) {
        lockProjectOfApp(id);
        appService.lockApp(id);

        App app = getAppInDraft(id);

        if (appRemover.isUnused(id)) {
            appRemover.delete(app, appInstanceService.getAppInstances(id));
        } else {
            appRemover.removeFromDraft(app);
        }

        projectService.updateLastModified(app.getProjectId());
    }

    @Override
    @PreAuthorize("hasPermission(#projectId, 'Project', 'PROJECT_DELETE')")
    public void deleteProjectApps(long projectId) {
        appService.lockProject(projectId);

        List<Long> appIds = appService.getAllProjectApps(projectId)
            .stream()
            .map(App::getId)
            .toList();

        appService.lockApps(appIds);

        boolean switchedOn = appInstanceService.getProjectAppInstances(projectId)
            .stream()
            .anyMatch(
                appInstance -> !appInstance.isPreview() && appInstance.isEnabled() && appInstance.isInVersion());

        if (switchedOn) {
            throw new ConflictException(
                "Project %s has an app that is switched on; switch it off first".formatted(projectId),
                AppErrorType.APP_SWITCHED_ON);
        }

        for (long appId : appIds) {
            appService.fetchApp(appId)
                .ifPresent(lockedApp -> appRemover.delete(lockedApp, appInstanceService.getAppInstances(appId)));
        }
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#id) and hasResourceScopeInEnvironment(#id, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    public void deleteAppIcon(long id) {
        App app = getAppInDraft(id);

        FileEntry icon = app.getIcon();

        if (icon == null) {
            return;
        }

        appService.updateIcon(id, null);

        appRemover.deleteIconFileAfterCommit(icon);

        appAuditPublisher.publish(AppAuditEvent.APP_UPDATED, id, toUpdatedAuditData(List.of(ICON), app));
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#id) and hasPermission(#id, 'App', 'APP_VIEW')")
    @Transactional(readOnly = true)
    public AppDTO getApp(long id) {
        return toAppDTO(getAppInDraft(id), appInstanceService.getAppInstances(id));
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#id) and hasPermission(#id, 'App', 'APP_VIEW')")
    @Transactional(readOnly = true)
    public Optional<AppIconDTO> getAppIcon(long id) {
        return AppIcons.read(getAppInDraft(id), appFileStorage);
    }

    @Override
    @PreAuthorize("hasPermission(#appInstanceId, 'AppInstance', 'APP_USE')")
    @Transactional(readOnly = true)
    public Optional<AppIconDTO> getAppInstanceIcon(long appInstanceId) {
        AppPrincipal appPrincipal = byteChefAppCallAuthorizer.authorizeWithoutCounting(appInstanceId);

        App app = appService.getApp(appPrincipal.appId());
        AppInstance appInstance = appInstanceService.getAppInstance(appPrincipal.appInstanceId());

        if (appInstance.isPreview()) {
            AppDraftChecks.checkInDraft(app);
        } else if (!AppKeyAccess.isAllowed(app.getStatus(), appInstance)) {
            throw new ConfigurationException(
                "App instance %s is not active".formatted(appInstanceId), AppErrorType.APP_DISABLED);
        }

        return AppIcons.read(app, appFileStorage);
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'APP_VIEW')")
    @Transactional(readOnly = true)
    public List<AppCategoryDTO> getAppCategories(long workspaceId) {
        List<Long> categoryIds = appProjectAccess.filterAccessible(workspaceId, appService.getApps(workspaceId))
            .stream()
            .map(App::getCategoryId)
            .filter(Objects::nonNull)
            .distinct()
            .toList();

        if (categoryIds.isEmpty()) {
            return List.of();
        }

        return categoryService.getCategories(categoryIds)
            .stream()
            .map(category -> new AppCategoryDTO(category.getId(), category.getName()))
            .toList();
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'APP_VIEW')")
    @Transactional(readOnly = true)
    public List<AppTagDTO> getAppTags(long workspaceId) {
        List<Long> tagIds = appProjectAccess.filterAccessible(workspaceId, appService.getApps(workspaceId))
            .stream()
            .flatMap(app -> app.getTagIds()
                .stream())
            .distinct()
            .toList();

        return tagService.getTags(tagIds)
            .stream()
            .map(tag -> new AppTagDTO(tag.getId(), tag.getName()))
            .toList();
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'APP_VIEW')")
    @Transactional(readOnly = true)
    public List<AppDTO> getApps(long workspaceId) {
        return toAppDTOs(
            workspaceId, appProjectAccess.filterAccessible(workspaceId, appService.getApps(workspaceId)));
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkProjectAccess(#projectId) and " +
        "hasPermission(#projectId, 'Project', 'APP_VIEW')")
    @Transactional(readOnly = true)
    public List<AppDTO> getProjectApps(long projectId) {
        Project project = projectService.getProject(projectId);

        return toAppDTOs(project.getWorkspaceId(), appService.getProjectApps(projectId));
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkProjectDeploymentAccess(#projectDeploymentId) and " +
        "hasPermission(#projectDeploymentId, 'ProjectDeployment', 'APP_VIEW')")
    @Transactional(readOnly = true)
    public List<AppInstanceDTO> getProjectDeploymentApps(long projectDeploymentId) {
        List<AppInstance> appInstances = appInstanceService.getProjectDeploymentAppInstances(projectDeploymentId)
            .stream()
            .filter(appInstance -> !appInstance.isPreview())
            .toList();

        if (appInstances.isEmpty()) {
            return List.of();
        }

        AppInstance firstAppInstance = appInstances.getFirst();

        Set<Long> viewableAppInstanceIds = appInstanceViewability.getViewableIds(
            firstAppInstance.getWorkspaceId(), appInstances);

        Set<Long> appIds = appInstances.stream()
            .map(AppInstance::getAppId)
            .collect(Collectors.toSet());

        Map<Long, App> apps = appService.getAppsByIds(appIds)
            .stream()
            .collect(Collectors.toMap(App::getId, Function.identity()));

        return appInstances.stream()
            .filter(appInstance -> viewableAppInstanceIds.contains(appInstance.getId()))
            .filter(appInstance -> apps.containsKey(appInstance.getAppId()))
            .map(appInstance -> AppInstanceDTO.of(apps.get(appInstance.getAppId()), appInstance))
            .toList();
    }

    @Override
    @PreAuthorize("hasPermission(#workspaceId, 'Workspace', 'APP_VIEW')")
    public boolean isUserAuthAvailable(long workspaceId) {
        return appInstanceClients.isAvailable();
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#id) and hasResourceScopeInEnvironment(#id, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    public AppDTO updateApp(
        long id, @Nullable String name, @Nullable String description, @Nullable AppCategoryDTO category,
        @Nullable Boolean portalDiscoverable) {

        Long categoryId = category == null ? null : resolveCategoryId(category);

        if (name != null) {
            lockProjectOfApp(id);
        }

        EditableFields previousFields = EditableFields.of(getAppInDraft(id));

        App app = appService.update(id, name, description);

        if (category != null && !Objects.equals(previousFields.categoryId(), categoryId)) {
            app = appService.updateCategory(id, categoryId);
        }

        if (portalDiscoverable != null && previousFields.portalDiscoverable() != portalDiscoverable) {
            app = appService.updatePortalDiscoverable(id, portalDiscoverable);
        }

        List<String> changedFieldNames = previousFields.getChangedFieldNames(EditableFields.of(app));

        if (!changedFieldNames.isEmpty()) {
            appAuditPublisher.publish(AppAuditEvent.APP_UPDATED, id, toUpdatedAuditData(changedFieldNames, app));

            if (changedFieldNames.contains("name")) {
                projectService.updateLastModified(
                    app.getProjectId(), app.getLastModifiedBy(), app.getLastModifiedDate());
            }

            if (changedFieldNames.contains(PORTAL_DISCOVERABLE)) {
                appAuditPublisher.publish(
                    app.isPortalDiscoverable() ? AppAuditEvent.APP_PUBLISHED_TO_PORTAL
                        : AppAuditEvent.APP_UNPUBLISHED_FROM_PORTAL,
                    id);
            }
        }

        return toAppDTO(app, appInstanceService.getAppInstances(id));
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#id) and hasResourceScopeInEnvironment(#id, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    public void updateAppIcon(long id, InputStream inputStream) {
        byte[] content = readIconContent(inputStream);

        AppIconType iconType = AppIconType.detect(content);

        App app = getAppInDraft(id);

        FileEntry previousIcon = app.getIcon();

        FileEntry icon = appFileStorage.storeIcon("icon." + iconType.getExtension(), content);

        appService.updateIcon(id, icon);

        if (previousIcon != null) {
            appRemover.deleteIconFileAfterCommit(previousIcon);
        }

        appAuditPublisher.publish(AppAuditEvent.APP_UPDATED, id, toUpdatedAuditData(List.of(ICON), app));
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#id) and hasResourceScopeInEnvironment(#id, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    public AppDTO updateAppTags(long id, List<AppTagDTO> tags) {
        App app = getAppInDraft(id);

        List<Long> previousTagIds = app.getTagIds();

        List<Long> tagIds = resolveTagIds(tags);

        if (!previousTagIds.equals(tagIds)) {
            app = appService.updateTags(id, tagIds);

            appAuditPublisher.publish(
                AppAuditEvent.APP_UPDATED, id, Map.of("changedFields", List.of(TAG_IDS), TAG_IDS, app.getTagIds()));
        }

        return toAppDTO(app, appInstanceService.getAppInstances(id));
    }

    @Override
    @PreAuthorize("@appProjectAccess.checkAppAccess(#id) and hasResourceScopeInEnvironment(#id, 'App', " +
        "'APP_MANAGE', T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)")
    public AppDTO updateAppStatus(long id, AppStatus status) {
        App currentApp = appService.getApp(id);

        if (!permissionService.hasWorkspaceScopeInEveryEnvironment(currentApp.getWorkspaceId(), APP_MANAGE)) {
            throw new AccessDeniedException("Access Denied");
        }

        App app = appService.updateStatus(id, status);

        if (status == AppStatus.SUSPENDED || status == AppStatus.ARCHIVED) {
            for (AppInstance appInstance : appInstanceService.getAppInstances(id)) {
                String registeredClientId = appInstance.getRegisteredClientId();

                if (registeredClientId != null) {
                    appInstanceClients.revokeGrants(registeredClientId);
                }
            }
        }

        AppAuditEvent appAuditEvent = switch (status) {
            case ACTIVE -> AppAuditEvent.APP_ACTIVATED;
            case SUSPENDED -> AppAuditEvent.APP_SUSPENDED;
            case ARCHIVED -> AppAuditEvent.APP_ARCHIVED;
            case DRAFT -> throw new IllegalArgumentException("An app cannot return to DRAFT");
        };

        appAuditPublisher.publish(appAuditEvent, id);

        return toAppDTO(app, appInstanceService.getAppInstances(id));
    }

    @Override
    @PreAuthorize("hasWorkspaceScopeInEnvironment(#workspaceId, 'CONNECTION_VIEW', #environment)")
    @Transactional(readOnly = true)
    public List<AppWorkspaceConnectionDTO> getConnections(
        long workspaceId, Environment environment, @Nullable String componentName) {

        return workspaceConnectionFacade
            .getConnections(workspaceId, componentName, null, (long) environment.ordinal(), null)
            .stream()
            .map(this::toWorkspaceConnectionDTO)
            .toList();
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    @Transactional(readOnly = true)
    public AppComponentOperationsDTO getComponentOperations(String componentName, int componentVersion) {
        List<String> actionNames = actionDefinitionService.getActionDefinitions(componentName, componentVersion)
            .stream()
            .map(ActionDefinition::getName)
            .sorted()
            .toList();
        List<String> toolNames = clusterElementDefinitionService
            .getClusterElementDefinitions(componentName, componentVersion, BaseToolFunction.TOOLS)
            .stream()
            .map(ClusterElementDefinition::getName)
            .sorted()
            .toList();

        return new AppComponentOperationsDTO(actionNames, toolNames);
    }

    private App getAppInDraft(long id) {
        App app = appService.getApp(id);

        AppDraftChecks.checkInDraft(app);

        return app;
    }

    private void lockProjectOfApp(long id) {
        App app = appService.getApp(id);

        appService.lockProject(app.getProjectId());
    }

    private AppDTO toAppDTO(App app, List<AppInstance> appInstances) {
        return toAppDTO(
            app, appInstances, appInstanceViewability.getViewableIds(app.getWorkspaceId(), appInstances));
    }

    private static AppDTO toAppDTO(App app, List<AppInstance> appInstances, Set<Long> viewableAppInstanceIds) {
        return AppDTO.of(
            app,
            appInstances.stream()
                .filter(appInstance -> !appInstance.isPreview())
                .filter(appInstance -> viewableAppInstanceIds.contains(appInstance.getId()))
                .map(appInstance -> AppInstanceDTO.of(app, appInstance))
                .toList());
    }

    private List<AppDTO> toAppDTOs(long workspaceId, List<App> apps) {
        if (apps.isEmpty()) {
            return List.of();
        }

        List<Long> appIds = apps.stream()
            .map(App::getId)
            .toList();

        List<AppInstance> appInstances = appInstanceService.getAppInstancesByAppIds(appIds);

        Set<Long> viewableAppInstanceIds = appInstanceViewability.getViewableIds(workspaceId, appInstances);

        Map<Long, List<AppInstance>> appInstancesByAppId = appInstances.stream()
            .collect(Collectors.groupingBy(AppInstance::getAppId));

        return apps.stream()
            .map(app -> toAppDTO(
                app, appInstancesByAppId.getOrDefault(app.getId(), List.of()), viewableAppInstanceIds))
            .toList();
    }

    private static byte[] readIconContent(InputStream inputStream) {
        byte[] content;

        try {
            content = inputStream.readNBytes(MAX_ICON_SIZE + 1);
        } catch (IOException ioException) {
            throw new UncheckedIOException(ioException);
        }

        if (content.length > MAX_ICON_SIZE) {
            throw new ConfigurationException(
                "App icon must be at most %d KB".formatted(MAX_ICON_SIZE / 1024), AppErrorType.APP_ICON_INVALID);
        }

        return content;
    }

    private static Map<String, Object> toUpdatedAuditData(List<String> changedFieldNames, App app) {
        Map<String, Object> data = new HashMap<>();

        data.put("changedFields", changedFieldNames);

        if (changedFieldNames.contains("name")) {
            data.put("name", app.getName());
        }

        Long categoryId = app.getCategoryId();

        if (changedFieldNames.contains(CATEGORY_ID) && categoryId != null) {
            data.put(CATEGORY_ID, categoryId);
        }

        if (changedFieldNames.contains(PORTAL_DISCOVERABLE)) {
            data.put(PORTAL_DISCOVERABLE, app.isPortalDiscoverable());
        }

        return data;
    }

    private List<Long> resolveTagIds(List<AppTagDTO> tags) {
        List<Long> existingTagIds = tags.stream()
            .map(AppTagDTO::id)
            .filter(Objects::nonNull)
            .distinct()
            .toList();

        List<Tag> existingTags = tagService.getTags(existingTagIds);

        if (existingTags.size() != existingTagIds.size()) {
            throw new ConfigurationException("App tag does not exist", AppErrorType.APP_TAG_INVALID);
        }

        List<Tag> newTags = tags.stream()
            .filter(tag -> tag.id() == null)
            .map(tag -> StringUtils.trim(tag.name()))
            .filter(StringUtils::isNotEmpty)
            .distinct()
            .map(Tag::new)
            .toList();

        List<Tag> savedTags = newTags.isEmpty() ? List.of() : tagService.save(newTags);

        return Stream.concat(existingTags.stream(), savedTags.stream())
            .map(Tag::getId)
            .distinct()
            .sorted()
            .toList();
    }

    private @Nullable Long resolveCategoryId(AppCategoryDTO category) {
        Long categoryId = category.id();

        if (categoryId != null) {
            List<Category> categories = categoryService.getCategories(List.of(categoryId));

            if (categories.isEmpty()) {
                throw new ConfigurationException(
                    "Category %s not found".formatted(categoryId), AppErrorType.APP_CATEGORY_INVALID);
            }

            return categoryId;
        }

        String categoryName = StringUtils.trimToNull(category.name());

        if (categoryName == null) {
            return null;
        }

        if (categoryName.length() > MAX_CATEGORY_NAME_LENGTH) {
            throw new ConfigurationException(
                "Category name must be at most %d characters".formatted(MAX_CATEGORY_NAME_LENGTH),
                AppErrorType.APP_FIELD_TOO_LONG);
        }

        Category savedCategory = categoryService.save(new Category(categoryName));

        return savedCategory.getId();
    }

    private AppWorkspaceConnectionDTO toWorkspaceConnectionDTO(ConnectionDTO connectionDTO) {
        long connectionId = Objects.requireNonNull(connectionDTO.id(), "id");
        boolean aiProvider = connectionId < 0;
        AuthorizationType authorizationType = connectionDTO.authorizationType();

        return new AppWorkspaceConnectionDTO(
            connectionId, connectionDTO.name(), connectionDTO.componentName(), connectionDTO.connectionVersion(),
            authorizationType == null ? null : authorizationType.name(),
            String.valueOf(connectionDTO.credentialStatus()), aiProvider,
            !aiProvider && appConnectionUsability.isUsable(connectionId, connectionDTO.credentialStatus()));
    }

    /**
     * The values an update may change, copied out of the entity because the service mutates the app it loads.
     */
    private record EditableFields(
        @Nullable String name, @Nullable String description, @Nullable Long categoryId, boolean portalDiscoverable) {

        static EditableFields of(App app) {
            return new EditableFields(
                app.getName(), app.getDescription(), app.getCategoryId(), app.isPortalDiscoverable());
        }

        List<String> getChangedFieldNames(EditableFields updatedFields) {
            List<String> changedFieldNames = new ArrayList<>();

            if (!Objects.equals(name, updatedFields.name)) {
                changedFieldNames.add("name");
            }

            if (!Objects.equals(description, updatedFields.description)) {
                changedFieldNames.add("description");
            }

            if (!Objects.equals(categoryId, updatedFields.categoryId)) {
                changedFieldNames.add(CATEGORY_ID);
            }

            if (portalDiscoverable != updatedFields.portalDiscoverable) {
                changedFieldNames.add(PORTAL_DISCOVERABLE);
            }

            return changedFieldNames;
        }
    }
}

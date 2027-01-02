/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.graphql;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.dto.AppCategoryDTO;
import com.bytechef.ee.automation.app.dto.AppComponentOperationsDTO;
import com.bytechef.ee.automation.app.dto.AppDTO;
import com.bytechef.ee.automation.app.dto.AppTagDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDiffDTO;
import com.bytechef.ee.automation.app.facade.AppFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppSourceFacade;
import com.bytechef.ee.automation.app.web.graphql.AppGraphQlMapper.AppInstanceResponse;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * GraphQL controller exposing {@code App}s for the admin UI.
 *
 * <p>
 * {@link AppFacade} owns all authorization and lookups, so this controller carries no {@code @PreAuthorize}: it only
 * maps arguments and responses. A null update argument means "keep the stored value" (the facade owns that rule).
 * Returns are mapped to controller-local response records because graphql-java's default {@code String} scalar coercion
 * throws for {@link java.time.Instant}.
 *
 * @version ee
 */
@Controller
@ConditionalOnEEVersion
@ConditionalOnCoordinator
class AppGraphQlController {

    private final AppFacade appFacade;
    private final ByteChefAppSourceFacade byteChefAppSourceFacade;

    @SuppressFBWarnings("EI")
    AppGraphQlController(AppFacade appFacade, ByteChefAppSourceFacade byteChefAppSourceFacade) {
        this.appFacade = appFacade;
        this.byteChefAppSourceFacade = byteChefAppSourceFacade;
    }

    @QueryMapping
    public AppResponse app(@Argument long id) {
        return toResponse(appFacade.getApp(id));
    }

    @QueryMapping
    public List<AppCategoryResponse> appCategories(@Argument long workspaceId) {
        return appFacade.getAppCategories(workspaceId)
            .stream()
            .map(category -> new AppCategoryResponse(Objects.requireNonNull(category.id()), category.name()))
            .toList();
    }

    @QueryMapping
    public List<AppTagResponse> appTags(@Argument long workspaceId) {
        return appFacade.getAppTags(workspaceId)
            .stream()
            .map(tag -> new AppTagResponse(Objects.requireNonNull(tag.id()), tag.name()))
            .toList();
    }

    @QueryMapping
    public List<AppResponse> apps(@Argument long workspaceId) {
        return appFacade.getApps(workspaceId)
            .stream()
            .map(AppGraphQlController::toResponse)
            .toList();
    }

    @QueryMapping
    public boolean appUserAuthAvailable(@Argument long workspaceId) {
        return appFacade.isUserAuthAvailable(workspaceId);
    }

    @QueryMapping
    public AppComponentOperationsResponse appComponentOperations(
        @Argument String componentName, @Argument int componentVersion) {

        AppComponentOperationsDTO operations = appFacade.getComponentOperations(componentName, componentVersion);

        return new AppComponentOperationsResponse(operations.actionNames(), operations.toolNames());
    }

    @QueryMapping
    public @Nullable ByteChefAppSourceDiffDTO byteChefAppSourceDiff(@Argument long appId) {
        return byteChefAppSourceFacade.getDraftDiff(appId);
    }

    @MutationMapping
    public AppResponse createApp(@Argument long projectId, @Argument AppInput input) {
        return toResponse(
            appFacade.createApp(
                projectId, input.name(), input.description(), input.kind(), toCategory(input.category()),
                Boolean.TRUE.equals(input.portalDiscoverable())));
    }

    @QueryMapping
    public List<AppResponse> projectApps(@Argument long projectId) {
        return appFacade.getProjectApps(projectId)
            .stream()
            .map(AppGraphQlController::toResponse)
            .toList();
    }

    @QueryMapping
    public List<AppInstanceResponse> projectDeploymentApps(@Argument long projectDeploymentId) {
        return appFacade.getProjectDeploymentApps(projectDeploymentId)
            .stream()
            .map(AppGraphQlMapper::toResponse)
            .toList();
    }

    @MutationMapping
    public boolean setByteChefAppSourceDraft(@Argument long appId, @Argument long assetFileId) {
        byteChefAppSourceFacade.setDraft(appId, assetFileId);

        return true;
    }

    @MutationMapping
    public AppResponse updateApp(@Argument long id, @Argument AppUpdateInput input) {
        return toResponse(
            appFacade.updateApp(
                id, input.name(), input.description(), toCategory(input.category()), input.portalDiscoverable()));
    }

    @MutationMapping
    public AppResponse updateAppStatus(@Argument long id, @Argument AppStatus status) {
        return toResponse(appFacade.updateAppStatus(id, status));
    }

    @MutationMapping
    public AppResponse updateAppTags(@Argument long id, @Argument List<AppTagInput> tags) {
        return toResponse(
            appFacade.updateAppTags(
                id, tags.stream()
                    .map(tag -> new AppTagDTO(tag.id(), tag.name()))
                    .toList()));
    }

    @MutationMapping
    public boolean deleteApp(@Argument long id) {
        appFacade.deleteApp(id);

        return true;
    }

    private static @Nullable AppCategoryDTO toCategory(@Nullable AppCategoryInput category) {
        if (category == null) {
            return null;
        }

        return new AppCategoryDTO(category.id(), category.name());
    }

    private static AppResponse toResponse(AppDTO app) {
        return new AppResponse(
            app.id(), app.uuid(), app.name(), app.description(), app.projectId(), app.workspaceId(),
            app.kind(), app.ownerUserId(), app.categoryId(), app.tagIds(), app.hasIcon(), app.status(),
            app.portalDiscoverable(),
            app.instances()
                .stream()
                .map(AppGraphQlMapper::toResponse)
                .toList(),
            app.createdBy(), AppGraphQlMapper.toDateString(app.createdDate()), app.lastModifiedBy(),
            AppGraphQlMapper.toDateString(app.lastModifiedDate()), app.version());
    }

    public record AppCategoryInput(@Nullable Long id, @Nullable String name) {
    }

    public record AppCategoryResponse(long id, String name) {
    }

    public record AppTagInput(@Nullable Long id, String name) {
    }

    public record AppTagResponse(long id, String name) {
    }

    public record AppInput(
        String name, @Nullable String description, AppKind kind, @Nullable AppCategoryInput category,
        @Nullable Boolean portalDiscoverable) {
    }

    public record AppUpdateInput(
        @Nullable String name, @Nullable String description, @Nullable AppCategoryInput category,
        @Nullable Boolean portalDiscoverable) {
    }

    @SuppressFBWarnings("EI")
    public record AppResponse(
        long id, String uuid, String name, @Nullable String description, long projectId, long workspaceId,
        AppKind kind, long ownerUserId, @Nullable Long categoryId, List<Long> tagIds, boolean hasIcon,
        AppStatus status, boolean portalDiscoverable, List<AppInstanceResponse> instances, String createdBy,
        @Nullable String createdDate, String lastModifiedBy, @Nullable String lastModifiedDate, int version) {
    }

    @SuppressFBWarnings("EI")
    public record AppComponentOperationsResponse(List<String> actionNames, List<String> toolNames) {
    }
}

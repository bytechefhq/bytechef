/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.dto.AppCategoryDTO;
import com.bytechef.ee.automation.app.dto.AppComponentOperationsDTO;
import com.bytechef.ee.automation.app.dto.AppDTO;
import com.bytechef.ee.automation.app.dto.AppInstanceDTO;
import com.bytechef.ee.automation.app.dto.AppTagDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSourceDiffDTO;
import com.bytechef.ee.automation.app.facade.AppFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppSourceFacade;
import com.bytechef.ee.automation.app.web.graphql.AppGraphQlMapper.AppInstanceResponse;
import com.bytechef.ee.automation.app.web.graphql.AppGraphQlMapper.AppInstanceSecretKeyResponse;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.domain.ResourceVisibility;
import java.lang.reflect.Method;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * @version ee
 */
class AppGraphQlControllerTest {

    private static final Instant CREATED_DATE = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant USED_DATE = Instant.parse("2026-01-03T00:00:00Z");

    private static final long APP_INSTANCE_ID = 50L;

    private AppFacade appFacade;
    private ByteChefAppSourceFacade byteChefAppSourceFacade;
    private AppGraphQlController controller;

    @BeforeEach
    void beforeEach() {
        appFacade = mock(AppFacade.class);
        byteChefAppSourceFacade = mock(ByteChefAppSourceFacade.class);

        when(appFacade.getApp(5L)).thenReturn(appDto(AppStatus.ACTIVE, List.of(appInstanceDto(USED_DATE))));

        controller = new AppGraphQlController(appFacade, byteChefAppSourceFacade);
    }

    @Test
    void testControllerOwnsNoAuthorization() {
        for (Method method : AppGraphQlController.class.getDeclaredMethods()) {
            assertThat(method.getAnnotation(PreAuthorize.class)).isNull();
        }
    }

    @Test
    void testByteChefAppSourceDiff() {
        ByteChefAppSourceDiffDTO draftDiff = new ByteChefAppSourceDiffDTO(
            7L, "current", "current-hash", false, "accepted-hash", null, false);

        when(byteChefAppSourceFacade.getDraftDiff(5L)).thenReturn(draftDiff);

        assertThat(controller.byteChefAppSourceDiff(5L)).isEqualTo(draftDiff);
        assertThat(controller.byteChefAppSourceDiff(6L)).isNull();
    }

    @Test
    void testSetByteChefAppSourceDraft() {
        assertThat(controller.setByteChefAppSourceDraft(5L, 7L)).isTrue();

        verify(byteChefAppSourceFacade).setDraft(5L, 7L);
    }

    @Test
    void testCreateAppIsOneFacadeCall() {
        AppCategoryDTO category = new AppCategoryDTO(null, "Finance");

        when(appFacade.createApp(9L, "Sales", "desc", AppKind.STANDALONE, category, true))
            .thenReturn(appDto(AppStatus.DRAFT, List.of()));

        AppGraphQlController.AppResponse response = controller.createApp(
            9L,
            new AppGraphQlController.AppInput(
                "Sales", "desc", AppKind.STANDALONE, new AppGraphQlController.AppCategoryInput(null, "Finance"), true));

        assertThat(response.id()).isEqualTo(5L);

        verify(appFacade).createApp(9L, "Sales", "desc", AppKind.STANDALONE, category, true);
        verifyNoMoreInteractions(appFacade);
    }

    @Test
    void testCreateAppIsNotDiscoverableUnlessAsked() {
        when(appFacade.createApp(9L, "Sales", null, AppKind.BYTECHEF, null, false))
            .thenReturn(appDto(AppStatus.DRAFT, List.of()));

        controller.createApp(9L, new AppGraphQlController.AppInput("Sales", null, AppKind.BYTECHEF, null, null));

        verify(appFacade).createApp(9L, "Sales", null, AppKind.BYTECHEF, null, false);
    }

    @Test
    void testProjectAppsDelegates() {
        when(appFacade.getProjectApps(9L)).thenReturn(List.of(appDto(AppStatus.ACTIVE, List.of())));

        assertThat(controller.projectApps(9L)).extracting(AppGraphQlController.AppResponse::id)
            .containsExactly(5L);
    }

    @Test
    void testUpdateAppPassesTheCategoryAndPortalVisibility() {
        AppDTO app = new AppDTO(
            5L, "uuid", "Sales", null, 9L, 7L, AppKind.STANDALONE, 3L, 42L, List.of(), false, AppStatus.DRAFT,
            true, List.of(), "alice", CREATED_DATE, "bob", CREATED_DATE, 0);

        when(appFacade.updateApp(5L, null, null, new AppCategoryDTO(42L, null), true)).thenReturn(app);

        AppGraphQlController.AppResponse response = controller.updateApp(
            5L,
            new AppGraphQlController.AppUpdateInput(
                null, null, new AppGraphQlController.AppCategoryInput(42L, null), true));

        assertThat(response.categoryId()).isEqualTo(42L);
        assertThat(response.portalDiscoverable()).isTrue();

        verify(appFacade).updateApp(5L, null, null, new AppCategoryDTO(42L, null), true);
        verifyNoMoreInteractions(appFacade);
    }

    @Test
    void testAppCategoriesMapsTheFacadeCategories() {
        when(appFacade.getAppCategories(7L))
            .thenReturn(List.of(new AppCategoryDTO(42L, "Finance"), new AppCategoryDTO(43L, "Sales")));

        assertThat(controller.appCategories(7L)).containsExactly(
            new AppGraphQlController.AppCategoryResponse(42L, "Finance"),
            new AppGraphQlController.AppCategoryResponse(43L, "Sales"));
    }

    @Test
    void testAppTagsMapsTheFacadeTags() {
        when(appFacade.getAppTags(7L)).thenReturn(List.of(new AppTagDTO(5L, "crm"), new AppTagDTO(6L, "internal")));

        assertThat(controller.appTags(7L)).containsExactly(
            new AppGraphQlController.AppTagResponse(5L, "crm"),
            new AppGraphQlController.AppTagResponse(6L, "internal"));
    }

    @Test
    void testUpdateAppTagsPassesTheTagsAndReturnsTheTagIds() {
        AppDTO app = new AppDTO(
            5L, "uuid", "Sales", null, 9L, 7L, AppKind.STANDALONE, 3L, null, List.of(5L, 6L), false, AppStatus.DRAFT,
            false, List.of(), "alice", CREATED_DATE, "bob", CREATED_DATE, 0);
        List<AppTagDTO> tags = List.of(new AppTagDTO(5L, "crm"), new AppTagDTO(null, "internal"));

        when(appFacade.updateAppTags(5L, tags)).thenReturn(app);

        AppGraphQlController.AppResponse response = controller.updateAppTags(
            5L, List.of(
                new AppGraphQlController.AppTagInput(5L, "crm"),
                new AppGraphQlController.AppTagInput(null, "internal")));

        assertThat(response.tagIds()).containsExactly(5L, 6L);

        verify(appFacade).updateAppTags(5L, tags);
        verifyNoMoreInteractions(appFacade);
    }

    @Test
    void testAppMapsInstancesAndInstantsToStrings() {
        AppGraphQlController.AppResponse response = controller.app(5L);

        assertThat(response.id()).isEqualTo(5L);
        assertThat(response.status()).isEqualTo(AppStatus.ACTIVE);
        assertThat(response.projectId()).isEqualTo(9L);
        assertThat(response.workspaceId()).isEqualTo(7L);
        assertThat(response.kind()).isEqualTo(AppKind.STANDALONE);
        assertThat(response.createdDate()).isEqualTo(CREATED_DATE.toString());
        assertThat(response.lastModifiedDate()).isEqualTo(CREATED_DATE.toString());
        assertThat(response.instances()).hasSize(1);

        AppInstanceResponse appInstance = response.instances()
            .getFirst();

        assertThat(appInstance.id()).isEqualTo(APP_INSTANCE_ID);
        assertThat(appInstance.environmentId()).isEqualTo(1L);
        assertThat(appInstance.enabled()).isTrue();
        assertThat(appInstance.hostingTarget()).isEqualTo(AppHostingTarget.VERCEL);
        assertThat(appInstance.url()).isEqualTo("https://x.test");
        assertThat(appInstance.secretKeyHint()).isEqualTo("hint");
        assertThat(appInstance.secretKeyLastUsedDate()).isEqualTo(USED_DATE.toString());
        assertThat(appInstance.userAuthMode()).isEqualTo(AppUserAuthMode.NONE);
    }

    @Test
    void testAppAndTheSummaryOfItsInstancesTellWhetherTheAppHasAnIcon() {
        AppInstanceDTO appInstance = appInstanceDto(USED_DATE);
        AppInstanceDTO appInstanceWithIcon = new AppInstanceDTO(
            appInstance.id(), appInstance.uuid(), new AppInstanceDTO.AppSummary(
                5L, "Sales", null, null, true, AppStatus.ACTIVE),
            appInstance.workspaceId(), appInstance.environment(), appInstance.name(), appInstance.ownerUserId(),
            appInstance.projectDeploymentId(), appInstance.enabled(), appInstance.inVersion(),
            appInstance.projectVersion(), appInstance.visibility(), appInstance.hostingTarget(), appInstance.url(),
            appInstance.secretKeyHint(), appInstance.secretKeyLastUsedDate(), appInstance.userAuthMode(),
            appInstance.configuration(), appInstance.currentAppDeploymentId(), appInstance.deploymentConnectionId(),
            appInstance.deploymentSettings(), appInstance.createdBy(),
            appInstance.createdDate(), appInstance.lastModifiedBy(), appInstance.lastModifiedDate(),
            appInstance.version());

        when(appFacade.getApp(5L)).thenReturn(
            new AppDTO(
                5L, "uuid", "Sales", null, 9L, 7L, AppKind.STANDALONE, 3L, null, List.of(), true, AppStatus.ACTIVE,
                false,
                List.of(appInstanceWithIcon), "alice", CREATED_DATE, "bob", CREATED_DATE, 0));

        AppGraphQlController.AppResponse response = controller.app(5L);

        assertThat(response.hasIcon()).isTrue();
        assertThat(response.instances()
            .getFirst()
            .app()
            .hasIcon()).isTrue();
    }

    @Test
    void testAppMapsNullInstantsToNull() {
        when(appFacade.getApp(5L)).thenReturn(appDto(AppStatus.ACTIVE, List.of(appInstanceDto(null))));

        assertThat(controller.app(5L)
            .instances()
            .getFirst()
            .secretKeyLastUsedDate()).isNull();
    }

    @Test
    void testAppWhoseInstancesTheCallerCannotSeeIsReturnedWithoutInstances() {
        when(appFacade.getApp(5L)).thenReturn(appDto(AppStatus.ACTIVE, List.of()));

        AppGraphQlController.AppResponse response = controller.app(5L);

        assertThat(response.id()).isEqualTo(5L);
        assertThat(response.instances()).isEmpty();
    }

    @Test
    void testAppsListsEveryAppOfTheWorkspaceWhateverItsInstances() {
        AppDTO appWithoutInstances = new AppDTO(
            6L, "uuid-6", "Support", null, 9L, 7L, AppKind.STANDALONE, 3L, null, List.of(), false, AppStatus.DRAFT,
            false, List.of(), "alice", CREATED_DATE, "bob", CREATED_DATE, 0);

        when(appFacade.getApps(7L)).thenReturn(
            List.of(appDto(AppStatus.ACTIVE, List.of(appInstanceDto(USED_DATE))), appWithoutInstances));

        assertThat(controller.apps(7L)).extracting(AppGraphQlController.AppResponse::id)
            .containsExactly(5L, 6L);
    }

    @Test
    void testAppUserAuthAvailableAsksTheFacade() {
        when(appFacade.isUserAuthAvailable(7L)).thenReturn(true);

        assertThat(controller.appUserAuthAvailable(7L)).isTrue();

        when(appFacade.isUserAuthAvailable(7L)).thenReturn(false);

        assertThat(controller.appUserAuthAvailable(7L)).isFalse();
    }

    @Test
    void testUpdateAppPassesOnlyAppFieldsInOneCall() {
        when(appFacade.updateApp(5L, "Sales", null, null, null)).thenReturn(appDto(AppStatus.ACTIVE, List.of()));

        AppGraphQlController.AppResponse response = controller.updateApp(
            5L, new AppGraphQlController.AppUpdateInput("Sales", null, null, null));

        assertThat(response.id()).isEqualTo(5L);

        verify(appFacade).updateApp(5L, "Sales", null, null, null);
        verifyNoMoreInteractions(appFacade);
    }

    @Test
    void testUpdateAppStatusPassesTheLifecycleStatus() {
        when(appFacade.updateAppStatus(5L, AppStatus.ARCHIVED)).thenReturn(appDto(AppStatus.ARCHIVED, List.of()));

        assertThat(controller.updateAppStatus(5L, AppStatus.ARCHIVED)
            .status()).isEqualTo(AppStatus.ARCHIVED);
    }

    @Test
    void testDeleteAppDelegatesAndReturnsTrue() {
        assertThat(controller.deleteApp(5L)).isTrue();

        verify(appFacade).deleteApp(5L);
    }

    @Test
    void testSecretKeyResponseToStringRedactsTheKey() {
        AppInstanceSecretKeyResponse response = new AppInstanceSecretKeyResponse(null, "bc_live_plaintext-key");

        assertThat(response.toString()).doesNotContain("bc_live_plaintext-key")
            .contains("[REDACTED]");
    }

    @Test
    void testAppComponentOperationsDelegatesToFacade() {
        when(appFacade.getComponentOperations("slack", 1))
            .thenReturn(new AppComponentOperationsDTO(List.of("a"), List.of("t")));

        assertThat(controller.appComponentOperations("slack", 1)).isEqualTo(
            new AppGraphQlController.AppComponentOperationsResponse(List.of("a"), List.of("t")));
    }

    private static AppDTO appDto(AppStatus status, List<AppInstanceDTO> appInstances) {
        return new AppDTO(
            5L, "uuid", "Sales", null, 9L, 7L, AppKind.STANDALONE, 3L, null, List.of(), false, status, false,
            appInstances, "alice", CREATED_DATE, "bob", CREATED_DATE, 0);
    }

    private static AppInstanceDTO appInstanceDto(Instant secretKeyLastUsedDate) {
        return new AppInstanceDTO(
            APP_INSTANCE_ID, "instance-uuid",
            new AppInstanceDTO.AppSummary(5L, "Sales", null, null, false, AppStatus.ACTIVE), 7L, Environment.STAGING,
            "Staging", 3L, 31L, true, true, 1, ResourceVisibility.WORKSPACE, AppHostingTarget.VERCEL,
            "https://x.test", "hint", secretKeyLastUsedDate, AppUserAuthMode.NONE, Map.of(), null, null, Map.of(),
            "alice",
            CREATED_DATE, "bob", CREATED_DATE, 0);
    }
}

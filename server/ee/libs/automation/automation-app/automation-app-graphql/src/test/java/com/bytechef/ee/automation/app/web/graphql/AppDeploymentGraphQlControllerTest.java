/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.app.domain.AppDeploymentProviderType;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.dto.AppDeploymentDTO;
import com.bytechef.ee.automation.app.dto.AppVersionDTO;
import com.bytechef.ee.automation.app.dto.MovedLinkDTO;
import com.bytechef.ee.automation.app.facade.AppDeploymentFacade;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.needs.AppServerSetValueType;
import com.bytechef.ee.automation.app.web.graphql.AppDeploymentGraphQlController.AppDeploymentResponse;
import com.bytechef.ee.automation.app.web.graphql.AppDeploymentGraphQlController.AppDeploymentsKey;
import com.bytechef.ee.automation.app.web.graphql.AppDeploymentGraphQlController.AppDeploymentsResponse;
import com.bytechef.ee.automation.app.web.graphql.AppDeploymentGraphQlController.AppMovedLinkResponse;
import com.bytechef.ee.automation.app.web.graphql.AppDeploymentGraphQlController.AppNeededTable;
import com.bytechef.ee.automation.app.web.graphql.AppDeploymentGraphQlController.AppVersionResponse;
import com.bytechef.ee.automation.app.web.graphql.AppGraphQlMapper.AppInstanceResponse;
import com.bytechef.ee.automation.app.web.graphql.AppGraphQlMapper.AppSummaryResponse;
import com.bytechef.platform.data.table.domain.ColumnType;
import graphql.GraphQLContext;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import org.dataloader.DataLoader;
import org.dataloader.DataLoaderRegistry;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.graphql.execution.BatchLoaderRegistry;
import org.springframework.graphql.execution.DefaultBatchLoaderRegistry;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * @version ee
 */
class AppDeploymentGraphQlControllerTest {

    private static final Instant CREATED_DATE = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant FINISHED_DATE = Instant.parse("2026-01-01T00:05:00Z");

    private static final long APP_ID = 5L;
    private static final long APP_INSTANCE_ID = 50L;
    private static final long OTHER_APP_INSTANCE_ID = 51L;
    private static final long APP_VERSION_ID = 70L;

    private AppDeploymentFacade appDeploymentFacade;
    private DataLoader<AppDeploymentsKey, AppDeploymentsResponse> appDeploymentsDataLoader;
    private AppDeploymentGraphQlController controller;

    @BeforeEach
    void beforeEach() {
        appDeploymentFacade = mock(AppDeploymentFacade.class);

        BatchLoaderRegistry batchLoaderRegistry = new DefaultBatchLoaderRegistry();

        controller = new AppDeploymentGraphQlController(appDeploymentFacade, batchLoaderRegistry);

        DataLoaderRegistry dataLoaderRegistry = DataLoaderRegistry.newRegistry()
            .build();

        batchLoaderRegistry.registerDataLoaders(dataLoaderRegistry, GraphQLContext.getDefault());

        appDeploymentsDataLoader = dataLoaderRegistry.getDataLoader(AppDeploymentsResponse.class.getName());
    }

    @Test
    void testControllerOwnsNoAuthorization() {
        for (Method method : AppDeploymentGraphQlController.class.getDeclaredMethods()) {
            assertThat(method.getAnnotation(PreAuthorize.class)).as(method.getName())
                .isNull();
        }
    }

    @Test
    void testAppReleasesCarriesTheProjectVersionTheCommitAndTheDates() {
        when(appDeploymentFacade.getDeployments(APP_INSTANCE_ID, 50)).thenReturn(List.of(appDeploymentDto(90L, true)));

        AppDeploymentResponse response = controller.appReleases(APP_INSTANCE_ID, null)
            .getFirst();

        assertThat(response.id()).isEqualTo(90L);
        assertThat(response.appInstanceId()).isEqualTo(APP_INSTANCE_ID);
        assertThat(response.appVersion()
            .projectVersion()).isEqualTo(3);
        assertThat(response.provider()).isEqualTo(AppDeploymentProviderType.EXTERNAL);
        assertThat(response.status()).isEqualTo(AppDeploymentStatus.READY);
        assertThat(response.url()).isEqualTo("https://crm.example.com");
        assertThat(response.current()).isTrue();
        assertThat(response.createdDate()).isEqualTo(CREATED_DATE.toString());
        assertThat(response.finishedDate()).isEqualTo(FINISHED_DATE.toString());
        assertThat(response.gitCommitSha()).isEqualTo("abc123");

        verify(appDeploymentFacade).getDeployments(APP_INSTANCE_ID, 50);
        verifyNoMoreInteractions(appDeploymentFacade);
    }

    @Test
    void testDeploymentResponseCarriesNoMetadata() {
        assertThat(Arrays.stream(AppDeploymentResponse.class.getRecordComponents())
            .map(RecordComponent::getName)).isNotEmpty()
                .doesNotContain("metadata");
    }

    @Test
    void testDeploymentsOfSeveralInstancesAreOneFacadeCall() {
        AppInstanceResponse firstAppInstance = appInstanceResponse(APP_INSTANCE_ID, 91L);
        AppInstanceResponse secondAppInstance = appInstanceResponse(OTHER_APP_INSTANCE_ID, null);

        when(appDeploymentFacade.getDeployments(List.of(APP_INSTANCE_ID, OTHER_APP_INSTANCE_ID), 50))
            .thenReturn(Map.of(APP_INSTANCE_ID, List.of(appDeploymentDto(91L, true), appDeploymentDto(90L, false))));

        CompletableFuture<List<AppDeploymentResponse>> firstDeployments = controller.deployments(
            firstAppInstance, null, appDeploymentsDataLoader);
        CompletableFuture<List<AppDeploymentResponse>> secondDeployments = controller.deployments(
            secondAppInstance, null, appDeploymentsDataLoader);

        appDeploymentsDataLoader.dispatchAndJoin();

        assertThat(firstDeployments.join()).extracting(AppDeploymentResponse::id)
            .containsExactly(91L, 90L);
        assertThat(secondDeployments.join()).isEmpty();

        verify(appDeploymentFacade).getDeployments(List.of(APP_INSTANCE_ID, OTHER_APP_INSTANCE_ID), 50);
        verifyNoMoreInteractions(appDeploymentFacade);
    }

    @Test
    void testListsPassAGivenLimitToTheFacade() {
        when(appDeploymentFacade.getDeployments(APP_INSTANCE_ID, 200)).thenReturn(List.of());
        when(appDeploymentFacade.getDeployments(List.of(APP_INSTANCE_ID), 200)).thenReturn(Map.of());

        assertThat(controller.appReleases(APP_INSTANCE_ID, 200)).isEmpty();

        CompletableFuture<List<AppDeploymentResponse>> deployments = controller.deployments(
            appInstanceResponse(APP_INSTANCE_ID, 91L), 200, appDeploymentsDataLoader);

        appDeploymentsDataLoader.dispatchAndJoin();

        assertThat(deployments.join()).isEmpty();

        verify(appDeploymentFacade).getDeployments(APP_INSTANCE_ID, 200);
        verify(appDeploymentFacade).getDeployments(List.of(APP_INSTANCE_ID), 200);
        verifyNoMoreInteractions(appDeploymentFacade);
    }

    @Test
    void testListsWithoutALimitUseTheDefaultOfFifty() {
        when(appDeploymentFacade.getDeployments(APP_INSTANCE_ID, AppDeploymentFacade.DEFAULT_LIST_LIMIT))
            .thenReturn(List.of());

        controller.appReleases(APP_INSTANCE_ID, null);

        verify(appDeploymentFacade).getDeployments(APP_INSTANCE_ID, 50);
    }

    @Test
    void testCurrentDeploymentsOfSeveralInstancesAreOneFacadeCall() {
        AppInstanceResponse firstAppInstance = appInstanceResponse(APP_INSTANCE_ID, 91L);
        AppInstanceResponse secondAppInstance = appInstanceResponse(OTHER_APP_INSTANCE_ID, 92L);

        when(appDeploymentFacade.getCurrentDeployments(List.of(APP_INSTANCE_ID, OTHER_APP_INSTANCE_ID)))
            .thenReturn(Map.of(APP_INSTANCE_ID, appDeploymentDto(91L, true)));

        Map<AppInstanceResponse, AppDeploymentResponse> currentDeployments = controller.currentDeployment(
            List.of(firstAppInstance, secondAppInstance));

        assertThat(currentDeployments).containsOnlyKeys(firstAppInstance);
        assertThat(currentDeployments.get(firstAppInstance)
            .current()).isTrue();

        verify(appDeploymentFacade).getCurrentDeployments(List.of(APP_INSTANCE_ID, OTHER_APP_INSTANCE_ID));
        verifyNoMoreInteractions(appDeploymentFacade);
    }

    @Test
    void testMovedLinksOfSeveralInstancesAreOneFacadeCall() {
        AppInstanceResponse firstAppInstance = appInstanceResponse(APP_INSTANCE_ID, 91L);
        AppInstanceResponse secondAppInstance = appInstanceResponse(OTHER_APP_INSTANCE_ID, 92L);

        when(appDeploymentFacade.getMovedLinks(List.of(APP_INSTANCE_ID, OTHER_APP_INSTANCE_ID)))
            .thenReturn(Map.of(APP_INSTANCE_ID, List.of(new MovedLinkDTO("requests", "customer"))));

        assertThat(controller.movedLinks(List.of(firstAppInstance, secondAppInstance)))
            .containsExactlyInAnyOrderEntriesOf(
                Map.of(
                    firstAppInstance, List.of(new AppMovedLinkResponse("requests", "customer")), secondAppInstance,
                    List.of()));

        verify(appDeploymentFacade).getMovedLinks(List.of(APP_INSTANCE_ID, OTHER_APP_INSTANCE_ID));
        verifyNoMoreInteractions(appDeploymentFacade);
    }

    @Test
    void testCurrentDeploymentOfAnInstanceNeverDeployedIsNullWithoutAFacadeCall() {
        assertThat(controller.currentDeployment(List.of(appInstanceResponse(APP_INSTANCE_ID, null)))).isEmpty();

        verifyNoInteractions(appDeploymentFacade);
    }

    @Test
    void testCancelAppReleaseIsOneFacadeCall() {
        when(appDeploymentFacade.cancel(APP_INSTANCE_ID, 93L)).thenReturn(appDeploymentDto(93L, false));

        AppDeploymentResponse response = controller.cancelAppRelease(APP_INSTANCE_ID, 93L);

        assertThat(response.id()).isEqualTo(93L);

        verify(appDeploymentFacade).cancel(APP_INSTANCE_ID, 93L);
        verifyNoMoreInteractions(appDeploymentFacade);
    }

    @Test
    void testRetryAppReleaseIsOneFacadeCall() {
        when(appDeploymentFacade.retry(APP_INSTANCE_ID)).thenReturn(appDeploymentDto(94L, false));

        assertThat(controller.retryAppRelease(APP_INSTANCE_ID)
            .id()).isEqualTo(94L);

        verify(appDeploymentFacade).retry(APP_INSTANCE_ID);
        verifyNoMoreInteractions(appDeploymentFacade);
    }

    @Test
    void testAppVersionsCarriesTheCommitOfEachVersion() {
        when(appDeploymentFacade.getAppVersions(APP_ID)).thenReturn(List.of(appVersionDto()));

        assertThat(controller.appVersions(APP_ID)).extracting(AppVersionResponse::id, AppVersionResponse::gitCommitSha)
            .containsExactly(tuple(APP_VERSION_ID, appVersionDto().gitCommitSha()));
    }

    @Test
    void testAppVersionsNamesEveryTableNeedAndTheColumnsThatHoldThePerson() {
        TableNeed ownedTableNeed = new TableNeed(
            "requests", Map.of("owner_id", ColumnType.STRING),
            Set.of(AppDataTableOperation.UPDATE, AppDataTableOperation.READ),
            "owner_id",
            List.of(), Map.of());
        TableNeed stampedTableNeed = new TableNeed(
            "notes", Map.of("created_by", ColumnType.STRING, "status", ColumnType.STRING),
            Set.of(AppDataTableOperation.CREATE), null, List.of(),
            Map.of(
                "created_by", new AppServerSetValue(AppServerSetValueType.CALLER_ID, null), "status",
                new AppServerSetValue(AppServerSetValueType.CONSTANT, "secret")));
        TableNeed openTableNeed = new TableNeed(
            "stock", Map.of("item", ColumnType.STRING), Set.of(AppDataTableOperation.READ), null, List.of(),
            Map.of());

        AppNeeds needs = new AppNeeds(
            Map.of(), Map.of("requests", ownedTableNeed, "notes", stampedTableNeed, "stock", openTableNeed), Map.of(),
            Map.of());

        when(appDeploymentFacade.getAppVersions(APP_ID)).thenReturn(
            List.of(new AppVersionDTO(APP_VERSION_ID, APP_ID, 3, "main", "abc123", needs, "alice", CREATED_DATE)));

        AppVersionResponse appVersionResponse = controller.appVersions(APP_ID)
            .getFirst();

        assertThat(appVersionResponse.neededTables()).containsExactly(
            new AppNeededTable("notes", List.of(AppDataTableOperation.CREATE), null, List.of("created_by")),
            new AppNeededTable(
                "requests", List.of(AppDataTableOperation.READ, AppDataTableOperation.UPDATE), "owner_id", List.of()),
            new AppNeededTable("stock", List.of(AppDataTableOperation.READ), null, List.of()));
    }

    @Test
    void testDeploymentProviderAvailableAsksTheFacadeForTheInstancesHostingTarget() {
        when(appDeploymentFacade.isDeploymentProviderAvailable(AppHostingTarget.VERCEL)).thenReturn(true);

        assertThat(controller.deploymentProviderAvailable(appInstanceResponse(APP_INSTANCE_ID, null))).isTrue();

        verify(appDeploymentFacade).isDeploymentProviderAvailable(AppHostingTarget.VERCEL);
        verifyNoMoreInteractions(appDeploymentFacade);
    }

    private static AppVersionDTO appVersionDto() {
        return new AppVersionDTO(
            APP_VERSION_ID, APP_ID, 3, "main", "abc123", new AppNeeds(Map.of(), Map.of(), Map.of(), Map.of()), "alice",
            CREATED_DATE);
    }

    private static AppDeploymentDTO appDeploymentDto(long id, boolean current) {
        return new AppDeploymentDTO(
            id, APP_INSTANCE_ID, appVersionDto(), AppDeploymentProviderType.EXTERNAL, null, "https://crm.example.com",
            AppDeploymentStatus.READY, null, Map.of("internal", "value"), current, "alice", CREATED_DATE,
            FINISHED_DATE, "abc123");
    }

    private static AppInstanceResponse appInstanceResponse(
        long appInstanceId, @Nullable Long currentAppDeploymentId) {

        return new AppInstanceResponse(
            appInstanceId, "instance-uuid",
            new AppSummaryResponse(APP_ID, "Sales", null, null, false, AppStatus.ACTIVE), 7L, 2L, "Production", 3L,
            31L, true, true, 1, "WORKSPACE", AppHostingTarget.VERCEL, null, null, null, AppUserAuthMode.NONE,
            Map.of(), currentAppDeploymentId, null, Map.of(), "alice", null, "bob", null, 0);
    }
}

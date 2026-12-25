/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import com.bytechef.ee.automation.app.deployment.AppDeploymentSettingsException;
import com.bytechef.ee.automation.app.deployment.AppDeploymentStatusJob;
import com.bytechef.ee.automation.app.deployment.AppReleaseStarter;
import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppDeploymentProviderType;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.dto.AppDeploymentDTO;
import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO;
import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO.ConfirmedNeedDTO;
import com.bytechef.ee.automation.app.exception.AppDeploymentStartException;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.reach.AppReach;
import com.bytechef.ee.automation.app.reach.AppReach.ConnectionReach;
import com.bytechef.ee.automation.app.reach.AppReachResolver;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.awaitility.Awaitility;
import org.awaitility.core.ThrowingRunnable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.security.concurrent.DelegatingSecurityContextExecutorService;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.ConcurrencyThrottleSupport;

/**
 * @version ee
 */
class AppReleaseIntTest extends AbstractAppDeploymentIntTest {

    private static final String THIRD_COMMIT = "c".repeat(40);

    @Autowired
    @Qualifier("appExecutor")
    private SimpleAsyncTaskExecutor appExecutor;

    @Autowired
    private AppDeploymentFacade appDeploymentFacade;

    @Autowired
    private AppDeploymentService appDeploymentService;

    @Autowired
    private AppDeploymentStatusJob appDeploymentStatusJob;

    @Autowired
    private AppReachResolver appReachResolver;

    @MockitoSpyBean
    private AppReleaseStarter appReleaseStarter;

    @Autowired
    private RecordingAppDeploymentProvider recordingAppDeploymentProvider;

    private long appId;
    private long appInstanceId;
    private long projectDeploymentId;

    @BeforeEach
    void beforeEachReleaseTest() {
        recordingAppDeploymentProvider.reset();
    }

    @Test
    void testADeployWritesOneWaitingReleaseInTheProjectsTransactionAndARollbackWritesNone() {
        recordingAppDeploymentProvider.setStartStatus(AppDeploymentStatus.READY);

        deployApp(FIRST_COMMIT, AppHostingTarget.VERCEL);
        awaitOnline(FIRST_COMMIT);

        int secondVersion = publishVersion(SECOND_COMMIT);

        TransactionTemplate transactionTemplate = new TransactionTemplate(platformTransactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            changeVersion(projectDeploymentId, secondVersion);

            assertThat(getReleases())
                .extracting(AppDeployment::getGitCommitSha, AppDeployment::getStatus)
                .containsExactly(
                    tuple(SECOND_COMMIT, AppDeploymentStatus.QUEUED), tuple(FIRST_COMMIT, AppDeploymentStatus.READY));

            transactionStatus.setRollbackOnly();
        });

        assertThat(getReleases()).extracting(AppDeployment::getStatus)
            .containsExactly(AppDeploymentStatus.READY);
        assertThat(getAppInstance(appId, projectDeploymentId).getProjectVersion()).isEqualTo(1);

        changeVersion(projectDeploymentId, secondVersion);

        awaitOnline(SECOND_COMMIT);

        assertThat(recordingAppDeploymentProvider.getCommits()).containsExactly(FIRST_COMMIT, SECOND_COMMIT);
    }

    @Test
    void testWithoutTheStartAfterTheCommitTheNextSweepStartsTheRelease() {
        doNothing().when(appReleaseStarter)
            .startQueued(anyLong());

        deployApp(FIRST_COMMIT, AppHostingTarget.VERCEL);

        verify(appReleaseStarter, timeout(10_000)).startQueued(appInstanceId);

        assertThat(getReleases()).extracting(AppDeployment::getStatus)
            .containsExactly(AppDeploymentStatus.QUEUED);
        assertThat(recordingAppDeploymentProvider.getCommits()).isEmpty();

        doCallRealMethod().when(appReleaseStarter)
            .startQueued(anyLong());

        appDeploymentStatusJob.pollDeployments();

        awaitSteady(() -> {
            assertThat(recordingAppDeploymentProvider.getCommits()).containsExactly(FIRST_COMMIT);
            assertThat(getReleases()).extracting(AppDeployment::getStatus)
                .containsExactly(AppDeploymentStatus.BUILDING);
        });
    }

    @Test
    void testADeployCommitReturnsWhileTheAppExecutorIsBusyAndTheReleaseStillStarts() throws Exception {
        recordingAppDeploymentProvider.setStartStatus(AppDeploymentStatus.READY);

        deployApp(FIRST_COMMIT, AppHostingTarget.VERCEL);
        awaitOnline(FIRST_COMMIT);

        int secondVersion = publishVersion(SECOND_COMMIT);

        CountDownLatch appCallLatch = new CountDownLatch(1);

        ExecutorService executorService = new DelegatingSecurityContextExecutorService(
            Executors.newSingleThreadExecutor());

        appExecutor.setConcurrencyLimit(1);

        try {
            appExecutor.execute(() -> {
                try {
                    appCallLatch.await(20, TimeUnit.SECONDS);
                } catch (InterruptedException interruptedException) {
                    Thread.currentThread()
                        .interrupt();
                }
            });

            Future<?> deployment = executorService.submit(() -> changeVersion(projectDeploymentId, secondVersion));

            deployment.get(5, TimeUnit.SECONDS);

            awaitOnline(SECOND_COMMIT);
        } finally {
            appCallLatch.countDown();

            executorService.close();

            appExecutor.setConcurrencyLimit(ConcurrencyThrottleSupport.UNBOUNDED_CONCURRENCY);
        }

        assertThat(recordingAppDeploymentProvider.getCommits()).containsExactly(FIRST_COMMIT, SECOND_COMMIT);
    }

    @Test
    void testSwitchingAnAppOffCancelsItsWaitingRelease() {
        deployApp(FIRST_COMMIT, AppHostingTarget.VERCEL);

        String firstProviderDeploymentId = awaitProviderDeploymentId();

        int secondVersion = publishVersion(SECOND_COMMIT);

        changeVersion(projectDeploymentId, secondVersion);

        appInstanceFacade.enableAppInstance(appInstanceId, false);

        assertThat(getReleases())
            .extracting(AppDeployment::getGitCommitSha, AppDeployment::getStatus)
            .containsExactly(
                tuple(SECOND_COMMIT, AppDeploymentStatus.CANCELED), tuple(FIRST_COMMIT, AppDeploymentStatus.BUILDING));

        recordingAppDeploymentProvider.finish(firstProviderDeploymentId, AppDeploymentStatus.READY);

        appDeploymentStatusJob.pollDeployments();

        assertThat(recordingAppDeploymentProvider.getCommits()).containsExactly(FIRST_COMMIT);
        assertNothingBlocksTheVersion(secondVersion);
    }

    @Test
    void testDeployingAVersionWithoutTheAppCancelsItsWaitingRelease() {
        deployApp(FIRST_COMMIT, AppHostingTarget.VERCEL);

        String firstProviderDeploymentId = awaitProviderDeploymentId();

        int secondVersion = publishVersion(SECOND_COMMIT);

        changeVersion(projectDeploymentId, secondVersion);

        appFacade.deleteApp(appId);

        int versionWithoutTheApp = publishProject();

        changeVersion(projectDeploymentId, versionWithoutTheApp);

        assertThat(getAppInstance(appId, projectDeploymentId).isInVersion()).isFalse();
        assertThat(getReleases())
            .extracting(AppDeployment::getGitCommitSha, AppDeployment::getStatus)
            .containsExactly(
                tuple(SECOND_COMMIT, AppDeploymentStatus.CANCELED), tuple(FIRST_COMMIT, AppDeploymentStatus.BUILDING));

        recordingAppDeploymentProvider.finish(firstProviderDeploymentId, AppDeploymentStatus.READY);

        appDeploymentStatusJob.pollDeployments();

        assertThat(recordingAppDeploymentProvider.getCommits()).containsExactly(FIRST_COMMIT);
        assertNothingBlocksTheVersion(secondVersion);

        projectFacade.deleteProjectVersion(projectId, secondVersion);
    }

    @Test
    void testAWaitingReleaseOfASwitchedOffAppIsCanceledAtItsStart() {
        recordingAppDeploymentProvider.setStartStatus(AppDeploymentStatus.READY);

        deployApp(FIRST_COMMIT, AppHostingTarget.VERCEL);
        awaitOnline(FIRST_COMMIT);

        appInstanceFacade.enableAppInstance(appInstanceId, false);

        AppDeployment slippedRelease = createWaitingRelease(getAppVersion(appId, 1).getId(), SECOND_COMMIT);

        appDeploymentStatusJob.pollDeployments();

        awaitAsserted(() -> assertThat(appDeploymentService.getAppDeployment(slippedRelease.getId())
            .getStatus()).isEqualTo(AppDeploymentStatus.CANCELED));
        assertThat(recordingAppDeploymentProvider.getCommits()).containsExactly(FIRST_COMMIT);
        assertThatCode(() -> appDeploymentService.checkNoDeploymentInProgress(appInstanceId))
            .doesNotThrowAnyException();
    }

    @Test
    void testAWaitingReleaseOfAnotherVersionThanTheDeploymentsIsCanceledAtItsStart() {
        recordingAppDeploymentProvider.setStartStatus(AppDeploymentStatus.READY);

        deployApp(FIRST_COMMIT, AppHostingTarget.VERCEL);
        awaitOnline(FIRST_COMMIT);

        int secondVersion = publishVersion(SECOND_COMMIT);

        AppDeployment slippedRelease = createWaitingRelease(getAppVersion(appId, secondVersion).getId(), SECOND_COMMIT);

        appDeploymentStatusJob.pollDeployments();

        awaitAsserted(() -> assertThat(appDeploymentService.getAppDeployment(slippedRelease.getId())
            .getStatus()).isEqualTo(AppDeploymentStatus.CANCELED));
        assertThat(recordingAppDeploymentProvider.getCommits()).containsExactly(FIRST_COMMIT);
        assertNothingBlocksTheVersion(secondVersion);
    }

    @Test
    void testTwoSweepsAtOnceStartAWaitingReleaseOnce() throws Exception {
        doNothing().when(appReleaseStarter)
            .startQueued(anyLong());

        deployApp(FIRST_COMMIT, AppHostingTarget.VERCEL);

        verify(appReleaseStarter, timeout(10_000)).startQueued(appInstanceId);

        doCallRealMethod().when(appReleaseStarter)
            .startQueued(anyLong());

        recordingAppDeploymentProvider.setDelay(Duration.ofMillis(500));

        CyclicBarrier cyclicBarrier = new CyclicBarrier(2);
        List<Future<?>> sweeps = new ArrayList<>();

        try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
            for (int index = 0; index < 2; index++) {
                sweeps.add(executorService.submit(() -> {
                    cyclicBarrier.await(10, TimeUnit.SECONDS);

                    appDeploymentStatusJob.pollDeployments();

                    return null;
                }));
            }

            for (Future<?> sweep : sweeps) {
                sweep.get(30, TimeUnit.SECONDS);
            }
        }

        awaitSteady(() -> {
            assertThat(recordingAppDeploymentProvider.getCommits()).containsExactly(FIRST_COMMIT);
            assertThat(getReleases()).extracting(AppDeployment::getStatus)
                .containsExactly(AppDeploymentStatus.BUILDING);
        });
    }

    @Test
    void testAVersionWithoutACommitGivesAFailedReleaseAndTheProjectStaysDeployed() {
        deployApp(null, AppHostingTarget.VERCEL);

        assertThat(getReleases()).singleElement()
            .satisfies(release -> {
                assertThat(release.getStatus()).isEqualTo(AppDeploymentStatus.FAILED);
                assertThat(release.getErrorMessage()).contains("commit");
            });
        assertThat(getAppInstance(appId, projectDeploymentId).isEnabled()).isTrue();
        assertThat(recordingAppDeploymentProvider.getCommits()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({
        "CONNECTION_REFUSED, credentials", "GIT_REF_MISSING, git ref", "PROJECT_NOT_FOUND, project"
    })
    void testAReleaseThatCannotStartNamesWhatToFix(AppDeploymentStartException.Reason reason, String cause) {
        recordingAppDeploymentProvider.setFailure(new AppDeploymentStartException(reason));

        deployApp(FIRST_COMMIT, AppHostingTarget.VERCEL);

        AppDeployment release = awaitTerminal();

        assertThat(release.getStatus()).isEqualTo(AppDeploymentStatus.FAILED);
        assertThat(release.getErrorMessage()).contains(cause);
    }

    @Test
    void testInvalidDeploymentSettingsGiveAFailedReleaseThatSaysSo() {
        recordingAppDeploymentProvider.setFailure(new AppDeploymentSettingsException("projectId"));

        deployApp(FIRST_COMMIT, AppHostingTarget.VERCEL);

        AppDeployment release = awaitTerminal();

        assertThat(release.getErrorMessage()).contains("deployment settings");
    }

    @Test
    void testAMissingProviderGivesAFailedReleaseAndTheProjectStaysDeployed() {
        deployApp(FIRST_COMMIT, AppHostingTarget.SELF_HOSTED);

        AppDeployment release = awaitTerminal();

        assertThat(release.getStatus()).isEqualTo(AppDeploymentStatus.FAILED);
        assertThat(release.getErrorMessage()).contains("provider");

        int secondVersion = publishVersion(SECOND_COMMIT);

        changeVersion(projectDeploymentId, secondVersion);

        Awaitility.await()
            .atMost(Duration.ofSeconds(10))
            .untilAsserted(() -> assertThat(getReleases()).extracting(AppDeployment::getStatus)
                .containsExactly(AppDeploymentStatus.FAILED, AppDeploymentStatus.FAILED));

        assertThat(getAppInstance(appId, projectDeploymentId).getProjectVersion()).isEqualTo(secondVersion);
    }

    @Test
    void testAConnectionOfAnotherComponentGivesAFailedRelease() {
        doNothing().when(appReleaseStarter)
            .startQueued(anyLong());

        deployApp(FIRST_COMMIT, AppHostingTarget.VERCEL);

        verify(appReleaseStarter, timeout(10_000)).startQueued(appInstanceId);

        AppInstance appInstance = getAppInstance(appId, projectDeploymentId);

        jdbcTemplate.update(
            "UPDATE connection SET component_name = 'slack' WHERE id = ?", appInstance.getDeploymentConnectionId());

        doCallRealMethod().when(appReleaseStarter)
            .startQueued(anyLong());

        appReleaseStarter.startQueued(appInstanceId);

        assertThat(getReleases()).singleElement()
            .satisfies(release -> {
                assertThat(release.getStatus()).isEqualTo(AppDeploymentStatus.FAILED);
                assertThat(release.getErrorMessage()).contains("connection");
            });
        assertThat(recordingAppDeploymentProvider.getCommits()).isEmpty();
    }

    @Test
    void testTheSameCommitAsTheOneOnlineIsLiveAtOnceWithoutASecondBuild() {
        recordingAppDeploymentProvider.setStartStatus(AppDeploymentStatus.READY);

        deployApp(FIRST_COMMIT, AppHostingTarget.VERCEL);

        AppDeployment firstRelease = awaitOnline(FIRST_COMMIT);

        assertThat(getReachedActionNames()).containsExactly("sendMessage");

        int widerVersion = publishVersion(FIRST_COMMIT, "deleteMessage", "sendMessage");

        appConfirmedNeedsFacade.confirm(appInstanceId, widerVersion, chatChoice(getConnectionId()));

        assertThat(getReachedActionNames()).containsExactly("sendMessage");

        changeVersion(projectDeploymentId, widerVersion);

        AppDeployment online = fetchOnline().orElseThrow();

        assertThat(online.getId()).isNotEqualTo(firstRelease.getId());
        assertThat(online.getAppVersionId()).isEqualTo(getAppVersion(appId, widerVersion).getId());
        assertThat(online.getStatus()).isEqualTo(AppDeploymentStatus.READY);
        assertThat(online.getUrl()).isEqualTo(firstRelease.getUrl());
        assertThat(online.getProviderDeploymentId()).isEqualTo(firstRelease.getProviderDeploymentId());
        assertThat(getReachedActionNames()).containsExactly("deleteMessage", "sendMessage");

        int narrowedVersion = publishVersion(FIRST_COMMIT, "deleteMessage");

        changeVersion(projectDeploymentId, narrowedVersion);

        assertThat(getReachedActionNames()).containsExactly("deleteMessage");

        changeVersion(projectDeploymentId, 1);

        assertThat(getReachedActionNames()).containsExactly("sendMessage");

        awaitSteady(() -> assertThat(recordingAppDeploymentProvider.getCommits()).containsExactly(FIRST_COMMIT));
    }

    @Test
    void testTheSameCommitAsTheRunningReleaseIsLiveOnceThatReleaseIsOnline() {
        deployApp(FIRST_COMMIT, AppHostingTarget.VERCEL);

        String providerDeploymentId = awaitProviderDeploymentId();

        int widerVersion = publishVersion(FIRST_COMMIT, "deleteMessage", "sendMessage");

        appConfirmedNeedsFacade.confirm(appInstanceId, widerVersion, chatChoice(getConnectionId()));

        changeVersion(projectDeploymentId, widerVersion);

        assertThat(getReleases()).extracting(AppDeployment::getStatus)
            .containsExactly(AppDeploymentStatus.BUILDING);

        recordingAppDeploymentProvider.finish(providerDeploymentId, AppDeploymentStatus.READY);

        appDeploymentStatusJob.pollDeployments();

        awaitAsserted(() -> assertThat(fetchOnline()).get()
            .extracting(AppDeployment::getAppVersionId)
            .isEqualTo(getAppVersion(appId, widerVersion).getId()));

        assertThat(getReleases()).extracting(AppDeployment::getStatus)
            .containsExactly(AppDeploymentStatus.READY, AppDeploymentStatus.READY);
        assertThat(getReachedActionNames()).containsExactly("deleteMessage", "sendMessage");
        assertThat(recordingAppDeploymentProvider.getCommits()).containsExactly(FIRST_COMMIT);
    }

    @Test
    void testSwitchingOnAVersionOfTheOnlineCommitMakesItLive() {
        recordingAppDeploymentProvider.setStartStatus(AppDeploymentStatus.READY);

        deployApp(FIRST_COMMIT, AppHostingTarget.VERCEL);
        awaitOnline(FIRST_COMMIT);

        int narrowedVersion = publishVersion(FIRST_COMMIT, "deleteMessage");

        appInstanceFacade.enableAppInstance(appInstanceId, false);

        changeVersion(projectDeploymentId, narrowedVersion);

        appConfirmedNeedsFacade.confirm(appInstanceId, narrowedVersion, chatChoice(getConnectionId()));
        appInstanceFacade.enableAppInstance(appInstanceId, true);

        assertThat(getReachedActionNames()).containsExactly("deleteMessage");
        assertThat(recordingAppDeploymentProvider.getCommits()).containsExactly(FIRST_COMMIT);
    }

    @Test
    void testANeedOfTheOnlineVersionIsUsedWhileTheDeployedOneIsNotOnline() {
        recordingAppDeploymentProvider.setStartStatus(AppDeploymentStatus.READY);

        deployApp(FIRST_COMMIT, AppHostingTarget.VERCEL);
        awaitOnline(FIRST_COMMIT);

        int secondVersion = publishVersion(SECOND_COMMIT, "deleteMessage");

        appConfirmedNeedsFacade.confirm(appInstanceId, secondVersion, chatChoice(getConnectionId()));

        assertThat(getUsedActionNames()).containsExactly(List.of("sendMessage"));

        recordingAppDeploymentProvider.setFailure(new IllegalStateException("Vercel is down"));

        changeVersion(projectDeploymentId, secondVersion);

        awaitAsserted(() -> assertThat(getReleases()).extracting(AppDeployment::getStatus)
            .containsExactly(AppDeploymentStatus.FAILED, AppDeploymentStatus.READY));

        assertThat(getUsedActionNames()).containsExactly(List.of("sendMessage"));
        assertThat(getReachedActionNames()).containsExactly("sendMessage");

        recordingAppDeploymentProvider.setFailure(null);

        appDeploymentFacade.retry(appInstanceId);

        awaitOnline(SECOND_COMMIT);

        assertThat(getUsedActionNames()).containsExactly(List.of("deleteMessage"));
    }

    @Test
    void testAConfirmedTableNamesTheNeedsOfBothLiveVersions() {
        long dataTableId = 71L;

        stubTable(
            dataTableId, "requests", new ColumnSpec("requester", ColumnType.STRING),
            new ColumnSpec("title", ColumnType.STRING));

        appId = createStandaloneApp("Portal");

        int openVersion = publishRequestsVersion(FIRST_COMMIT, null);

        projectDeploymentId = deploy(openVersion, Environment.PRODUCTION);
        appInstanceId = getAppInstance(appId, projectDeploymentId).getId();

        appInstanceFacade.updateAppInstance(appInstanceId, AppHostingTarget.VERCEL, null);
        appInstanceService.updateDeploymentSettings(appInstanceId, createDeploymentConnection(), Map.of());
        appConfirmedNeedsFacade.confirm(
            appInstanceId, openVersion,
            new AppNeedChoices(Map.of("requests", dataTableId), Map.of(), Map.of(), Map.of()));

        recordingAppDeploymentProvider.setStartStatus(AppDeploymentStatus.READY);

        appInstanceFacade.enableAppInstance(appInstanceId, true);

        awaitOnline(FIRST_COMMIT);

        recordingAppDeploymentProvider.setStartStatus(AppDeploymentStatus.BUILDING);

        changeVersion(projectDeploymentId, publishRequestsVersion(SECOND_COMMIT, "requester"));

        awaitAsserted(() -> assertThat(getReleases()).extracting(AppDeployment::getStatus)
            .containsExactly(AppDeploymentStatus.BUILDING, AppDeploymentStatus.READY));

        ConfirmedNeedDTO ownedRow = getConfirmedRequests().stream()
            .filter(confirmedNeed -> confirmedNeed.need()
                .get("ownerColumn") != null)
            .findFirst()
            .orElseThrow();

        assertThat(toLiveOwnerColumns(ownedRow)).containsExactly("requester");

        appConfirmedNeedsFacade.withdraw(
            appInstanceId, AppNeedFillings.TABLE, ownedRow.key(), ownedRow.needHash());

        assertThat(getConfirmedRequests()).singleElement()
            .satisfies(openRow -> assertThat(toLiveOwnerColumns(openRow))
                .containsExactlyInAnyOrder(null, "requester"));
    }

    @Test
    void testASecondDeployWaitsAThirdReplacesItAndTheLastOneRuns() {
        deployApp(FIRST_COMMIT, AppHostingTarget.VERCEL);

        String firstProviderDeploymentId = awaitProviderDeploymentId();

        int secondVersion = publishVersion(SECOND_COMMIT);

        changeVersion(projectDeploymentId, secondVersion);

        int thirdVersion = publishVersion(THIRD_COMMIT);

        changeVersion(projectDeploymentId, thirdVersion);

        assertThat(getReleases())
            .extracting(AppDeployment::getGitCommitSha, AppDeployment::getStatus)
            .containsExactly(
                tuple(THIRD_COMMIT, AppDeploymentStatus.QUEUED), tuple(SECOND_COMMIT, AppDeploymentStatus.CANCELED),
                tuple(FIRST_COMMIT, AppDeploymentStatus.BUILDING));
        assertThat(recordingAppDeploymentProvider.getCommits()).containsExactly(FIRST_COMMIT);

        recordingAppDeploymentProvider.finish(firstProviderDeploymentId, AppDeploymentStatus.READY);

        appDeploymentStatusJob.pollDeployments();

        awaitSteady(() -> {
            assertThat(recordingAppDeploymentProvider.getCommits()).containsExactly(FIRST_COMMIT, THIRD_COMMIT);
            assertThat(getReleases())
                .extracting(AppDeployment::getGitCommitSha, AppDeployment::getStatus)
                .containsExactly(
                    tuple(THIRD_COMMIT, AppDeploymentStatus.BUILDING),
                    tuple(SECOND_COMMIT, AppDeploymentStatus.CANCELED), tuple(FIRST_COMMIT, AppDeploymentStatus.READY));
        });
    }

    @Test
    void testRetryReleasesTheVersionTheDeploymentIsOnNow() {
        recordingAppDeploymentProvider.setFailure(new IllegalStateException("Vercel is down"));

        deployApp(FIRST_COMMIT, AppHostingTarget.VERCEL);

        assertThat(awaitTerminal().getStatus()).isEqualTo(AppDeploymentStatus.FAILED);

        int secondVersion = publishVersion(SECOND_COMMIT);

        changeVersion(projectDeploymentId, secondVersion);

        Awaitility.await()
            .atMost(Duration.ofSeconds(10))
            .untilAsserted(() -> assertThat(getReleases()).extracting(AppDeployment::getStatus)
                .containsExactly(AppDeploymentStatus.FAILED, AppDeploymentStatus.FAILED));

        recordingAppDeploymentProvider.setFailure(null);
        recordingAppDeploymentProvider.setStartStatus(AppDeploymentStatus.READY);

        AppDeploymentDTO retried = appDeploymentFacade.retry(appInstanceId);

        assertThat(retried.appVersion()
            .projectVersion()).isEqualTo(secondVersion);

        awaitOnline(SECOND_COMMIT);

        assertThat(recordingAppDeploymentProvider.getCommits())
            .containsExactly(FIRST_COMMIT, SECOND_COMMIT, SECOND_COMMIT);
    }

    @Test
    void testRetryRefusesASwitchedOffApp() {
        recordingAppDeploymentProvider.setStartStatus(AppDeploymentStatus.READY);

        deployApp(FIRST_COMMIT, AppHostingTarget.VERCEL);
        awaitOnline(FIRST_COMMIT);

        appInstanceFacade.enableAppInstance(appInstanceId, false);

        AppAuthorizationFixture.assertErrorType(
            () -> appDeploymentFacade.retry(appInstanceId), AppErrorType.APP_DISABLED);

        assertThat(getReleases()).hasSize(1);
    }

    @Test
    void testRetryRefusesADormantApp() {
        recordingAppDeploymentProvider.setStartStatus(AppDeploymentStatus.READY);

        deployApp(FIRST_COMMIT, AppHostingTarget.VERCEL);
        awaitOnline(FIRST_COMMIT);

        appFacade.deleteApp(appId);

        changeVersion(projectDeploymentId, publishProject());

        assertThat(getAppInstance(appId, projectDeploymentId).isInVersion()).isFalse();

        AppAuthorizationFixture.assertErrorType(
            () -> appDeploymentFacade.retry(appInstanceId), AppErrorType.APP_VERSION_NOT_FOUND);

        assertThat(getReleases()).hasSize(1);
    }

    @Test
    void testSwitchingAnAppOnQueuesAReleaseOnlyWhenItsCommitIsNotOnline() {
        recordingAppDeploymentProvider.setStartStatus(AppDeploymentStatus.READY);

        deployApp(FIRST_COMMIT, AppHostingTarget.VERCEL);
        awaitOnline(FIRST_COMMIT);

        appInstanceFacade.enableAppInstance(appInstanceId, false);
        appInstanceFacade.enableAppInstance(appInstanceId, true);

        assertThat(getReleases()).hasSize(1);

        int secondVersion = publishVersion(SECOND_COMMIT);

        appInstanceFacade.enableAppInstance(appInstanceId, false);

        changeVersion(projectDeploymentId, secondVersion);

        assertThat(getReleases()).hasSize(1);

        appInstanceFacade.enableAppInstance(appInstanceId, true);

        awaitOnline(SECOND_COMMIT);

        assertThat(recordingAppDeploymentProvider.getCommits()).containsExactly(FIRST_COMMIT, SECOND_COMMIT);
    }

    @Test
    void testGoingBackReleasesTheOlderCommit() {
        recordingAppDeploymentProvider.setStartStatus(AppDeploymentStatus.READY);

        deployApp(FIRST_COMMIT, AppHostingTarget.VERCEL);
        awaitOnline(FIRST_COMMIT);

        int secondVersion = publishVersion(SECOND_COMMIT);

        changeVersion(projectDeploymentId, secondVersion);
        awaitOnline(SECOND_COMMIT);

        changeVersion(projectDeploymentId, 1);

        AppDeployment online = awaitOnline(FIRST_COMMIT);

        assertThat(online.getAppVersionId()).isEqualTo(
            getAppVersion(appId, 1).getId());
        assertThat(recordingAppDeploymentProvider.getCommits())
            .containsExactly(FIRST_COMMIT, SECOND_COMMIT, FIRST_COMMIT);
    }

    @Test
    void testVercelGetsTheRefAndTheCommitOfTheVersion() {
        deployApp(FIRST_COMMIT, AppHostingTarget.VERCEL);

        awaitProviderDeploymentId();

        assertThat(recordingAppDeploymentProvider.getRequests()).singleElement()
            .satisfies(request -> {
                assertThat(request.gitRef()).isEqualTo("main");
                assertThat(request.gitCommitSha()).isEqualTo(FIRST_COMMIT);
                assertThat(request.environment()).isEqualTo(Environment.PRODUCTION);
            });
    }

    @Test
    void testRecordingAnotherCommitThanTheVersionsKeepsTheAppRunningAndMarksTheDifference() {
        deployApp(FIRST_COMMIT, null);

        assertThat(getReleases()).isEmpty();

        AppDeploymentDTO recorded = appDeploymentFacade.recordDeployment(
            appInstanceId, SECOND_COMMIT, "https://chat.example.com");

        assertThat(recorded.status()).isEqualTo(AppDeploymentStatus.READY);
        assertThat(recorded.current()).isTrue();
        assertThat(recorded.gitCommitSha()).isEqualTo(SECOND_COMMIT);
        assertThat(recorded.appVersion()
            .gitCommitSha()).isEqualTo(FIRST_COMMIT);

        AppInstance appInstance = getAppInstance(appId, projectDeploymentId);

        assertThat(appInstance.isEnabled()).isTrue();
        assertThat(appInstance.getCurrentAppDeploymentId()).isEqualTo(recorded.id());
    }

    private void assertNothingBlocksTheVersion(int projectVersion) {
        long appVersionId = getAppVersion(appId, projectVersion).getId();

        assertThatCode(() -> appDeploymentService.checkNoDeploymentInProgress(appInstanceId))
            .doesNotThrowAnyException();
        assertThat(appDeploymentService.getUsedAppVersionIds(List.of(appVersionId))).doesNotContain(appVersionId);
    }

    private static void awaitAsserted(ThrowingRunnable assertion) {
        Awaitility.await()
            .atMost(Duration.ofSeconds(10))
            .untilAsserted(assertion);
    }

    private static void awaitSteady(ThrowingRunnable assertion) {
        Awaitility.await()
            .during(Duration.ofSeconds(1))
            .atMost(Duration.ofSeconds(11))
            .untilAsserted(assertion);
    }

    private AppDeployment awaitOnline(String gitCommitSha) {
        return Awaitility.await()
            .atMost(Duration.ofSeconds(10))
            .until(() -> fetchOnline().orElse(null),
                online -> online != null && Objects.equals(online.getGitCommitSha(), gitCommitSha));
    }

    private String awaitProviderDeploymentId() {
        return Awaitility.await()
            .atMost(Duration.ofSeconds(10))
            .until(() -> getReleases().getFirst()
                .getProviderDeploymentId(), Objects::nonNull);
    }

    private AppDeployment awaitTerminal() {
        return Awaitility.await()
            .atMost(Duration.ofSeconds(10))
            .until(() -> getReleases().getFirst(), release -> release.getStatus()
                .isTerminal());
    }

    private long createDeploymentConnection() {
        Connection connection = connectionService.create(
            null, RecordingAppDeploymentProvider.COMPONENT_NAME, 1, Environment.PRODUCTION.ordinal(),
            "vercel-" + UUID.randomUUID(), Map.of(), PlatformType.AUTOMATION);

        workspaceConnectionService.create(connection.getId(), workspaceId);

        return connection.getId();
    }

    private AppDeployment createWaitingRelease(long appVersionId, String gitCommitSha) {
        AppDeployment appDeployment = new AppDeployment();

        appDeployment.setAppInstanceId(appInstanceId);
        appDeployment.setAppVersionId(appVersionId);
        appDeployment.setGitCommitSha(gitCommitSha);
        appDeployment.setProvider(AppDeploymentProviderType.VERCEL);
        appDeployment.setStatus(AppDeploymentStatus.QUEUED);

        return appDeploymentService.create(appDeployment);
    }

    private void deployApp(@Nullable String gitCommitSha, @Nullable AppHostingTarget hostingTarget) {
        appId = createStandaloneApp("Chat");

        appDraftFacade.updateNeeds(appId, chatNeeds("sendMessage"));

        if (gitCommitSha != null) {
            appDraftFacade.setCommit(appId, "main", gitCommitSha);
        }

        publishProject();

        projectDeploymentId = deploy(1, Environment.PRODUCTION);
        appInstanceId = getAppInstance(appId, projectDeploymentId).getId();

        if (hostingTarget != null) {
            appInstanceFacade.updateAppInstance(appInstanceId, hostingTarget, null);
            appInstanceService.updateDeploymentSettings(appInstanceId, createDeploymentConnection(), Map.of());
        }

        confirmAndSwitchOn(appInstanceId, 1, createConnection(Environment.PRODUCTION));
    }

    private java.util.Optional<AppDeployment> fetchOnline() {
        Long currentAppDeploymentId = getAppInstance(appId, projectDeploymentId).getCurrentAppDeploymentId();

        if (currentAppDeploymentId == null) {
            return java.util.Optional.empty();
        }

        return java.util.Optional.of(appDeploymentService.getAppDeployment(currentAppDeploymentId));
    }

    private List<ConfirmedNeedDTO> getConfirmedRequests() {
        ConfirmedNeedsDTO confirmedNeeds = appConfirmedNeedsFacade.getConfirmedNeeds(appInstanceId);

        return confirmedNeeds.needs();
    }

    private List<AppDeployment> getReleases() {
        return appDeploymentService.getAppDeployments(appInstanceId, 50);
    }

    private long getConnectionId() {
        ConfirmedNeedsDTO confirmedNeeds = appConfirmedNeedsFacade.getConfirmedNeeds(appInstanceId);

        return Objects.requireNonNull(
            confirmedNeeds.needs()
                .getFirst()
                .fillingId());
    }

    private List<String> getReachedActionNames() {
        jdbcTemplate.update("UPDATE project_deployment SET enabled = true WHERE id = ?", projectDeploymentId);

        AppReach appReach = appReachResolver.getReach(getAppInstance(appId, projectDeploymentId));

        jdbcTemplate.update("UPDATE project_deployment SET enabled = false WHERE id = ?", projectDeploymentId);

        return appReach.getConnections()
            .stream()
            .map(ConnectionReach::need)
            .map(ConnectionNeed::actionNames)
            .flatMap(List::stream)
            .sorted()
            .toList();
    }

    private List<Object> getUsedActionNames() {
        ConfirmedNeedsDTO confirmedNeeds = appConfirmedNeedsFacade.getConfirmedNeeds(appInstanceId);

        return confirmedNeeds.needs()
            .stream()
            .filter(ConfirmedNeedDTO::usedByLiveVersion)
            .<Object>map(confirmedNeed -> confirmedNeed.need()
                .get("actionNames"))
            .toList();
    }

    private int publishVersion(String gitCommitSha, String... actionNames) {
        appDraftFacade.updateNeeds(appId, chatNeeds(actionNames));

        return publishVersion(gitCommitSha);
    }

    private int publishRequestsVersion(String gitCommitSha, @Nullable String ownerColumn) {
        TableNeed requestsNeed = new TableNeed(
            "requests", Map.of("requester", ColumnType.STRING, "title", ColumnType.STRING),
            Set.of(AppDataTableOperation.READ), ownerColumn, List.of(), Map.of());

        appDraftFacade.updateNeeds(
            appId, new AppNeeds(Map.of(), Map.of("requests", requestsNeed), Map.of(), Map.of()));

        return publishVersion(gitCommitSha);
    }

    private int publishVersion(String gitCommitSha) {
        appDraftFacade.setCommit(appId, "main", gitCommitSha);

        return publishProject();
    }
}

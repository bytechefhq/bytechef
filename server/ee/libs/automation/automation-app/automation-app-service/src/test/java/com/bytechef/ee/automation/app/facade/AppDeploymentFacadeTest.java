/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.app.audit.AppAuditDataAssertions;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.deployment.AppDeploymentProvider;
import com.bytechef.ee.automation.app.deployment.AppDeploymentSynchronizer;
import com.bytechef.ee.automation.app.deployment.AppDeploymentSynchronizerImpl;
import com.bytechef.ee.automation.app.deployment.AppReleaseQueue;
import com.bytechef.ee.automation.app.deployment.ProviderDeployment;
import com.bytechef.ee.automation.app.deployment.ProviderDeploymentRef;
import com.bytechef.ee.automation.app.deployment.ProviderDeploymentRequest;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppDeploymentProviderType;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.AppDeploymentDTO;
import com.bytechef.ee.automation.app.dto.AppVersionDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.security.AppProjectAccess;
import com.bytechef.ee.automation.app.service.AppConnectionService;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.lang.reflect.Method;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
class AppDeploymentFacadeTest {

    private static final long APP_ID = 1L;
    private static final long APP_INSTANCE_ID = 11L;
    private static final long APP_VERSION_ID = 21L;
    private static final long APP_DEPLOYMENT_ID = 31L;
    private static final String COMMIT = "a".repeat(40);
    private static final long DEPLOYMENT_CONNECTION_ID = 41L;
    private static final long EARLIER_APP_VERSION_ID = 20L;
    private static final String OTHER_COMMIT = "b".repeat(40);
    private static final int PROJECT_VERSION = 3;
    private static final String PROVIDER_SECRET = "provider-token-" + UUID.randomUUID();
    private static final String URL = "https://crm.example.com";
    private static final Map<String, Object> DEPLOYMENT_AUDIT_DATA = Map.of(
        "appInstanceId", APP_INSTANCE_ID, "appDeploymentId", APP_DEPLOYMENT_ID, "appVersionId", APP_VERSION_ID,
        "provider", "VERCEL");

    @Mock
    private AppAuditPublisher appAuditPublisher;

    @Mock
    private AppConnectionService appConnectionService;

    @Mock
    private AppDeploymentService appDeploymentService;

    @Mock
    private AppInstanceService appInstanceService;

    @Mock
    private AppInstanceViewability appInstanceViewability;

    @Mock
    private AppMovedLinks appMovedLinks;

    @Mock
    private AppProjectAccess appProjectAccess;

    @Mock
    private AppReleaseQueue appReleaseQueue;

    @Mock
    private AppService appService;

    @Mock
    private AppVersionService appVersionService;

    private AppDeploymentFacade appDeploymentFacade;

    private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
    private final FakeAppDeploymentProvider fakeAppDeploymentProvider = new FakeAppDeploymentProvider(
        AppHostingTarget.VERCEL);

    private final FakeAppDeploymentProvider fakeSelfHostedAppDeploymentProvider = new FakeAppDeploymentProvider(
        AppHostingTarget.SELF_HOSTED);

    @BeforeEach
    void beforeEach() {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

        beanFactory.addBean("fakeAppDeploymentProvider", fakeAppDeploymentProvider);
        beanFactory.addBean("fakeSelfHostedAppDeploymentProvider", fakeSelfHostedAppDeploymentProvider);

        AppDeploymentSynchronizer appDeploymentSynchronizer = new AppDeploymentSynchronizerImpl(
            appAuditPublisher, beanFactory.getBeanProvider(AppDeploymentProvider.class), appDeploymentService,
            appConnectionService, appInstanceService, appVersionService, meterRegistryProvider(meterRegistry));

        lenient().when(appConnectionService.isConnectionOfComponent(DEPLOYMENT_CONNECTION_ID, "vercel"))
            .thenReturn(true);
        lenient().when(appConnectionService.isConnectionOfComponent(DEPLOYMENT_CONNECTION_ID, "httpClient"))
            .thenReturn(true);

        lenient().when(appService.getApp(APP_ID))
            .thenReturn(newApp(AppKind.STANDALONE));

        appDeploymentFacade = new AppDeploymentFacadeImpl(
            appDeploymentService, appDeploymentSynchronizer, appInstanceService, appInstanceViewability,
            appMovedLinks, appProjectAccess, appReleaseQueue, appService, appVersionService);
    }

    @AfterEach
    void afterEach() {
        AppAuditDataAssertions.assertNoSecrets(appAuditPublisher, PROVIDER_SECRET, "prj_1");
    }

    @Test
    void testRecordDeploymentOfAByteChefInstanceIsRefused() {
        stubDeployableInstance(AppHostingTarget.BYTECHEF, null);

        assertByteChefHostingNotAllowed(
            () -> appDeploymentFacade.recordDeployment(APP_INSTANCE_ID, COMMIT, URL));

        verify(appDeploymentService, never()).create(any());
        verify(appVersionService, never()).create(any());
    }

    @Test
    void testGuardsAreTheBriefsGuards() throws NoSuchMethodException {
        assertThat(guardOf("getCurrentDeployment", long.class))
            .isEqualTo("@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and " +
                "hasPermission(#appInstanceId, 'AppInstance', 'APP_VIEW')");
        assertThat(guardOf("getDeployments", long.class, int.class))
            .isEqualTo("@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and " +
                "hasPermission(#appInstanceId, 'AppInstance', 'APP_VIEW')");
        assertThat(guardOf("recordDeployment", long.class, String.class, String.class))
            .isEqualTo("@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and " +
                "hasPermission(#appInstanceId, 'AppInstance', 'APP_DEPLOY')");
        assertThat(guardOf("retry", long.class))
            .isEqualTo("@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and " +
                "hasPermission(#appInstanceId, 'AppInstance', 'APP_DEPLOY')");
        assertThat(guardOf("cancel", long.class, long.class))
            .isEqualTo("@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and " +
                "hasPermission(#appInstanceId, 'AppInstance', 'APP_DEPLOY')");
        assertThat(guardOf("getDeployment", long.class, long.class))
            .isEqualTo("@appProjectAccess.checkAppInstanceAccess(#appInstanceId) and " +
                "hasPermission(#appInstanceId, 'AppInstance', 'APP_VIEW')");
        assertThat(guardOf("isDeploymentProviderAvailable", AppHostingTarget.class))
            .isEqualTo("isAuthenticated()");
    }

    @Test
    void testProviderCallsRunOutsideATransaction() throws NoSuchMethodException {
        Method method = AppDeploymentFacadeImpl.class.getMethod("cancel", long.class, long.class);

        Transactional transactional = Objects.requireNonNull(method.getAnnotation(Transactional.class));

        assertThat(transactional.propagation()).isEqualTo(Propagation.NOT_SUPPORTED);
    }

    @Test
    void testProviderCancelOfTheSynchronizerRunsOutsideATransaction() throws NoSuchMethodException {
        Method method = AppDeploymentSynchronizerImpl.class.getMethod(
            "cancelAtProvider", AppDeployment.class, String.class);

        Transactional transactional = Objects.requireNonNull(method.getAnnotation(Transactional.class));

        assertThat(transactional.propagation()).isEqualTo(Propagation.NOT_SUPPORTED);
    }

    @Test
    void testRecordStillWorksOnASelfHostedInstance() {
        AppInstance appInstance = stubInstance(true);

        appInstance.setHostingTarget(AppHostingTarget.SELF_HOSTED);

        stubDeploymentVersion(COMMIT);
        stubDeploymentCreate();

        AppDeploymentDTO appDeploymentDTO = appDeploymentFacade.recordDeployment(APP_INSTANCE_ID, COMMIT, URL);

        assertThat(appDeploymentDTO.status()).isEqualTo(AppDeploymentStatus.READY);
        assertThat(appDeploymentDTO.provider()).isEqualTo(AppDeploymentProviderType.EXTERNAL);
        assertThat(fakeSelfHostedAppDeploymentProvider.cancelAttempts).isZero();
    }

    @Test
    void testCancelWithAConnectionOfAnotherComponentCancelsLocallyWithoutTheProvider() {
        stubDeployableInstance(AppHostingTarget.VERCEL, DEPLOYMENT_CONNECTION_ID);
        stubVersion(APP_VERSION_ID, "release/1.2", "abc123");

        Map<Long, AppDeployment> appDeployments = stubDeploymentStore();

        appDeployments.put(APP_DEPLOYMENT_ID, buildingDeployment());

        when(appConnectionService.isConnectionOfComponent(DEPLOYMENT_CONNECTION_ID, "vercel")).thenReturn(false);

        AppDeploymentDTO appDeploymentDTO = appDeploymentFacade.cancel(APP_INSTANCE_ID, APP_DEPLOYMENT_ID);

        assertThat(fakeAppDeploymentProvider.canceledRefs).isEmpty();
        assertThat(appDeploymentDTO.status()).isEqualTo(AppDeploymentStatus.CANCELED);
        assertThat(appDeployments.get(APP_DEPLOYMENT_ID)
            .getStatus()).isEqualTo(AppDeploymentStatus.CANCELED);

        verify(appAuditPublisher).publish(AppAuditEvent.APP_DEPLOYMENT_CANCELED, APP_ID, DEPLOYMENT_AUDIT_DATA);
    }

    @Test
    void testCancelWithoutADeploymentConnectionCancelsLocallyWithoutTheProvider() {
        stubDeployableInstance(AppHostingTarget.VERCEL, null);
        stubVersion(APP_VERSION_ID, "release/1.2", "abc123");

        Map<Long, AppDeployment> appDeployments = stubDeploymentStore();

        appDeployments.put(APP_DEPLOYMENT_ID, buildingDeployment());

        AppDeploymentDTO appDeploymentDTO = appDeploymentFacade.cancel(APP_INSTANCE_ID, APP_DEPLOYMENT_ID);

        assertThat(fakeAppDeploymentProvider.canceledRefs).isEmpty();
        assertThat(appDeploymentDTO.status()).isEqualTo(AppDeploymentStatus.CANCELED);
        assertThat(appDeployments.get(APP_DEPLOYMENT_ID)
            .getStatus()).isEqualTo(AppDeploymentStatus.CANCELED);

        verify(appAuditPublisher).publish(AppAuditEvent.APP_DEPLOYMENT_CANCELED, APP_ID, DEPLOYMENT_AUDIT_DATA);
    }

    @Test
    void testCancelWhenTheProviderIsNotInstalledCancelsLocallyWithoutTheProvider() {
        stubDeployableInstance(AppHostingTarget.VERCEL, DEPLOYMENT_CONNECTION_ID);
        stubVersion(APP_VERSION_ID, "release/1.2", "abc123");

        Map<Long, AppDeployment> appDeployments = stubDeploymentStore();

        appDeployments.put(APP_DEPLOYMENT_ID, buildingDeployment());

        AppDeploymentSynchronizer appDeploymentSynchronizerWithoutProviders = new AppDeploymentSynchronizerImpl(
            appAuditPublisher, new StaticListableBeanFactory().getBeanProvider(AppDeploymentProvider.class),
            appDeploymentService, appConnectionService, appInstanceService, appVersionService,
            meterRegistryProvider(meterRegistry));

        AppDeploymentFacade appDeploymentFacadeWithoutProviders = new AppDeploymentFacadeImpl(
            appDeploymentService, appDeploymentSynchronizerWithoutProviders, appInstanceService,
            appInstanceViewability, appMovedLinks, appProjectAccess, appReleaseQueue, appService, appVersionService);

        AppDeploymentDTO appDeploymentDTO = appDeploymentFacadeWithoutProviders.cancel(
            APP_INSTANCE_ID, APP_DEPLOYMENT_ID);

        assertThat(fakeAppDeploymentProvider.canceledRefs).isEmpty();
        assertThat(appDeploymentDTO.status()).isEqualTo(AppDeploymentStatus.CANCELED);
        assertThat(appDeployments.get(APP_DEPLOYMENT_ID)
            .getStatus()).isEqualTo(AppDeploymentStatus.CANCELED);

        verify(appAuditPublisher).publish(AppAuditEvent.APP_DEPLOYMENT_CANCELED, APP_ID, DEPLOYMENT_AUDIT_DATA);
    }

    @Test
    void testGetDeploymentReturnsTheInstancesDeploymentMarkedCurrentWhenItIsThePointer() {
        AppInstance appInstance = stubInstance(true);

        appInstance.setCurrentAppDeploymentId(APP_DEPLOYMENT_ID);

        stubVersion(APP_VERSION_ID, "release/1.2", "abc123");

        when(appDeploymentService.getAppDeployment(APP_DEPLOYMENT_ID)).thenReturn(buildingDeployment());

        AppDeploymentDTO appDeploymentDTO = appDeploymentFacade.getDeployment(APP_INSTANCE_ID, APP_DEPLOYMENT_ID);

        assertThat(appDeploymentDTO.id()).isEqualTo(APP_DEPLOYMENT_ID);
        assertThat(appDeploymentDTO.status()).isEqualTo(AppDeploymentStatus.BUILDING);
        assertThat(appDeploymentDTO.appVersion()
            .projectVersion()).isEqualTo(PROJECT_VERSION);
        assertThat(appDeploymentDTO.current()).isTrue();
    }

    @Test
    void testGetDeploymentOfAnotherInstanceIsNotFound() {
        stubInstance(true);

        AppDeployment foreignAppDeployment = buildingDeployment();

        foreignAppDeployment.setAppInstanceId(APP_INSTANCE_ID + 1);

        when(appDeploymentService.getAppDeployment(APP_DEPLOYMENT_ID)).thenReturn(foreignAppDeployment);

        assertThatThrownBy(() -> appDeploymentFacade.getDeployment(APP_INSTANCE_ID, APP_DEPLOYMENT_ID))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AppErrorType.APP_DEPLOYMENT_NOT_FOUND.getErrorKey()));

        verify(appVersionService, never()).getAppVersion(anyLong());
    }

    @Test
    void testDeploymentProviderIsAvailableOnlyForAHostingTargetWithAProvider() {
        assertThat(appDeploymentFacade.isDeploymentProviderAvailable(AppHostingTarget.VERCEL)).isTrue();
        assertThat(appDeploymentFacade.isDeploymentProviderAvailable(AppHostingTarget.SELF_HOSTED)).isTrue();

        AppDeploymentSynchronizer appDeploymentSynchronizer = new AppDeploymentSynchronizerImpl(
            appAuditPublisher, new StaticListableBeanFactory().getBeanProvider(AppDeploymentProvider.class),
            appDeploymentService, appConnectionService, appInstanceService, appVersionService,
            meterRegistryProvider(meterRegistry));

        AppDeploymentFacade appDeploymentFacadeWithoutProviders = new AppDeploymentFacadeImpl(
            appDeploymentService, appDeploymentSynchronizer, appInstanceService, appInstanceViewability,
            appMovedLinks, appProjectAccess, appReleaseQueue, appService, appVersionService);

        assertThat(appDeploymentFacadeWithoutProviders.isDeploymentProviderAvailable(AppHostingTarget.VERCEL))
            .isFalse();
    }

    @Test
    void testCancelWhoseRowGainedAProviderIdTellsTheProvider() {
        stubDeployableInstance(AppHostingTarget.VERCEL, DEPLOYMENT_CONNECTION_ID);
        stubVersion(APP_VERSION_ID, "release/1.2", "abc123");

        Map<Long, AppDeployment> appDeployments = stubDeploymentStore();

        AppDeployment storedAppDeployment = buildingDeployment();

        appDeployments.put(APP_DEPLOYMENT_ID, storedAppDeployment);

        AppDeployment queuedSnapshot = buildingDeployment();

        queuedSnapshot.setProviderDeploymentId(null);
        queuedSnapshot.setStatus(AppDeploymentStatus.QUEUED);

        List<AppDeployment> answers = new ArrayList<>(List.of(queuedSnapshot));

        when(appDeploymentService.getAppDeployment(APP_DEPLOYMENT_ID)).thenAnswer(
            invocation -> answers.isEmpty() ? storedAppDeployment : answers.removeFirst());

        AppDeploymentDTO appDeploymentDTO = appDeploymentFacade.cancel(APP_INSTANCE_ID, APP_DEPLOYMENT_ID);

        assertThat(fakeAppDeploymentProvider.canceledRefs)
            .extracting(ProviderDeploymentRef::providerDeploymentId)
            .containsExactly("dpl_1");
        assertThat(appDeploymentDTO.status()).isEqualTo(AppDeploymentStatus.CANCELED);
        assertThat(storedAppDeployment.getStatus()).isEqualTo(AppDeploymentStatus.CANCELED);

        verify(appAuditPublisher).publish(AppAuditEvent.APP_DEPLOYMENT_CANCELED, APP_ID, DEPLOYMENT_AUDIT_DATA);
    }

    @Test
    void testCancelDecidesOnTheRowItWritesInOneServiceCall() {
        stubDeployableInstance(AppHostingTarget.VERCEL, DEPLOYMENT_CONNECTION_ID);
        stubVersion(APP_VERSION_ID, "release/1.2", "abc123");

        Map<Long, AppDeployment> appDeployments = stubDeploymentStore();

        appDeployments.put(APP_DEPLOYMENT_ID, buildingDeployment());

        appDeploymentFacade.cancel(APP_INSTANCE_ID, APP_DEPLOYMENT_ID);

        verify(appDeploymentService).cancel(APP_DEPLOYMENT_ID, "dpl_1");
        verify(appDeploymentService, never()).updateStatus(
            anyLong(), eq(AppDeploymentStatus.CANCELED), any(), any());
        verify(appDeploymentService, never()).updateStatus(
            anyLong(), any(), eq(AppDeploymentStatus.CANCELED), any(), any());
    }

    @Test
    void testCancelOfAQueuedRowWithoutAProviderIdDoesNotCallTheProvider() {
        stubDeployableInstance(AppHostingTarget.VERCEL, DEPLOYMENT_CONNECTION_ID);
        stubVersion(APP_VERSION_ID, "release/1.2", "abc123");

        Map<Long, AppDeployment> appDeployments = stubDeploymentStore();

        AppDeployment queuedAppDeployment = buildingDeployment();

        queuedAppDeployment.setProviderDeploymentId(null);
        queuedAppDeployment.setStatus(AppDeploymentStatus.QUEUED);

        appDeployments.put(APP_DEPLOYMENT_ID, queuedAppDeployment);

        AppDeploymentDTO appDeploymentDTO = appDeploymentFacade.cancel(APP_INSTANCE_ID, APP_DEPLOYMENT_ID);

        assertThat(appDeploymentDTO.status()).isEqualTo(AppDeploymentStatus.CANCELED);
        assertThat(fakeAppDeploymentProvider.cancelAttempts).isZero();
    }

    @Test
    void testCancelAsksTheProviderAndMarksTheDeploymentCanceled() {
        stubDeployableInstance(AppHostingTarget.VERCEL, DEPLOYMENT_CONNECTION_ID);
        stubVersion(APP_VERSION_ID, "release/1.2", "abc123");

        Map<Long, AppDeployment> appDeployments = stubDeploymentStore();

        appDeployments.put(APP_DEPLOYMENT_ID, buildingDeployment());

        AppDeploymentDTO appDeploymentDTO = appDeploymentFacade.cancel(APP_INSTANCE_ID, APP_DEPLOYMENT_ID);

        assertThat(fakeAppDeploymentProvider.canceledRefs)
            .singleElement()
            .satisfies(ref -> {
                assertThat(ref.providerDeploymentId()).isEqualTo("dpl_1");
                assertThat(ref.connectionId()).isEqualTo(DEPLOYMENT_CONNECTION_ID);
            });
        assertThat(appDeploymentDTO.status()).isEqualTo(AppDeploymentStatus.CANCELED);
        assertThat(appDeployments.get(APP_DEPLOYMENT_ID)
            .getStatus()).isEqualTo(AppDeploymentStatus.CANCELED);

        verify(appAuditPublisher).publish(AppAuditEvent.APP_DEPLOYMENT_CANCELED, APP_ID, DEPLOYMENT_AUDIT_DATA);
    }

    @ParameterizedTest
    @EnumSource(value = AppDeploymentStatus.class, names = {
        "READY", "FAILED", "CANCELED"
    })
    void testCancelOfATerminalDeploymentIsRefusedAndNeverWritten(AppDeploymentStatus terminalStatus) {
        AppDeployment terminalAppDeployment = buildingDeployment();

        terminalAppDeployment.setStatus(terminalStatus);

        when(appDeploymentService.getAppDeployment(APP_DEPLOYMENT_ID)).thenReturn(terminalAppDeployment);

        assertThatThrownBy(() -> appDeploymentFacade.cancel(APP_INSTANCE_ID, APP_DEPLOYMENT_ID))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AppErrorType.APP_DEPLOYMENT_TERMINAL.getErrorKey()));

        assertThat(fakeAppDeploymentProvider.canceledRefs).isEmpty();

        verify(appDeploymentService, never()).updateStatus(anyLong(), any(), any(), any());
        verify(appDeploymentService, never()).updateStatus(anyLong(), any(), any(), any(), any());
    }

    @Test
    void testCancelOfADeploymentOfAnotherInstanceIsNotFound() {
        AppDeployment foreignAppDeployment = buildingDeployment();

        foreignAppDeployment.setAppInstanceId(APP_INSTANCE_ID + 1);

        when(appDeploymentService.getAppDeployment(APP_DEPLOYMENT_ID)).thenReturn(foreignAppDeployment);

        assertThatThrownBy(() -> appDeploymentFacade.cancel(APP_INSTANCE_ID, APP_DEPLOYMENT_ID))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AppErrorType.APP_DEPLOYMENT_NOT_FOUND.getErrorKey()));

        assertThat(fakeAppDeploymentProvider.canceledRefs).isEmpty();
    }

    @Test
    void testCancelKeepsTheDeploymentWhenTheProviderFails() {
        stubDeployableInstance(AppHostingTarget.VERCEL, DEPLOYMENT_CONNECTION_ID);

        when(appDeploymentService.getAppDeployment(APP_DEPLOYMENT_ID)).thenReturn(buildingDeployment());

        fakeAppDeploymentProvider.cancelFailure = new IllegalStateException("Bearer " + PROVIDER_SECRET);

        assertThatThrownBy(() -> appDeploymentFacade.cancel(APP_INSTANCE_ID, APP_DEPLOYMENT_ID))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> {
                    assertThat(exception.getErrorKey())
                        .isEqualTo(AppErrorType.APP_DEPLOYMENT_PROVIDER_FAILED.getErrorKey());
                    assertThat(exception.getMessage()).doesNotContain(PROVIDER_SECRET);
                });

        verify(appDeploymentService, never()).updateStatus(anyLong(), any(), any(), any());
        verify(appDeploymentService, never()).updateStatus(anyLong(), any(), any(), any(), any());
    }

    @Test
    void testEveryFacadeMethodIsGuarded() throws NoSuchMethodException {
        for (Method method : AppDeploymentFacade.class.getMethods()) {
            Method implementation = AppDeploymentFacadeImpl.class.getMethod(
                method.getName(), method.getParameterTypes());

            assertThat(implementation.getAnnotation(PreAuthorize.class))
                .as(method.getName())
                .isNotNull();
        }
    }

    @Test
    void testRecordDeploymentRunsInOneWritableTransaction() throws NoSuchMethodException {
        Method method = AppDeploymentFacadeImpl.class.getMethod(
            "recordDeployment", long.class, String.class, String.class);

        Transactional methodTransactional = method.getAnnotation(Transactional.class);
        Transactional classTransactional = AppDeploymentFacadeImpl.class.getAnnotation(Transactional.class);

        assertThat(methodTransactional).isNull();
        assertThat(classTransactional).isNotNull();
        assertThat(classTransactional.readOnly()).isFalse();
    }

    @Test
    void testRecordTakesTheSameCommitInAnotherCase() {
        stubInstance(true);
        stubDeploymentVersion(COMMIT);
        stubDeploymentCreate();

        AppDeploymentDTO appDeploymentDTO = appDeploymentFacade.recordDeployment(
            APP_INSTANCE_ID, COMMIT.toUpperCase(Locale.ROOT), URL);

        assertThat(appDeploymentDTO.gitCommitSha()).isEqualTo(COMMIT);

        verify(appVersionService, never()).create(any());
        verify(appDeploymentService).create(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", " ", "\n", "abc123", "not a commit at all, but forty characters"
    })
    void testRecordRefusesACommitThatIsNotAFullHash(String gitCommitSha) {
        assertErrorType(
            () -> appDeploymentFacade.recordDeployment(APP_INSTANCE_ID, gitCommitSha, URL),
            AppErrorType.APP_COMMIT_INVALID);

        verifyNoInteractions(appDeploymentService, appInstanceService);
    }

    @Test
    void testRecordWhenTheDeploymentsVersionHasNoSuchAppIsNotFound() {
        stubInstance(true);

        when(appVersionService.fetchAppVersion(APP_ID, PROJECT_VERSION)).thenReturn(Optional.empty());

        assertErrorType(
            () -> appDeploymentFacade.recordDeployment(APP_INSTANCE_ID, COMMIT, URL),
            AppErrorType.APP_VERSION_NOT_FOUND);

        verify(appDeploymentService, never()).create(any());
    }

    @Test
    void testRecordLocksTheAppBeforeItReadsTheVersion() {
        stubInstance(true);
        stubDeploymentVersion(COMMIT);
        stubDeploymentCreate();

        appDeploymentFacade.recordDeployment(APP_INSTANCE_ID, COMMIT, URL);

        InOrder lockOrder = inOrder(appService, appVersionService);

        lockOrder.verify(appService)
            .lockApp(APP_ID);
        lockOrder.verify(appVersionService)
            .fetchAppVersion(APP_ID, PROJECT_VERSION);
    }

    @Test
    void testRecordOfAnotherCommitThanTheVersionsKeepsTheAppRunningAndMarksTheDifference() {
        stubInstance(true);
        stubDeploymentVersion(COMMIT);
        stubDeploymentCreate();

        AppDeploymentDTO appDeploymentDTO = appDeploymentFacade.recordDeployment(APP_INSTANCE_ID, OTHER_COMMIT, URL);

        assertThat(appDeploymentDTO.status()).isEqualTo(AppDeploymentStatus.READY);
        assertThat(appDeploymentDTO.current()).isTrue();
        assertThat(appDeploymentDTO.gitCommitSha()).isEqualTo(OTHER_COMMIT);
        assertThat(appDeploymentDTO.appVersion()
            .gitCommitSha()).isEqualTo(COMMIT);

        verify(appInstanceService).updateCurrentAppDeployment(APP_INSTANCE_ID, APP_DEPLOYMENT_ID);
    }

    @Test
    void testRecordForAVersionWithoutACommitMarksTheDifference() {
        stubInstance(true);
        stubDeploymentVersion(null);
        stubDeploymentCreate();

        AppDeploymentDTO appDeploymentDTO = appDeploymentFacade.recordDeployment(APP_INSTANCE_ID, OTHER_COMMIT, URL);

        assertThat(appDeploymentDTO.gitCommitSha()).isEqualTo(OTHER_COMMIT);
        assertThat(appDeploymentDTO.appVersion()
            .gitCommitSha()).isNull();
    }

    @Test
    void testRecordSetsCurrentDeployment() {
        stubInstance(true);
        stubDeploymentVersion(COMMIT);
        stubDeploymentCreate();

        AppDeploymentDTO appDeploymentDTO = appDeploymentFacade.recordDeployment(APP_INSTANCE_ID, COMMIT, URL);

        ArgumentCaptor<AppDeployment> appDeploymentCaptor = ArgumentCaptor.forClass(AppDeployment.class);

        verify(appDeploymentService).create(appDeploymentCaptor.capture());

        AppDeployment recorded = appDeploymentCaptor.getValue();

        assertThat(recorded.getAppInstanceId()).isEqualTo(APP_INSTANCE_ID);
        assertThat(recorded.getAppVersionId()).isEqualTo(APP_VERSION_ID);
        assertThat(recorded.getGitCommitSha()).isEqualTo(COMMIT);
        assertThat(recorded.getProvider()).isEqualTo(AppDeploymentProviderType.EXTERNAL);
        assertThat(recorded.getStatus()).isEqualTo(AppDeploymentStatus.READY);
        assertThat(recorded.getUrl()).isEqualTo(URL);

        verify(appInstanceService).updateCurrentAppDeployment(APP_INSTANCE_ID, APP_DEPLOYMENT_ID);

        assertThat(appDeploymentDTO.id()).isEqualTo(APP_DEPLOYMENT_ID);
        assertThat(appDeploymentDTO.current()).isTrue();
        assertThat(appDeploymentDTO.status()).isEqualTo(AppDeploymentStatus.READY);
        assertThat(appDeploymentDTO.provider()).isEqualTo(AppDeploymentProviderType.EXTERNAL);
    }

    @Test
    void testRecordPublishesDeploymentCompleted() {
        stubInstance(true);
        stubDeploymentVersion(COMMIT);
        stubDeploymentCreate();

        appDeploymentFacade.recordDeployment(APP_INSTANCE_ID, COMMIT, URL);

        verify(appAuditPublisher).publish(
            AppAuditEvent.APP_DEPLOYMENT_COMPLETED, APP_ID,
            Map.of(
                "appInstanceId", APP_INSTANCE_ID, "appDeploymentId", APP_DEPLOYMENT_ID, "appVersionId",
                APP_VERSION_ID, "projectVersion", PROJECT_VERSION, "provider", "EXTERNAL"));
    }

    @Test
    void testRecordCountsAnExternalReadyDeploymentOnce() {
        stubInstance(true);
        stubDeploymentVersion(COMMIT);
        stubDeploymentCreate();

        appDeploymentFacade.recordDeployment(APP_INSTANCE_ID, COMMIT, URL);

        assertThat(deploymentCount("EXTERNAL", "READY")).isEqualTo(1.0);
        assertThat(totalDeploymentCount()).isEqualTo(1.0);
    }

    @Test
    void testRetryQueuesTheVersionTheDeploymentIsOnNow() {
        AppInstance appInstance = stubDeployableInstance(AppHostingTarget.VERCEL, DEPLOYMENT_CONNECTION_ID);
        AppVersion appVersion = stubDeploymentVersion(COMMIT);
        AppDeployment queued = appDeployment(APP_DEPLOYMENT_ID);

        queued.setStatus(AppDeploymentStatus.QUEUED);

        when(appReleaseQueue.queue(appInstance, appVersion)).thenReturn(queued);

        AppDeploymentDTO appDeploymentDTO = appDeploymentFacade.retry(APP_INSTANCE_ID);

        assertThat(appDeploymentDTO.status()).isEqualTo(AppDeploymentStatus.QUEUED);
        assertThat(appDeploymentDTO.appVersion()
            .projectVersion()).isEqualTo(PROJECT_VERSION);

        InOrder lockOrder = inOrder(appService, appInstanceService, appReleaseQueue);

        lockOrder.verify(appService)
            .lockApp(APP_ID);
        lockOrder.verify(appInstanceService)
            .lockAppInstance(APP_INSTANCE_ID);
        lockOrder.verify(appReleaseQueue)
            .queue(appInstance, appVersion);
    }

    @Test
    void testRetryOfAnAppWithoutADeploymentConnectionIsRefused() {
        stubDeployableInstance(AppHostingTarget.VERCEL, null);

        assertErrorType(
            () -> appDeploymentFacade.retry(APP_INSTANCE_ID), AppErrorType.APP_DEPLOYMENT_PROVIDER_UNAVAILABLE);

        verifyNoInteractions(appReleaseQueue);
    }

    @Test
    void testRetryOfAByteChefAppIsRefused() {
        stubDeployableInstance(AppHostingTarget.BYTECHEF, null);

        assertByteChefHostingNotAllowed(() -> appDeploymentFacade.retry(APP_INSTANCE_ID));

        verifyNoInteractions(appReleaseQueue);
    }

    @Test
    void testCancelCountsCanceledOnce() {
        stubDeployableInstance(AppHostingTarget.VERCEL, DEPLOYMENT_CONNECTION_ID);
        stubVersion(APP_VERSION_ID, "release/1.2", "abc123");

        Map<Long, AppDeployment> appDeployments = stubDeploymentStore();

        appDeployments.put(APP_DEPLOYMENT_ID, buildingDeployment());

        appDeploymentFacade.cancel(APP_INSTANCE_ID, APP_DEPLOYMENT_ID);

        assertThat(deploymentCount("VERCEL", "CANCELED")).isEqualTo(1.0);
        assertThat(totalDeploymentCount()).isEqualTo(1.0);
    }

    @Test
    void testRecordOnThePreviewIsRefused() {
        AppInstance preview = stubInstance(true);

        preview.setProjectDeploymentId(null);

        assertThatThrownBy(() -> appDeploymentFacade.recordDeployment(APP_INSTANCE_ID, COMMIT, URL))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AppErrorType.APP_PREVIEW_NOT_SUPPORTED.getErrorKey()));

        verifyNoInteractions(appVersionService, appDeploymentService, appAuditPublisher);
    }

    @ParameterizedTest
    @ValueSource(booleans = {
        true, false
    })
    void testRecordOnAnAppThatIsOnOrOffIsAllowed(boolean enabled) {
        stubInstance(enabled);
        stubDeploymentVersion(COMMIT);
        stubDeploymentCreate();

        assertThat(appDeploymentFacade.recordDeployment(APP_INSTANCE_ID, COMMIT, URL)
            .id()).isEqualTo(APP_DEPLOYMENT_ID);
    }

    @Test
    void testGetDeploymentsOfAnAppThatIsOffListsHistoryAndMarksCurrent() {
        AppInstance appInstance = stubInstance(false);

        appInstance.setCurrentAppDeploymentId(APP_DEPLOYMENT_ID);

        AppDeployment newer = appDeployment(APP_DEPLOYMENT_ID);
        AppDeployment older = appDeployment(APP_DEPLOYMENT_ID - 1);

        when(appDeploymentService.getAppDeployments(APP_INSTANCE_ID, 50)).thenReturn(List.of(newer, older));
        when(appVersionService.getAppVersionsByIds(List.of(APP_VERSION_ID)))
            .thenReturn(List.of(appVersion("abc123")));

        assertThat(appDeploymentFacade.getDeployments(APP_INSTANCE_ID, 50))
            .extracting(AppDeploymentDTO::id, AppDeploymentDTO::current)
            .containsExactly(
                tuple(APP_DEPLOYMENT_ID, true),
                tuple(APP_DEPLOYMENT_ID - 1, false));
    }

    @Test
    void testTheDefaultListLimitIsFiftyAndTheMaximumTwoHundred() {
        assertThat(AppDeploymentFacade.DEFAULT_LIST_LIMIT).isEqualTo(50);
        assertThat(AppDeploymentFacade.MAX_LIST_LIMIT).isEqualTo(200);
    }

    @ParameterizedTest
    @ValueSource(ints = {
        1, 7, 200
    })
    void testListsPassTheLimitToTheService(int limit) {
        stubInstance(true);

        when(appDeploymentService.getAppDeployments(APP_INSTANCE_ID, limit)).thenReturn(List.of());

        assertThat(appDeploymentFacade.getDeployments(APP_INSTANCE_ID, limit)).isEmpty();

        verify(appDeploymentService).getAppDeployments(APP_INSTANCE_ID, limit);
    }

    @ParameterizedTest
    @ValueSource(ints = {
        Integer.MIN_VALUE, -1, 0, 201, Integer.MAX_VALUE
    })
    void testListsRefuseALimitOutsideOneToTwoHundred(int limit) {
        assertThatThrownBy(() -> appDeploymentFacade.getDeployments(APP_INSTANCE_ID, limit))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                configurationException -> assertThat(configurationException.getErrorKey())
                    .isEqualTo(AppErrorType.APP_LIST_LIMIT_INVALID.getErrorKey()));

        verifyNoInteractions(appInstanceService, appDeploymentService, appVersionService);
    }

    @Test
    void testGetCurrentDeploymentReadsOnlyTheCurrentDeploymentAndItsVersion() {
        AppInstance appInstance = stubInstance(true);

        appInstance.setCurrentAppDeploymentId(APP_DEPLOYMENT_ID);

        when(appDeploymentService.getAppDeployment(APP_DEPLOYMENT_ID)).thenReturn(appDeployment(APP_DEPLOYMENT_ID));
        when(appVersionService.getAppVersion(APP_VERSION_ID)).thenReturn(appVersion("abc123"));

        assertThat(appDeploymentFacade.getCurrentDeployment(APP_INSTANCE_ID))
            .hasValueSatisfying(appDeploymentDTO -> {
                assertThat(appDeploymentDTO.id()).isEqualTo(APP_DEPLOYMENT_ID);
                assertThat(appDeploymentDTO.current()).isTrue();
                assertThat(appDeploymentDTO.appVersion())
                    .extracting(AppVersionDTO::projectVersion)
                    .isEqualTo(PROJECT_VERSION);
            });

        verify(appDeploymentService, never()).getAppDeployments(anyLong(), anyInt());
        verify(appVersionService, never()).getAppVersionsByIds(any());
    }

    @Test
    void testGetCurrentDeploymentOfAnInstanceNeverDeployedIsEmptyWithoutADeploymentRead() {
        stubInstance(true);

        assertThat(appDeploymentFacade.getCurrentDeployment(APP_INSTANCE_ID)).isEmpty();

        verifyNoInteractions(appDeploymentService, appVersionService);
    }

    @Test
    void testGetCurrentDeploymentOfADeploymentOfAnotherInstanceIsEmpty() {
        AppInstance appInstance = stubInstance(true);

        appInstance.setCurrentAppDeploymentId(APP_DEPLOYMENT_ID);

        AppDeployment foreignAppDeployment = appDeployment(APP_DEPLOYMENT_ID);

        foreignAppDeployment.setAppInstanceId(APP_INSTANCE_ID + 1);

        when(appDeploymentService.getAppDeployment(APP_DEPLOYMENT_ID)).thenReturn(foreignAppDeployment);

        assertThat(appDeploymentFacade.getCurrentDeployment(APP_INSTANCE_ID)).isEmpty();

        verifyNoInteractions(appVersionService);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "https://crm.example.com", "http://localhost:3000/path?query=1", "HTTPS://CRM.EXAMPLE.COM"
    })
    void testRecordAcceptsAnHttpOrHttpsUrl(String url) {
        stubInstance(true);
        stubDeploymentVersion(COMMIT);
        stubDeploymentCreate();

        assertThat(appDeploymentFacade.recordDeployment(APP_INSTANCE_ID, COMMIT, url)
            .url()).isEqualTo(url);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "javascript:alert(1)", "JavaScript://crm.example.com/%0Aalert(1)", "data:text/html,<script>",
        "ftp://crm.example.com", "crm.example.com", "/relative/path", "https://", "https://exa mple.com",
        "mailto:someone@example.com"
    })
    void testRecordRefusesAUrlThatIsNotHttpOrHttps(String url) {
        assertThatThrownBy(() -> appDeploymentFacade.recordDeployment(APP_INSTANCE_ID, COMMIT, url))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AppErrorType.APP_DEPLOYMENT_URL_INVALID.getErrorKey()));

        verifyNoInteractions(appInstanceService, appVersionService, appDeploymentService, appAuditPublisher);
    }

    private double deploymentCount(String provider, String status) {
        Counter counter = meterRegistry.find("bytechef_app_deployment")
            .tag("provider", provider)
            .tag("status", status)
            .counter();

        return counter == null ? 0.0 : counter.count();
    }

    private double totalDeploymentCount() {
        return meterRegistry.find("bytechef_app_deployment")
            .counters()
            .stream()
            .mapToDouble(Counter::count)
            .sum();
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<MeterRegistry> meterRegistryProvider(MeterRegistry registry) {
        ObjectProvider<MeterRegistry> objectProvider = mock(ObjectProvider.class);

        when(objectProvider.getIfAvailable()).thenReturn(registry);

        return objectProvider;
    }

    private AppInstance stubInstance(boolean enabled) {
        AppInstance appInstance = new AppInstance();

        appInstance.setId(APP_INSTANCE_ID);
        appInstance.setAppId(APP_ID);
        appInstance.setEnabled(enabled);
        appInstance.setInVersion(true);
        appInstance.setProjectDeploymentId(90L);
        appInstance.setProjectVersion(PROJECT_VERSION);

        when(appInstanceService.getAppInstance(APP_INSTANCE_ID)).thenReturn(appInstance);

        return appInstance;
    }

    private AppInstance stubDeployableInstance(
        AppHostingTarget hostingTarget, @Nullable Long deploymentConnectionId) {

        AppInstance appInstance = stubInstance(true);

        appInstance.setEnvironment(Environment.PRODUCTION);
        appInstance.setHostingTarget(hostingTarget);
        appInstance.setDeploymentConnectionId(deploymentConnectionId);
        appInstance.setDeploymentSettings(Map.of("projectId", "prj_1"));

        return appInstance;
    }

    private AppVersion stubVersion(
        long appVersionId, @Nullable String gitRef, @Nullable String gitCommitSha) {

        AppVersion appVersion = appVersion(gitCommitSha);

        appVersion.setId(appVersionId);
        appVersion.setGitRef(gitRef);

        lenient().when(appVersionService.getAppVersion(appVersionId))
            .thenReturn(appVersion);

        return appVersion;
    }

    private AppVersion stubDeploymentVersion(@Nullable String gitCommitSha) {
        AppVersion appVersion = appVersion(gitCommitSha);

        when(appVersionService.fetchAppVersion(APP_ID, PROJECT_VERSION)).thenReturn(Optional.of(appVersion));

        return appVersion;
    }

    private Map<Long, AppDeployment> stubDeploymentStore() {
        Map<Long, AppDeployment> appDeployments = new HashMap<>();

        lenient().when(appDeploymentService.create(any()))
            .thenAnswer(invocation -> {
                AppDeployment appDeployment = invocation.getArgument(0);

                appDeployment.setId(APP_DEPLOYMENT_ID);
                appDeployment.setCreatedBy("editor");
                appDeployment.setCreatedDate(Instant.now());

                appDeployments.put(APP_DEPLOYMENT_ID, appDeployment);

                return appDeployment;
            });
        lenient().when(appDeploymentService.getAppDeployment(anyLong()))
            .thenAnswer(invocation -> Objects.requireNonNull(appDeployments.get(invocation.<Long>getArgument(0))));
        lenient().when(appDeploymentService.updateStatus(anyLong(), any(), any(), any()))
            .thenAnswer(invocation -> updateStoredDeployment(
                appDeployments, invocation.getArgument(0), null, invocation.getArgument(1),
                invocation.getArgument(2), invocation.getArgument(3)));
        lenient().when(appDeploymentService.updateStatus(anyLong(), any(), any(), any(), any()))
            .thenAnswer(invocation -> updateStoredDeployment(
                appDeployments, invocation.getArgument(0), invocation.getArgument(1), invocation.getArgument(2),
                invocation.getArgument(3), invocation.getArgument(4)));
        lenient().when(appDeploymentService.cancel(anyLong(), any()))
            .thenAnswer(invocation -> {
                AppDeployment appDeployment = Objects.requireNonNull(
                    appDeployments.get(invocation.<Long>getArgument(0)));

                String providerDeploymentId = appDeployment.getProviderDeploymentId();

                if (providerDeploymentId != null && !providerDeploymentId.equals(invocation.getArgument(1))) {
                    return Optional.empty();
                }

                return Optional.of(
                    updateStoredDeployment(
                        appDeployments, appDeployment.getId(), null, AppDeploymentStatus.CANCELED, null, null));
            });

        return appDeployments;
    }

    private AppDeployment updateStoredDeployment(
        Map<Long, AppDeployment> appDeployments, long id, @Nullable String providerDeploymentId,
        AppDeploymentStatus status, @Nullable String url, @Nullable String errorMessage) {

        AppDeployment appDeployment = Objects.requireNonNull(appDeployments.get(id));

        assertThat(appDeployment.getStatus()
            .isTerminal()).isFalse();

        appDeployment.setStatus(status);

        if (providerDeploymentId != null) {
            appDeployment.setProviderDeploymentId(providerDeploymentId);
        }

        if (url != null) {
            appDeployment.setUrl(url);
        }

        if (errorMessage != null) {
            appDeployment.setErrorMessage(errorMessage);
        }

        if (status.isTerminal()) {
            appDeployment.setFinishedDate(Instant.now());
        }

        return appDeployment;
    }

    private static AppDeployment buildingDeployment() {
        AppDeployment appDeployment = appDeployment(APP_DEPLOYMENT_ID);

        appDeployment.setProvider(AppDeploymentProviderType.VERCEL);
        appDeployment.setProviderDeploymentId("dpl_1");
        appDeployment.setStatus(AppDeploymentStatus.BUILDING);

        return appDeployment;
    }

    private void stubDeploymentCreate() {
        when(appDeploymentService.create(any())).thenAnswer(invocation -> {
            AppDeployment appDeployment = invocation.getArgument(0);

            appDeployment.setId(APP_DEPLOYMENT_ID);
            appDeployment.setCreatedBy("editor");
            appDeployment.setCreatedDate(Instant.now());
            appDeployment.setFinishedDate(Instant.now());

            return appDeployment;
        });
        when(appInstanceService.updateCurrentAppDeployment(eq(APP_INSTANCE_ID), eq(APP_DEPLOYMENT_ID)))
            .thenReturn(new AppInstance());
    }

    private static AppDeployment appDeployment(long id) {
        AppDeployment appDeployment = new AppDeployment();

        appDeployment.setId(id);
        appDeployment.setAppInstanceId(APP_INSTANCE_ID);
        appDeployment.setAppVersionId(APP_VERSION_ID);
        appDeployment.setProvider(AppDeploymentProviderType.EXTERNAL);
        appDeployment.setStatus(AppDeploymentStatus.READY);
        appDeployment.setCreatedBy("editor");
        appDeployment.setCreatedDate(Instant.now());

        return appDeployment;
    }

    private static AppVersion appVersion(@Nullable String gitCommitSha) {
        AppVersion appVersion = new AppVersion();

        appVersion.setId(APP_VERSION_ID);
        appVersion.setAppId(APP_ID);
        appVersion.setProjectVersion(PROJECT_VERSION);
        appVersion.setGitCommitSha(gitCommitSha);
        appVersion.setNeeds(AppNeeds.empty());
        appVersion.setCreatedBy("editor");
        appVersion.setCreatedDate(Instant.now());

        return appVersion;
    }

    private final class FakeAppDeploymentProvider implements AppDeploymentProvider {

        private final AppHostingTarget hostingTarget;
        private final List<ProviderDeploymentRef> canceledRefs = new ArrayList<>();
        private @Nullable RuntimeException cancelFailure;
        private int cancelAttempts;
        private ProviderDeployment nextDeployment = new ProviderDeployment(
            "dpl_1", AppDeploymentStatus.BUILDING, null);

        private FakeAppDeploymentProvider(AppHostingTarget hostingTarget) {
            this.hostingTarget = hostingTarget;
        }

        @Override
        public AppHostingTarget getHostingTarget() {
            return hostingTarget;
        }

        @Override
        public String getDeploymentConnectionComponentName() {
            return hostingTarget == AppHostingTarget.VERCEL ? "vercel" : "httpClient";
        }

        @Override
        public ProviderDeployment deploy(ProviderDeploymentRequest request) {
            throw new UnsupportedOperationException();
        }

        @Override
        public ProviderDeployment getDeployment(ProviderDeploymentRef ref) {
            return nextDeployment;
        }

        @Override
        public void cancel(ProviderDeploymentRef ref) {
            cancelAttempts++;

            if (cancelFailure != null) {
                throw cancelFailure;
            }

            canceledRefs.add(ref);
        }
    }

    private static void assertByteChefHostingNotAllowed(ThrowingCallable throwingCallable) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED.getErrorKey()));
    }

    private static void assertErrorType(ThrowingCallable throwingCallable, AppErrorType appErrorType) {
        assertThatThrownBy(throwingCallable).isInstanceOfSatisfying(
            ConfigurationException.class,
            exception -> assertThat(AppErrorType.nameOf(exception.getErrorKey()))
                .isEqualTo(AppErrorType.nameOf(appErrorType.getErrorKey())));
    }

    private static App newApp(AppKind appKind) {
        App app = new App();

        app.setId(APP_ID);
        app.setKind(appKind);

        return app;
    }

    private static String guardOf(String methodName, Class<?>... parameterTypes) throws NoSuchMethodException {
        Method method = AppDeploymentFacadeImpl.class.getMethod(methodName, parameterTypes);

        PreAuthorize preAuthorize = Objects.requireNonNull(method.getAnnotation(PreAuthorize.class));

        return preAuthorize.value();
    }
}

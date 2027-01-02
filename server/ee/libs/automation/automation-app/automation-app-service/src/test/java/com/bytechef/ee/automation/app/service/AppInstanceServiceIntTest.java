/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

import com.bytechef.ee.automation.app.AppTestFixture;
import com.bytechef.ee.automation.app.config.AppIntTestConfiguration;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.repository.AppInstanceRepository;
import com.bytechef.ee.automation.app.repository.AppRepository;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * @version ee
 */
@ActiveProfiles("testint")
@SpringBootTest(classes = AppIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class AppInstanceServiceIntTest {

    @MockitoSpyBean
    private AppInstanceRepository appInstanceRepository;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private AppRepository appRepository;

    @Autowired
    private AppService appService;

    @Autowired
    private AppVersionService appVersionService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long appId;
    private AppTestFixture appTestFixture;

    @BeforeEach
    void beforeEach() {
        appTestFixture = new AppTestFixture(appInstanceService, appService, appVersionService, jdbcTemplate);

        appId = appTestFixture.createApp(1L, AppKind.STANDALONE, AppNeeds.empty());
    }

    @AfterEach
    void afterEach() {
        appRepository.deleteAll();

        appTestFixture.deleteProjectDeployments();
    }

    @Test
    void testCreateWritesARowWithoutAKeyAndReadsItBackThroughTheDeployment() {
        long projectDeploymentId = appTestFixture.deploy(1L, Environment.PRODUCTION);

        AppInstance appInstance = appTestFixture.getAppInstance(appId, projectDeploymentId);

        assertThat(appInstance.getUuid()).isNotBlank();
        assertThat(appInstance.getSecretKeyHash()).isNull();
        assertThat(appInstance.isEnabled()).isFalse();
        assertThat(appInstance.isPreview()).isFalse();
        assertThat(appInstance.isInVersion()).isTrue();
        assertThat(appInstance.getWorkspaceId()).isEqualTo(1L);
        assertThat(appInstance.getEnvironment()).isEqualTo(Environment.PRODUCTION);
        assertThat(appInstanceService.getProjectDeploymentAppInstances(projectDeploymentId))
            .extracting(AppInstance::getId)
            .containsExactly(appInstance.getId());
        assertThat(appInstanceService.getProjectAppInstances(1L))
            .extracting(AppInstance::getId)
            .containsExactly(appInstance.getId());
        assertThat(appInstanceService.getWorkspaceAppInstances(1L, Environment.PRODUCTION))
            .extracting(AppInstance::getId)
            .containsExactly(appInstance.getId());
        assertThat(appInstanceService.getWorkspaceAppInstances(2L, Environment.PRODUCTION)).isEmpty();
    }

    @Test
    void testAnAppHasAtMostOnePreview() {
        AppInstance preview = appInstanceService.create(newPreview());

        assertThat(preview.isPreview()).isTrue();
        assertThat(preview.getEnvironment()).isEqualTo(Environment.DEVELOPMENT);
        assertThat(preview.getWorkspaceId()).isEqualTo(1L);
        assertThat(appInstanceService.fetchPreview(appId)).get()
            .extracting(AppInstance::getId)
            .isEqualTo(preview.getId());
        assertThatThrownBy(() -> appInstanceService.create(newPreview())).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void testAMissingKeyIsRefusedAndRotatingMakesTheOldKeyUseless() {
        long projectDeploymentId = appTestFixture.deploy(1L, Environment.PRODUCTION);

        long id = appTestFixture.getAppInstance(appId, projectDeploymentId)
            .getId();

        assertThat(appInstanceService.fetchAppInstanceBySecretKey(null)).isEmpty();
        assertThat(appInstanceService.fetchAppInstanceBySecretKey("")).isEmpty();
        assertThat(appInstanceService.fetchAppInstanceBySecretKey(" ")).isEmpty();

        AppInstanceService.RotatedKey first = TenantContext.callWithTenantId(
            "public", () -> appInstanceService.rotateSecretKey(id));
        AppInstanceService.RotatedKey second = TenantContext.callWithTenantId(
            "public", () -> appInstanceService.rotateSecretKey(id));

        assertThat(appInstanceService.fetchAppInstanceBySecretKey(first.secretKey())).isEmpty();
        assertThat(appInstanceService.fetchAppInstanceBySecretKey(second.secretKey())).get()
            .extracting(AppInstance::getId)
            .isEqualTo(id);
    }

    @Test
    void testUpdateEnabledAndTheFieldsKeepTheJoinedValues() {
        long projectDeploymentId = appTestFixture.deploy(1L, Environment.STAGING);

        long id = appTestFixture.getAppInstance(appId, projectDeploymentId)
            .getId();

        AppInstance enabled = appInstanceService.updateEnabled(id, true);

        assertThat(enabled.isEnabled()).isTrue();
        assertThat(enabled.getEnvironment()).isEqualTo(Environment.STAGING);

        AppInstance updated = appInstanceService.update(id, AppHostingTarget.VERCEL, "https://crm.example.com");

        assertThat(updated.getUrl()).isEqualTo("https://crm.example.com");
        assertThat(updated.getWorkspaceId()).isEqualTo(1L);
        assertThat(appInstanceService.update(id, null, "")
            .getUrl()).isNull();

        appInstanceService.updateConfiguration(id, Map.of("region", "hr"));
        appInstanceService.updateVisibility(id, ResourceVisibility.PRIVATE);
        appInstanceService.updateUserAuth(id, AppUserAuthMode.OPTIONAL, "client-1");

        AppInstance stored = appInstanceService.getAppInstance(id);

        assertThat(stored.getConfiguration()).isEqualTo(Map.of("region", "hr"));
        assertThat(stored.getVisibility()).isEqualTo(ResourceVisibility.PRIVATE);
        assertThat(stored.getUserAuthMode()).isEqualTo(AppUserAuthMode.OPTIONAL);
        assertThat(stored.getRegisteredClientId()).isEqualTo("client-1");
        assertThat(stored.isEnabled()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "ftp://crm.example.com", "https://user@crm.example.com", "crm.example.com", "https://"
    })
    void testUpdateRefusesAUrlThatIsNotAnAbsoluteHttpUrlWithoutUserInfo(String url) {
        long projectDeploymentId = appTestFixture.deploy(1L, Environment.PRODUCTION);

        long id = appTestFixture.getAppInstance(appId, projectDeploymentId)
            .getId();

        assertThatThrownBy(() -> appInstanceService.update(id, null, url))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AppErrorType.APP_INSTANCE_URL_INVALID.getErrorKey()));
    }

    @Test
    void testDeleteRemovesTheRow() {
        AppInstance preview = appInstanceService.create(newPreview());

        appInstanceService.delete(preview.getId());

        assertThat(appInstanceService.fetchAppInstance(preview.getId())).isEmpty();
        assertThat(appInstanceService.getAppInstances(appId)).isEmpty();
    }

    @Test
    void testTouchLastUsedWritesOncePerMinute() {
        long id = appInstanceService.create(newPreview())
            .getId();

        appInstanceService.touchSecretKeyLastUsedDate(id);

        Instant first = appInstanceService.getAppInstance(id)
            .getSecretKeyLastUsedDate();

        appInstanceService.touchSecretKeyLastUsedDate(id);

        assertThat(first).isNotNull();
        assertThat(appInstanceService.getAppInstance(id)
            .getSecretKeyLastUsedDate()).isEqualTo(first);
    }

    @Test
    void testTouchLastUsedSwallowsRepositoryFailures() {
        long id = appInstanceService.create(newPreview())
            .getId();

        doThrow(new QueryTimeoutException("database unavailable")).when(appInstanceRepository)
            .touchSecretKeyLastUsedDate(eq(id), any(Instant.class), any(Instant.class));

        assertThatCode(() -> appInstanceService.touchSecretKeyLastUsedDate(id)).doesNotThrowAnyException();

        verify(appInstanceRepository).touchSecretKeyLastUsedDate(eq(id), any(Instant.class), any(Instant.class));
    }

    @Test
    void testGetAppInstanceFailsWhenMissing() {
        assertThatThrownBy(() -> appInstanceService.getAppInstance(-1L))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AppErrorType.APP_INSTANCE_NOT_FOUND.getErrorKey()));
    }

    private AppInstance newPreview() {
        App app = appService.getApp(appId);

        AppInstance appInstance = new AppInstance();

        appInstance.setAppId(app.getId());
        appInstance.setEnabled(true);
        appInstance.setHostingTarget(AppHostingTarget.SELF_HOSTED);
        appInstance.setOwnerUserId(AppTestFixture.USER_ID);

        return appInstance;
    }
}

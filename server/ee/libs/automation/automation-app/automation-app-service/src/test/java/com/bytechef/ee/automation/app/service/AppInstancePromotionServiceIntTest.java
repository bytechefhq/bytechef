/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.automation.app.config.AppIntTestConfiguration;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppInstancePromotion;
import com.bytechef.ee.automation.app.domain.AppInstancePromotionStatus;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.repository.AppRepository;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

/**
 * @version ee
 */
@ActiveProfiles("testint")
@SpringBootTest(classes = AppIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class AppInstancePromotionServiceIntTest {

    @Autowired
    private AppInstancePromotionService appInstancePromotionService;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private AppRepository appRepository;

    @Autowired
    private AppService appService;

    @Autowired
    private AppVersionService appVersionService;

    private long appId;
    private long appVersionId;
    private long sourceAppInstanceId;
    private long targetAppInstanceId;

    @BeforeEach
    void beforeEach() {
        App app = new App();

        app.setName("crm");
        app.setWorkspaceId(1L);
        app.setOwnerUserId(1L);
        app.setVisibility(ResourceVisibility.WORKSPACE);

        appId = appService.create(app)
            .getId();

        sourceAppInstanceId = createAppInstance("Staging", Environment.STAGING);
        targetAppInstanceId = createAppInstance("Production", Environment.PRODUCTION);

        AppVersion appVersion = new AppVersion();

        appVersion.setAppId(appId);
        appVersion.setName("1.0");

        appVersionId = appVersionService.create(appVersion)
            .getId();
    }

    @AfterEach
    void afterEach() {
        appRepository.deleteAll();
    }

    @Test
    void testCreateStoresAnOpenPromotion() {
        AppInstancePromotion created = appInstancePromotionService.create(
            newPromotion(targetAppInstanceId, AppInstancePromotionStatus.DEPLOYING));

        Optional<AppInstancePromotion> open = appInstancePromotionService.fetchOpenPromotion(targetAppInstanceId);

        assertThat(open).isPresent();

        AppInstancePromotion stored = open.get();

        assertThat(stored.getId()).isEqualTo(created.getId());
        assertThat(stored.getSourceAppInstanceId()).isEqualTo(sourceAppInstanceId);
        assertThat(stored.getAppVersionId()).isEqualTo(appVersionId);
        assertThat(stored.getStatus()).isEqualTo(AppInstancePromotionStatus.DEPLOYING);
        assertThat(stored.isDismissed()).isFalse();

        Map<String, ?> storedChanges = stored.getChanges();

        assertThat(storedChanges.get("configuration")).isEqualTo("kept");

        assertThat(stored.getCreatedBy()).isNotBlank();
        assertThat(appInstancePromotionService.getOpenPromotions()).extracting(AppInstancePromotion::getId)
            .contains(created.getId());
    }

    @Test
    void testSecondOpenPromotionOfOneTargetIsRejectedByTheIndex() {
        appInstancePromotionService.create(newPromotion(targetAppInstanceId, AppInstancePromotionStatus.DEPLOYING));

        assertThatThrownBy(() -> appInstancePromotionService.create(
            newPromotion(targetAppInstanceId, AppInstancePromotionStatus.DEPLOYING)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_app_instance_promotion_open_target");
    }

    @Test
    void testCompletedPromotionsDoNotBlockANewOpenOne() {
        appInstancePromotionService.create(newPromotion(targetAppInstanceId, AppInstancePromotionStatus.COMPLETED));

        AppInstancePromotion open = appInstancePromotionService.create(
            newPromotion(targetAppInstanceId, AppInstancePromotionStatus.DEPLOYING));

        assertThat(appInstancePromotionService.fetchOpenPromotion(targetAppInstanceId)).get()
            .extracting(AppInstancePromotion::getId)
            .isEqualTo(open.getId());
    }

    @Test
    void testGetPendingPromotionReturnsTheOpenOne() {
        appInstancePromotionService.create(failedWithSkippedChanges());

        AppInstancePromotion open = appInstancePromotionService.create(
            newPromotion(targetAppInstanceId, AppInstancePromotionStatus.BINDINGS_ONLY));

        assertThat(appInstancePromotionService.fetchPendingPromotion(targetAppInstanceId)).get()
            .extracting(AppInstancePromotion::getId)
            .isEqualTo(open.getId());
    }

    @Test
    void testGetPendingPromotionReturnsAFailedOneWithSkippedChanges() {
        AppInstancePromotion failed = appInstancePromotionService.create(failedWithSkippedChanges());

        assertThat(appInstancePromotionService.fetchPendingPromotion(targetAppInstanceId)).get()
            .extracting(AppInstancePromotion::getId)
            .isEqualTo(failed.getId());
    }

    @Test
    void testGetPendingPromotionHidesACleanlyRevertedFailure() {
        appInstancePromotionService.create(newPromotion(targetAppInstanceId, AppInstancePromotionStatus.FAILED));

        assertThat(appInstancePromotionService.fetchPendingPromotion(targetAppInstanceId)).isEmpty();
    }

    @Test
    void testGetPendingPromotionHidesADismissedFailure() {
        AppInstancePromotion failed = appInstancePromotionService.create(failedWithSkippedChanges());

        failed.setDismissed(true);

        appInstancePromotionService.update(failed);

        assertThat(appInstancePromotionService.fetchPendingPromotion(targetAppInstanceId)).isEmpty();
    }

    @Test
    void testGetLatestCompletedPromotionReturnsTheLatestCompletedOne() {
        appInstancePromotionService.create(newPromotion(targetAppInstanceId, AppInstancePromotionStatus.COMPLETED));

        AppInstancePromotion latestCompleted = appInstancePromotionService.create(
            newPromotion(targetAppInstanceId, AppInstancePromotionStatus.COMPLETED));

        appInstancePromotionService.create(newPromotion(targetAppInstanceId, AppInstancePromotionStatus.FAILED));
        appInstancePromotionService.create(newPromotion(targetAppInstanceId, AppInstancePromotionStatus.DEPLOYING));

        assertThat(appInstancePromotionService.fetchLatestCompletedPromotion(targetAppInstanceId)).get()
            .extracting(AppInstancePromotion::getId)
            .isEqualTo(latestCompleted.getId());
        assertThat(appInstancePromotionService.fetchLatestCompletedPromotion(sourceAppInstanceId)).isEmpty();
    }

    @Test
    void testANewerRowHidesAnOlderFailure() {
        appInstancePromotionService.create(failedWithSkippedChanges());
        appInstancePromotionService.create(newPromotion(targetAppInstanceId, AppInstancePromotionStatus.COMPLETED));

        assertThat(appInstancePromotionService.fetchPendingPromotion(targetAppInstanceId)).isEmpty();

        appInstancePromotionService.create(failedWithSkippedChanges());
        appInstancePromotionService.create(newPromotion(targetAppInstanceId, AppInstancePromotionStatus.FAILED));

        assertThat(appInstancePromotionService.fetchPendingPromotion(targetAppInstanceId)).isEmpty();
    }

    @Test
    void testDeletingTheTargetDeletesItsPromotions() {
        AppInstancePromotion created = appInstancePromotionService.create(
            newPromotion(targetAppInstanceId, AppInstancePromotionStatus.COMPLETED));

        appInstanceService.delete(targetAppInstanceId);

        assertThatThrownBy(() -> appInstancePromotionService.getPromotion(created.getId()))
            .isInstanceOf(ConfigurationException.class);
    }

    @Test
    void testDeletingTheSourceKeepsThePromotionWithNoSource() {
        AppInstancePromotion created = appInstancePromotionService.create(
            newPromotion(targetAppInstanceId, AppInstancePromotionStatus.COMPLETED));

        appInstanceService.delete(sourceAppInstanceId);

        AppInstancePromotion stored = appInstancePromotionService.getPromotion(created.getId());

        assertThat(stored.getSourceAppInstanceId()).isNull();
        assertThat(stored.getTargetAppInstanceId()).isEqualTo(targetAppInstanceId);
    }

    private long createAppInstance(String name, Environment environment) {
        AppInstance appInstance = new AppInstance();

        appInstance.setAppId(appId);
        appInstance.setName(name);
        appInstance.setWorkspaceId(1L);
        appInstance.setOwnerUserId(7L);
        appInstance.setEnvironment(environment);
        appInstance.setHostingTarget(AppHostingTarget.SELF_HOSTED);

        return appInstanceService.create(appInstance)
            .appInstance()
            .getId();
    }

    private AppInstancePromotion failedWithSkippedChanges() {
        AppInstancePromotion appInstancePromotion = newPromotion(
            targetAppInstanceId, AppInstancePromotionStatus.FAILED);

        appInstancePromotion.setChanges(Map.of("skippedChanges", List.of(Map.of("changeClass", "WIDENING"))));

        return appInstancePromotion;
    }

    private AppInstancePromotion newPromotion(long targetId, AppInstancePromotionStatus status) {
        AppInstancePromotion appInstancePromotion = new AppInstancePromotion();

        appInstancePromotion.setTargetAppInstanceId(targetId);
        appInstancePromotion.setSourceAppInstanceId(sourceAppInstanceId);
        appInstancePromotion.setAppVersionId(appVersionId);
        appInstancePromotion.setStatus(status);
        appInstancePromotion.setChanges(Map.of("configuration", "kept"));

        return appInstancePromotion;
    }
}

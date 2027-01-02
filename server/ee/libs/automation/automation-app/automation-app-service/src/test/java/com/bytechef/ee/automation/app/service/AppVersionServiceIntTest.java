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
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.ApiCollectionNeed;
import com.bytechef.ee.automation.app.repository.AppRepository;
import com.bytechef.ee.automation.app.repository.AppVersionRepository;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * @version ee
 */
@ActiveProfiles("testint")
@SpringBootTest(classes = AppIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class AppVersionServiceIntTest {

    private static final AppNeeds NEEDS = new AppNeeds(
        Map.of(), Map.of(), Map.of(), Map.of("orders", new ApiCollectionNeed("Orders", List.of("getOrder"))));

    @Autowired
    private AppRepository appRepository;

    @Autowired
    private AppService appService;

    @MockitoSpyBean
    private AppVersionRepository appVersionRepository;

    @Autowired
    private AppVersionService appVersionService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long appId;

    @BeforeEach
    void beforeEach() {
        appId = createApp("crm");
    }

    @AfterEach
    void afterEach() {
        appRepository.deleteAll();
    }

    @Test
    void testCreateStoresTheVersion() {
        AppVersion created = appVersionService.create(newAppVersion(appId, 1, "abc123"));

        AppVersion stored = appVersionService.getAppVersion(created.getId());

        assertThat(stored.getAppId()).isEqualTo(appId);
        assertThat(stored.getProjectVersion()).isEqualTo(1);
        assertThat(stored.getNeeds()).isEqualTo(NEEDS);
        assertThat(stored.getGitRef()).isEqualTo("main");
        assertThat(stored.getGitCommitSha()).isEqualTo("abc123");
        assertThat(stored.getCreatedBy()).isEqualTo("system");
        assertThat(stored.getCreatedDate()).isNotNull();
    }

    @Test
    void testOneVersionPerAppAndProjectVersion() {
        AppVersion created = appVersionService.create(newAppVersion(appId, 1, "abc123"));

        assertThatThrownBy(() -> appVersionService.create(newAppVersion(appId, 1, "def456")))
            .isInstanceOf(DataIntegrityViolationException.class);

        long otherAppId = createApp("erp");

        AppVersion otherCreated = appVersionService.create(newAppVersion(otherAppId, 1, null));

        appVersionService.create(newAppVersion(appId, 2, null));

        assertThat(appVersionService.fetchAppVersion(appId, 1)).get()
            .extracting(AppVersion::getId)
            .isEqualTo(created.getId());
        assertThat(appVersionService.fetchAppVersion(appId, 3)).isEmpty();
        assertThat(appVersionService.getProjectAppVersions(1L, 1)).extracting(AppVersion::getId)
            .containsExactly(created.getId(), otherCreated.getId());
        assertThat(appVersionService.getProjectAppVersions(2L, 1)).isEmpty();
    }

    @Test
    void testCreateRefusesAVersionWithOnlyPartOfItsSource() {
        AppVersion withoutHash = newAppVersion(appId, 1, null);

        withoutHash.setRuntimeMajorVersion(1);
        withoutHash.setSourceFile(new FileEntry("app.jsx", "file:///app.jsx"));

        AppVersion withoutRuntimeVersion = newAppVersion(appId, 1, null);

        withoutRuntimeVersion.setSourceFile(new FileEntry("app.jsx", "file:///app.jsx"));
        withoutRuntimeVersion.setSourceHash("hash");

        AppVersion withoutFile = newAppVersion(appId, 1, null);

        withoutFile.setRuntimeMajorVersion(1);
        withoutFile.setSourceHash("hash");

        for (AppVersion appVersion : List.of(withoutHash, withoutRuntimeVersion, withoutFile)) {
            assertThatThrownBy(() -> appVersionService.create(appVersion))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("all set or all empty");
        }

        assertThat(appVersionService.hasAppVersions(appId)).isFalse();
    }

    @Test
    void testDeleteKeepsOtherVersions() {
        AppVersion first = appVersionService.create(newAppVersion(appId, 1, null));
        AppVersion second = appVersionService.create(newAppVersion(appId, 2, null));

        appVersionService.delete(List.of(first.getId()));

        assertThat(appVersionService.getAppVersionsByIds(List.of(first.getId(), second.getId())))
            .extracting(AppVersion::getId)
            .containsExactly(second.getId());
        assertThat(appVersionService.getAppVersionsByIds(List.of())).isEmpty();
    }

    @Test
    void testGetAppVersionOfUnknownIdIsNotFound() {
        assertThatThrownBy(() -> appVersionService.getAppVersion(Long.MAX_VALUE))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AppErrorType.APP_VERSION_NOT_FOUND.getErrorKey()));
    }

    @Test
    void testDeletingAppDeletesItsVersions() {
        appVersionService.create(newAppVersion(appId, 1, null));

        appService.delete(appId);

        assertThat(jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM app_version WHERE app_id = ?", Long.class, appId)).isZero();
    }

    private long createApp(String name) {
        App app = new App();

        app.setName(name);
        app.setProjectId(1L);
        app.setOwnerUserId(1L);

        return appService.create(app)
            .getId();
    }

    private static AppVersion newAppVersion(long appId, int projectVersion, @Nullable String gitCommitSha) {
        AppVersion appVersion = new AppVersion();

        appVersion.setAppId(appId);
        appVersion.setGitRef("main");
        appVersion.setGitCommitSha(gitCommitSha);
        appVersion.setNeeds(NEEDS);
        appVersion.setProjectVersion(projectVersion);

        return appVersion;
    }
}

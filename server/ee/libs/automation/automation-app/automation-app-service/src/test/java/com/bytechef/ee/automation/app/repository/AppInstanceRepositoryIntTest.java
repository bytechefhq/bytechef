/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.automation.app.AppTestFixture;
import com.bytechef.ee.automation.app.config.AppIntTestConfiguration;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * @version ee
 */
@ActiveProfiles("testint")
@SpringBootTest(classes = AppIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class AppInstanceRepositoryIntTest {

    @Autowired
    private AppInstanceRepository appInstanceRepository;

    @Autowired
    private AppRepository appRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private App app;
    private long projectDeploymentId;

    @BeforeEach
    void beforeEach() {
        app = appRepository.save(AppRepositoryIntTest.newApp("crm-dashboard"));

        projectDeploymentId = insertProjectDeployment(jdbcTemplate, 1L, Environment.PRODUCTION, 1);
    }

    @AfterEach
    void afterEach() {
        appRepository.deleteAll();

        jdbcTemplate.update("DELETE FROM project_deployment");
    }

    @Test
    void testSavesAndReadsBackEnumsKeyAndConfigurationColumns() {
        AppInstance appInstance = newAppInstance(app.getId(), projectDeploymentId, "a".repeat(64));

        appInstance.setUserAuthMode(AppUserAuthMode.REQUIRED);
        appInstance.setRegisteredClientId("client-1");
        appInstance.setConfiguration(Map.of("region", "hr"));
        appInstance.setDeploymentConnectionId(7L);
        appInstance.setDeploymentSettings(Map.of("project", "crm"));

        AppInstance saved = appInstanceRepository.save(appInstance);

        jdbcTemplate.update(
            "INSERT INTO app_version (id, app_id, project_version, needs, created_by, created_date) " +
                "VALUES (9, ?, 1, '{}', 'system', CURRENT_TIMESTAMP)",
            app.getId());
        jdbcTemplate.update(
            "INSERT INTO app_deployment (id, app_instance_id, app_version_id, provider, status, created_by, " +
                "created_date) VALUES (9, ?, 9, 1, 2, 'system', CURRENT_TIMESTAMP)",
            saved.getId());

        saved.setCurrentAppDeploymentId(9L);

        saved = appInstanceRepository.save(saved);

        AppInstance found = appInstanceRepository.findById(saved.getId())
            .orElseThrow();

        assertThat(found.getAppId()).isEqualTo(app.getId());
        assertThat(found.getWorkspaceId()).isEqualTo(1L);
        assertThat(found.getProjectId()).isEqualTo(1L);
        assertThat(found.getProjectUuid()).isEqualTo("00000000-0000-0000-0000-000000000001");
        assertThat(found.getOwnerUserId()).isEqualTo(5L);
        assertThat(found.getEnvironment()).isEqualTo(Environment.PRODUCTION);
        assertThat(found.getName()).isEqualTo("Deployment");
        assertThat(found.getProjectDeploymentId()).isEqualTo(projectDeploymentId);
        assertThat(found.getProjectVersion()).isEqualTo(1);
        assertThat(found.isInVersion()).isTrue();
        assertThat(found.isProjectDeploymentEnabled()).isTrue();
        assertThat(found.isEnabled()).isFalse();
        assertThat(found.getVisibility()).isEqualTo(ResourceVisibility.WORKSPACE);
        assertThat(found.getHostingTarget()).isEqualTo(AppHostingTarget.VERCEL);
        assertThat(found.getUserAuthMode()).isEqualTo(AppUserAuthMode.REQUIRED);
        assertThat(found.getRegisteredClientId()).isEqualTo("client-1");
        assertThat(found.getConfiguration()).isEqualTo(Map.of("region", "hr"));
        assertThat(found.getDeploymentConnectionId()).isEqualTo(7L);
        assertThat(found.getDeploymentSettings()).isEqualTo(Map.of("project", "crm"));
        assertThat(found.getCurrentAppDeploymentId()).isEqualTo(9L);
        assertThat(found.getSecretKeyHash()).isEqualTo("a".repeat(64));
        assertThat(appInstanceRepository.findBySecretKeyHash("a".repeat(64))).get()
            .extracting(AppInstance::getId)
            .isEqualTo(saved.getId());
        assertThat(appInstanceRepository.findBySecretKeyHash("b".repeat(64))).isEmpty();
    }

    @Test
    void testEveryFinderReadsWorkspaceAndEnvironmentOfADeployedAppAndOfAPreview() {
        insertAppVersion(app.getId(), 1);

        AppInstance deployed = newAppInstance(app.getId(), projectDeploymentId, "6".repeat(64));

        deployed.setDeploymentConnectionId(11L);

        AppInstance savedDeployed = appInstanceRepository.save(deployed);

        AppInstance preview = newAppInstance(app.getId(), null, "7".repeat(64));

        preview.setDeploymentConnectionId(11L);

        AppInstance savedPreview = appInstanceRepository.save(preview);

        List<AppInstance> found = List.of(
            appInstanceRepository.findById(savedDeployed.getId())
                .orElseThrow(),
            appInstanceRepository.findById(savedPreview.getId())
                .orElseThrow(),
            appInstanceRepository.findBySecretKeyHash("6".repeat(64))
                .orElseThrow(),
            appInstanceRepository.findBySecretKeyHash("7".repeat(64))
                .orElseThrow(),
            appInstanceRepository.findByUuid(savedPreview.getUuid())
                .orElseThrow(),
            appInstanceRepository.findPreviewByAppId(app.getId())
                .orElseThrow(),
            appInstanceRepository.findByAppIdAndProjectDeploymentId(app.getId(), projectDeploymentId)
                .orElseThrow());

        List<AppInstance> listed = new ArrayList<>(found);

        listed.addAll(appInstanceRepository.findAll());
        listed.addAll(appInstanceRepository.findAllById(List.of(savedDeployed.getId(), savedPreview.getId())));
        listed.addAll(appInstanceRepository.findAllByAppIdOrderById(app.getId()));
        listed.addAll(appInstanceRepository.findAllByAppIdInOrderById(List.of(app.getId())));
        listed.addAll(appInstanceRepository.findAllByDeploymentConnectionIdOrderById(11L));
        listed.addAll(appInstanceRepository.findAllByProjectIdOrderById(1L));
        listed.addAll(appInstanceRepository.findAllByProjectDeploymentIdOrderById(projectDeploymentId));
        listed.addAll(
            appInstanceRepository.findAllByWorkspaceIdAndEnvironmentOrderById(1L, Environment.PRODUCTION.ordinal()));
        listed.addAll(
            appInstanceRepository.findAllByWorkspaceIdAndEnvironmentOrderById(1L, Environment.DEVELOPMENT.ordinal()));

        assertThat(listed).hasSize(22);
        assertThat(listed).allSatisfy(appInstance -> {
            assertThat(appInstance.getWorkspaceId()).isEqualTo(1L);
            assertThat(appInstance.getProjectId()).isEqualTo(1L);
            assertThat(appInstance.getProjectUuid()).isNotNull();
            assertThat(appInstance.getName()).isNotNull();
            assertThat(appInstance.isInVersion()).isTrue();
            assertThat(appInstance.getEnvironment()).isEqualTo(
                appInstance.isPreview() ? Environment.DEVELOPMENT : Environment.PRODUCTION);
        });
        assertThat(appInstanceRepository.findPreviewByAppId(app.getId())
            .orElseThrow()
            .isProjectDeploymentEnabled()).isTrue();
    }

    @Test
    void testDeployedAppIsOutOfTheVersionWhenTheDeploymentsVersionDoesNotHaveIt() {
        AppInstance saved = appInstanceRepository.save(newAppInstance(app.getId(), projectDeploymentId, null));

        assertThat(appInstanceRepository.findById(saved.getId())
            .orElseThrow()
            .isInVersion()).isFalse();

        insertAppVersion(app.getId(), 1);

        assertThat(appInstanceRepository.findById(saved.getId())
            .orElseThrow()
            .isInVersion()).isTrue();

        jdbcTemplate.update("UPDATE project_deployment SET enabled = FALSE WHERE id = ?", projectDeploymentId);

        assertThat(appInstanceRepository.findById(saved.getId())
            .orElseThrow()
            .isProjectDeploymentEnabled()).isFalse();
    }

    @Test
    void testPreviewIsOutOfTheVersionOnceTheAppLeftTheDraft() {
        AppInstance saved = appInstanceRepository.save(newAppInstance(app.getId(), null, null));

        assertThat(appInstanceRepository.findById(saved.getId())
            .orElseThrow()
            .isInVersion()).isTrue();

        jdbcTemplate.update("UPDATE app SET removed_id = id WHERE id = ?", app.getId());

        assertThat(appInstanceRepository.findById(saved.getId())
            .orElseThrow()
            .isInVersion()).isFalse();
    }

    @Test
    void testRowInsertedWithoutModeIsNoneAndOff() {
        String uuid = String.valueOf(UUID.randomUUID());

        jdbcTemplate.update(
            """
                INSERT INTO app_instance (uuid, app_id, project_deployment_id, owner_user_id, hosting_target,
                    created_by, created_date, last_modified_by, last_modified_date)
                VALUES (?, ?, ?, 5, 0, 'admin', CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP)
                """,
            uuid, app.getId(), projectDeploymentId);

        AppInstance found = appInstanceRepository.findByUuid(uuid)
            .orElseThrow();

        assertThat(found.getUserAuthMode()).isEqualTo(AppUserAuthMode.NONE);
        assertThat(found.getRegisteredClientId()).isNull();
        assertThat(found.isEnabled()).isFalse();
        assertThat(found.getSecretKeyHash()).isNull();
    }

    @Test
    void testRejectsASecondRowOfTheAppInTheSameDeployment() {
        appInstanceRepository.save(newAppInstance(app.getId(), projectDeploymentId, null));

        AppInstance duplicate = newAppInstance(app.getId(), projectDeploymentId, null);

        assertThatThrownBy(() -> appInstanceRepository.save(duplicate))
            .hasStackTraceContaining("uk_app_instance_app_project_deployment");

        long otherProjectDeploymentId = insertProjectDeployment(jdbcTemplate, 1L, Environment.PRODUCTION, 1);

        assertThat(
            appInstanceRepository.save(newAppInstance(app.getId(), otherProjectDeploymentId, null))
                .getId()).isNotNull();
    }

    @Test
    void testTouchSecretKeyLastUsedDateHonoursCutoffAndSkipsVersion() {
        AppInstance saved = appInstanceRepository.save(
            newAppInstance(app.getId(), projectDeploymentId, "4".repeat(64)));
        Instant now = Instant.now()
            .truncatedTo(ChronoUnit.MILLIS);

        int first = appInstanceRepository.touchSecretKeyLastUsedDate(saved.getId(), now, now.minusSeconds(60));
        int second = appInstanceRepository.touchSecretKeyLastUsedDate(
            saved.getId(), now.plusSeconds(1), now.plusSeconds(1)
                .minusSeconds(60));

        AppInstance found = appInstanceRepository.findById(saved.getId())
            .orElseThrow();

        assertThat(first).isEqualTo(1);
        assertThat(second).isEqualTo(0);
        assertThat(found.getSecretKeyLastUsedDate()).isEqualTo(now);
        assertThat(found.getVersion()).isEqualTo(saved.getVersion());
    }

    @Test
    void testDeletingTheAppOrTheDeploymentCascadesToItsInstances() {
        AppInstance saved = appInstanceRepository.save(newAppInstance(app.getId(), projectDeploymentId, null));
        AppInstance preview = appInstanceRepository.save(newAppInstance(app.getId(), null, null));

        jdbcTemplate.update("DELETE FROM project_deployment WHERE id = ?", projectDeploymentId);

        assertThat(appInstanceRepository.findById(saved.getId())).isEmpty();
        assertThat(appInstanceRepository.findById(preview.getId())).isPresent();

        appRepository.deleteById(app.getId());

        assertThat(appInstanceRepository.findById(preview.getId())).isEmpty();
    }

    static long insertProjectDeployment(
        JdbcTemplate jdbcTemplate, long projectId, Environment environment, int projectVersion) {

        return AppTestFixture.insertProjectDeployment(
            jdbcTemplate, projectId, environment, "Deployment", projectVersion);
    }

    static AppInstance newAppInstance(long appId, @Nullable Long projectDeploymentId, @Nullable String hash) {
        AppInstance appInstance = new AppInstance();

        appInstance.setUuid(UUID.randomUUID()
            .toString());
        appInstance.setAppId(appId);
        appInstance.setOwnerUserId(5L);
        appInstance.setProjectDeploymentId(projectDeploymentId);
        appInstance.setHostingTarget(AppHostingTarget.VERCEL);

        if (hash != null) {
            appInstance.setSecretKeyHash(hash);
            appInstance.setSecretKeyHint(hash.substring(0, 8));
        }

        return appInstance;
    }

    private void insertAppVersion(long appId, int projectVersion) {
        jdbcTemplate.update(
            "INSERT INTO app_version (app_id, project_version, needs, created_by, created_date) " +
                "VALUES (?, ?, '{}', 'system', CURRENT_TIMESTAMP)",
            appId, projectVersion);
    }
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.ee.automation.app.config.AppIntTestConfiguration;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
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
class AppRepositoryIntTest {

    @Autowired
    private AppRepository appRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void afterEach() {
        appRepository.deleteAll();
    }

    @Test
    void savesAndReadsBackEnumsAndPortalColumns() {
        App app = newApp("crm-dashboard");

        app.setStatus(AppStatus.ACTIVE);
        app.setPortalDiscoverable(true);
        app.setIcon(new FileEntry("icon.png", "base64:///app_icons/icon.png"));

        App saved = appRepository.save(app);

        App found = appRepository.findById(saved.getId())
            .orElseThrow();

        assertThat(found.getStatus()).isEqualTo(AppStatus.ACTIVE);
        assertThat(found.getKind()).isEqualTo(AppKind.STANDALONE);
        assertThat(found.getProjectId()).isEqualTo(1L);
        assertThat(found.isPortalDiscoverable()).isTrue();
        assertThat(found.getIcon()).isEqualTo(new FileEntry("icon.png", "base64:///app_icons/icon.png"));
        assertThat(found.getCategoryId()).isNull();
        assertThat(found.getWorkspaceId()).isEqualTo(1L);
    }

    @Test
    void savesACategoryThatExists() {
        Long categoryId = jdbcTemplate.queryForObject(
            """
                INSERT INTO category (name, description, created_date, created_by, last_modified_date,
                    last_modified_by, version)
                VALUES ('Sales', null, now(), 'test', now(), 'test', 0)
                RETURNING id
                """,
            Long.class);

        try {
            App app = newApp("crm-dashboard");

            app.setCategoryId(categoryId);

            App saved = appRepository.save(app);

            assertThat(appRepository.findById(saved.getId())
                .orElseThrow()
                .getCategoryId()).isEqualTo(categoryId);

            App withMissingCategory = newApp("support-portal");

            withMissingCategory.setCategoryId(Objects.requireNonNull(categoryId) + 1000);

            assertThatThrownBy(() -> appRepository.save(withMissingCategory))
                .hasStackTraceContaining("fk_app_category");
        } finally {
            appRepository.deleteAll();

            jdbcTemplate.update("DELETE FROM category WHERE id = ?", categoryId);
        }
    }

    @Test
    void findByIdFillsTheWorkspaceOfTheProjectAndSaveDoesNotWriteIt() {
        App saved = appRepository.save(newApp("crm-dashboard"));

        App found = appRepository.findById(saved.getId())
            .orElseThrow();

        assertThat(found.getWorkspaceId()).isEqualTo(1L);

        found.setWorkspaceId(2L);
        found.setDescription("changed");

        appRepository.save(found);

        App reloaded = appRepository.findById(saved.getId())
            .orElseThrow();

        assertThat(reloaded.getDescription()).isEqualTo("changed");
        assertThat(reloaded.getWorkspaceId()).isEqualTo(1L);
    }

    @Test
    void everyFinderFillsTheWorkspaceAndTheTags() {
        Long tagId = jdbcTemplate.queryForObject(
            """
                INSERT INTO tag (name, created_date, created_by, last_modified_date, last_modified_by, version)
                VALUES ('crm', now(), 'test', now(), 'test', 0)
                RETURNING id
                """,
            Long.class);

        try {
            App app = newApp("crm-dashboard");

            app.setTagIds(List.of(Objects.requireNonNull(tagId)));

            App saved = appRepository.save(app);

            List<App> foundApps = new ArrayList<>();

            foundApps.add(
                appRepository.findById(saved.getId())
                    .orElseThrow());
            foundApps.add(
                appRepository.findByProjectIdAndUuid(1L, saved.getUuid())
                    .orElseThrow());
            foundApps.add(
                appRepository.findInDraftByProjectIdAndName(1L, "crm-dashboard")
                    .orElseThrow());
            foundApps.addAll(appRepository.findAll());
            foundApps.addAll(appRepository.findAllById(List.of(saved.getId())));
            foundApps.addAll(appRepository.findAllByProjectId(1L));
            foundApps.addAll(appRepository.findAllInDraftByProjectId(1L));
            foundApps.addAll(appRepository.findAllInDraftByWorkspaceId(1L));

            assertThat(foundApps).hasSize(8)
                .allSatisfy(foundApp -> {
                    assertThat(foundApp.getId()).isEqualTo(saved.getId());
                    assertThat(foundApp.getWorkspaceId()).isEqualTo(1L);
                    assertThat(foundApp.getTagIds()).containsExactly(tagId);
                });
        } finally {
            appRepository.deleteAll();

            jdbcTemplate.update("DELETE FROM tag WHERE id = ?", tagId);
        }
    }

    @Test
    void findsByWorkspaceAndProjectOrderedByName() {
        appRepository.save(newApp("zeta"));
        appRepository.save(newApp("alpha"));

        App otherProject = newApp("beta");

        otherProject.setProjectId(2L);

        appRepository.save(otherProject);

        assertThat(appRepository.findAllInDraftByWorkspaceId(1L)).extracting(App::getName)
            .containsExactly("alpha", "zeta");
        assertThat(appRepository.findAllInDraftByProjectId(1L)).extracting(App::getName)
            .containsExactly("alpha", "zeta");
        assertThat(appRepository.findAllInDraftByProjectId(2L)).extracting(App::getName)
            .containsExactly("beta");
    }

    @Test
    void testSameUuidInTwoProjects() {
        App saved = appRepository.save(newApp("crm-dashboard"));

        App otherProject = newApp("crm-dashboard");

        otherProject.setProjectId(2L);
        otherProject.setUuid(saved.getUuid());

        App otherSaved = appRepository.save(otherProject);

        assertThat(appRepository.findByProjectIdAndUuid(1L, saved.getUuid())).contains(saved);
        assertThat(appRepository.findByProjectIdAndUuid(2L, saved.getUuid())).contains(otherSaved);

        App sameProject = newApp("support-portal");

        sameProject.setUuid(saved.getUuid());

        assertThatThrownBy(() -> appRepository.save(sameProject)).hasStackTraceContaining("uk_app_uuid");
    }

    @Test
    void rejectsDuplicateNameInTheDraftOfAProject() {
        App removed = appRepository.save(newApp("crm-dashboard"));

        assertThatThrownBy(() -> appRepository.save(newApp("crm-dashboard")))
            .hasStackTraceContaining("uk_app_project_name");

        removed.setRemovedId(removed.getId());

        appRepository.save(removed);

        App successor = appRepository.save(newApp("crm-dashboard"));

        assertThat(appRepository.findInDraftByProjectIdAndName(1L, "crm-dashboard")).contains(successor);
        assertThat(appRepository.findAllByProjectId(1L)).containsExactly(removed, successor);
    }

    static App newApp(String name) {
        App app = new App();

        app.setUuid(UUID.randomUUID()
            .toString());
        app.setName(name);
        app.setProjectId(1L);
        app.setOwnerUserId(1L);
        app.setStatus(AppStatus.DRAFT);
        app.setKind(AppKind.STANDALONE);

        return app;
    }
}

/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;

import com.bytechef.ee.automation.app.config.AppIntTestConfiguration;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.repository.AppRepository;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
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
class AppServiceIntTest {

    @MockitoSpyBean
    private AppRepository appRepository;

    @Autowired
    private AppService appService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void afterEach() {
        appRepository.deleteAll();

        jdbcTemplate.update("DELETE FROM category WHERE name = 'Sales'");
        jdbcTemplate.update("DELETE FROM tag WHERE name IN ('crm', 'internal')");
    }

    @Test
    void testCreateStartsTheAppAsDraftWithAUuid() {
        App created = appService.create(newApp("crm"));

        App stored = appRepository.findById(created.getId())
            .orElseThrow();

        assertThat(stored.getStatus()).isEqualTo(AppStatus.DRAFT);
        assertThat(stored.getUuid()).isNotBlank();
        assertThat(stored.getWorkspaceId()).isEqualTo(1L);
        assertThat(stored.isPortalDiscoverable()).isFalse();
    }

    @Test
    void testDuplicateNameInTheSameProjectIsRejected() {
        appService.create(newApp("crm"));

        App other = newApp("crm");

        other.setProjectId(2L);

        assertThat(appService.create(other)
            .getId()).isNotNull();
        assertThatThrownBy(() -> appService.create(newApp("crm")))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AppErrorType.APP_NAME_ALREADY_EXISTS.getErrorKey()));
    }

    @Test
    void testUpdateStatusAndUpdateChangeOnlyTheirFields() {
        long id = appService.create(newApp("crm"))
            .getId();

        App suspended = appService.updateStatus(id, AppStatus.SUSPENDED);

        assertThat(suspended.getStatus()).isEqualTo(AppStatus.SUSPENDED);

        App updated = appService.update(id, "crm-renamed", "desc");

        assertThat(updated.getName()).isEqualTo("crm-renamed");
        assertThat(updated.getStatus()).isEqualTo(AppStatus.SUSPENDED);
        assertThat(appService.getApps(1L)).hasSize(1);
    }

    @Test
    void testUpdateWithNullFieldsKeepsStoredValuesAndEmptyTextClears() {
        long id = appService.create(newApp("crm"))
            .getId();

        appService.update(id, null, "desc");

        App kept = appService.update(id, null, null);

        assertThat(kept.getName()).isEqualTo("crm");
        assertThat(kept.getDescription()).isEqualTo("desc");

        App cleared = appService.update(id, null, "");

        assertThat(cleared.getDescription()).isNull();
    }

    @Test
    void testRemovedAppLeavesTheDraftAndFreesItsName() {
        App removed = appService.create(newApp("crm"));

        assertThat(removed.isInDraft()).isTrue();

        appService.removeFromDraft(removed.getId());

        App successor = appService.create(newApp("crm"));

        assertThat(appService.getApps(1L)).containsExactly(successor);
        assertThat(appService.getProjectApps(1L)).containsExactly(successor);
        assertThat(appService.getAllProjectApps(1L)).containsExactly(removed, successor);

        App stored = appService.getApp(removed.getId());

        assertThat(stored.isInDraft()).isFalse();

        appService.removeFromDraft(successor.getId());

        assertThat(appService.getApps(1L)).isEmpty();
    }

    @Test
    void testRenameToAnExistingNameIsRejectedAndRenameToOwnNameSucceeds() {
        long firstId = appService.create(newApp("crm"))
            .getId();
        long secondId = appService.create(newApp("billing"))
            .getId();

        assertThatThrownBy(() -> appService.update(secondId, "crm", null))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AppErrorType.APP_NAME_ALREADY_EXISTS.getErrorKey()));

        assertThat(appService.update(firstId, "crm", "still crm")
            .getDescription()).isEqualTo("still crm");

        assertThatThrownBy(() -> appService.update(firstId, " ", null))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testCreateRejectsANameLongerThanTheColumn() {
        assertThatThrownBy(() -> appService.create(newApp("x".repeat(257))))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AppErrorType.APP_FIELD_TOO_LONG.getErrorKey()));

        assertThat(appRepository.count()).isZero();
    }

    @Test
    void testCreateTranslatesOnlyTheNameConstraintViolationToNameAlreadyExists() {
        appService.create(newApp("crm"));

        doReturn(Optional.empty()).when(appRepository)
            .findInDraftByProjectIdAndName(anyLong(), anyString());

        assertThatThrownBy(() -> appService.create(newApp("crm")))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                exception -> assertThat(exception.getErrorKey())
                    .isEqualTo(AppErrorType.APP_NAME_ALREADY_EXISTS.getErrorKey()))
            .hasCauseInstanceOf(DataIntegrityViolationException.class);

        assertThat(appRepository.count()).isEqualTo(1);
    }

    @Test
    void testCreateRethrowsAnyOtherConstraintViolation() {
        App app = newApp("crm");

        app.setCategoryId(-1L);

        assertThatThrownBy(() -> appService.create(app))
            .isInstanceOf(DataIntegrityViolationException.class)
            .isNotInstanceOf(ConfigurationException.class);

        assertThat(appRepository.count()).isZero();
    }

    @Test
    void testGetAppFailsWithConfigurationExceptionWhenMissing() {
        assertThatThrownBy(() -> appService.getApp(-1L)).isInstanceOf(ConfigurationException.class);
    }

    @Test
    void testUpdateIconStoresAndClearsTheFileEntry() {
        long id = appService.create(newApp("crm"))
            .getId();
        FileEntry icon = new FileEntry("icon.png", "base64:///app_icons/icon.png");

        assertThat(appService.updateIcon(id, icon)
            .getIcon()).isEqualTo(icon);
        assertThat(appRepository.findById(id)
            .orElseThrow()
            .getIcon()).isEqualTo(icon);

        appService.updateIcon(id, null);

        assertThat(appRepository.findById(id)
            .orElseThrow()
            .getIcon()).isNull();
    }

    @Test
    void testUpdateCategoryStoresAndClearsTheCategory() {
        long id = appService.create(newApp("crm"))
            .getId();

        jdbcTemplate.update(
            "INSERT INTO category (name, created_date, created_by, last_modified_date, last_modified_by, version) " +
                "VALUES ('Sales', CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP, 'admin', 0)");

        Long categoryId = jdbcTemplate.queryForObject("SELECT id FROM category WHERE name = 'Sales'", Long.class);

        assertThat(appService.updateCategory(id, categoryId)
            .getCategoryId()).isEqualTo(categoryId);
        assertThat(appService.getApp(id)
            .getCategoryId()).isEqualTo(categoryId);

        appService.updateCategory(id, null);

        assertThat(appService.getApp(id)
            .getCategoryId()).isNull();
    }

    @Test
    void testUpdateTagsReplacesTheTagsAndKeepsThemAcrossOtherUpdates() {
        long id = appService.create(newApp("crm"))
            .getId();

        long crmTagId = insertTag("crm");
        long internalTagId = insertTag("internal");

        assertThat(appService.updateTags(id, List.of(internalTagId, crmTagId))
            .getTagIds()).containsExactly(Math.min(crmTagId, internalTagId), Math.max(crmTagId, internalTagId));

        appService.update(id, "crm-renamed", null);

        assertThat(appService.getApp(id)
            .getTagIds()).containsExactlyInAnyOrder(crmTagId, internalTagId);

        appService.updateTags(id, List.of(crmTagId));

        assertThat(appService.getApp(id)
            .getTagIds()).containsExactly(crmTagId);

        appService.updateTags(id, List.of());

        assertThat(appService.getApp(id)
            .getTagIds()).isEmpty();
    }

    @Test
    void testUpdatePortalDiscoverableChangesOnlyThatFlag() {
        long id = appService.create(newApp("crm"))
            .getId();

        App updated = appService.updatePortalDiscoverable(id, true);

        assertThat(updated.isPortalDiscoverable()).isTrue();
        assertThat(updated.getName()).isEqualTo("crm");
        assertThat(updated.getStatus()).isEqualTo(AppStatus.DRAFT);
        assertThat(appService.getApp(id)
            .isPortalDiscoverable()).isTrue();

        appService.updatePortalDiscoverable(id, false);

        assertThat(appService.getApp(id)
            .isPortalDiscoverable()).isFalse();
    }

    private long insertTag(String name) {
        jdbcTemplate.update(
            "INSERT INTO tag (name, created_date, created_by, last_modified_date, last_modified_by, version) " +
                "VALUES (?, CURRENT_TIMESTAMP, 'admin', CURRENT_TIMESTAMP, 'admin', 0)",
            name);

        Long tagId = jdbcTemplate.queryForObject("SELECT id FROM tag WHERE name = ?", Long.class, name);

        return tagId == null ? 0 : tagId;
    }

    private static App newApp(String name) {
        App app = new App();

        app.setName(name);
        app.setProjectId(1L);
        app.setOwnerUserId(1L);

        return app;
    }
}

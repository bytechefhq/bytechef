/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.automation.app.config.AppIntTestConfiguration;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppPreviewMessageType;
import com.bytechef.ee.automation.app.repository.AppRepository;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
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
 *
 * @author Ivica Cardic
 */
@ActiveProfiles("testint")
@SpringBootTest(classes = AppIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class AppPreviewMessageServiceIntTest {

    private static final Duration LIFETIME = Duration.ofHours(1);
    private static final Instant NOW = Instant.parse("2026-12-31T10:00:00Z");
    private static final String OTHER_SOURCE_HASH = "b".repeat(64);
    private static final String SOURCE_HASH = "a".repeat(64);

    @Autowired
    private AppPreviewMessageService appPreviewMessageService;

    @Autowired
    private AppRepository appRepository;

    @Autowired
    private AppService appService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long appId;
    private long otherUserId;
    private long userId;

    @BeforeEach
    void beforeEach() {
        userId = insertUser("ana@example.com");
        otherUserId = insertUser("ben@example.com");

        App app = new App();

        app.setName("preview");
        app.setOwnerUserId(1L);
        app.setProjectId(1L);

        App createdApp = appService.create(app);

        appId = createdApp.getId();
    }

    @AfterEach
    void afterEach() {
        appRepository.deleteAll();

        jdbcTemplate.update("DELETE FROM \"user\" WHERE login IN ('ana@example.com', 'ben@example.com')");
    }

    @Test
    void testTheNewestMessageReplacesTheOneBefore() {
        save(SOURCE_HASH, "first", true, NOW);
        save(SOURCE_HASH, "second", false, NOW.plusSeconds(1));

        assertThat(fetch(userId, SOURCE_HASH, NOW)).contains("second");

        save(OTHER_SOURCE_HASH, "third", false, NOW.plusSeconds(2));

        assertThat(fetch(userId, SOURCE_HASH, NOW)).isEmpty();
        assertThat(fetch(userId, OTHER_SOURCE_HASH, NOW)).contains("third");
        assertThat(count()).isEqualTo(1);
    }

    @Test
    void testAMessageBelongsToOnePerson() {
        save(SOURCE_HASH, "first", false, NOW);

        assertThat(fetch(otherUserId, SOURCE_HASH, NOW)).isEmpty();
    }

    @Test
    void testAnOldMessageIsNotReturned() {
        save(SOURCE_HASH, "first", false, NOW);

        assertThat(fetch(userId, SOURCE_HASH, NOW.plus(Duration.ofMinutes(59)))).contains("first");
        assertThat(fetch(userId, SOURCE_HASH, NOW.plus(LIFETIME))).isEmpty();
    }

    @Test
    void testErrorsOfTheSameSourceAreKept() {
        saveUnlessErrors(SOURCE_HASH, "asking", NOW);

        assertThat(fetch(userId, SOURCE_HASH, NOW)).contains("asking");

        save(SOURCE_HASH, "errors", true, NOW);
        saveUnlessErrors(SOURCE_HASH, "asking", NOW.plusSeconds(1));

        assertThat(fetch(userId, SOURCE_HASH, NOW)).contains("errors");

        saveUnlessErrors(OTHER_SOURCE_HASH, "other", NOW.plusSeconds(2));

        assertThat(fetch(userId, OTHER_SOURCE_HASH, NOW)).contains("other");
    }

    @Test
    void testErrorsThatAreTooOldAreReplaced() {
        save(SOURCE_HASH, "errors", true, NOW);
        saveUnlessErrors(SOURCE_HASH, "asking", NOW.plus(LIFETIME));

        assertThat(fetch(userId, SOURCE_HASH, NOW.plus(LIFETIME))).contains("asking");
    }

    @Test
    void testDeleteMessages() {
        save(SOURCE_HASH, "first", false, NOW);

        assertThat(appPreviewMessageService.deleteMessages(NOW)).isZero();
        assertThat(appPreviewMessageService.deleteMessages(NOW.plusSeconds(1))).isEqualTo(1);
        assertThat(count()).isZero();
    }

    @Test
    void testMessagesGoWithTheirAppAndTheirPerson() {
        save(SOURCE_HASH, "first", false, NOW);

        jdbcTemplate.update("DELETE FROM \"user\" WHERE id = ?", userId);

        assertThat(count()).isZero();

        appPreviewMessageService.saveMessage(
            appId, otherUserId, AppPreviewMessageType.REPORT, SOURCE_HASH, "second", false, NOW);

        appRepository.deleteAll();

        assertThat(count()).isZero();
    }

    @Test
    void testDeleteMessageLeavesOtherTypesAndPersons() {
        save(SOURCE_HASH, "report", false, NOW);

        for (long personId : new long[] {
            userId, otherUserId
        }) {
            appPreviewMessageService.saveMessage(
                appId, personId, AppPreviewMessageType.SELECTION, SOURCE_HASH, "selection", false, NOW);
        }

        appPreviewMessageService.deleteMessage(appId, userId, AppPreviewMessageType.SELECTION);

        assertThat(count()).isEqualTo(2);
        assertThat(fetch(userId, SOURCE_HASH, NOW)).contains("report");
        assertThat(
            appPreviewMessageService.fetchContent(
                appId, otherUserId, AppPreviewMessageType.SELECTION, SOURCE_HASH, NOW.minus(LIFETIME)))
                    .contains("selection");
    }

    @Test
    void testTheLatestMessageOfSeveralTypesIsReturned() {
        Set<AppPreviewMessageType> types = Set.of(AppPreviewMessageType.REPORT, AppPreviewMessageType.VIEW_REPORT);

        assertThat(fetchLatest(types, SOURCE_HASH)).isEmpty();

        save(SOURCE_HASH, "report", false, NOW);

        appPreviewMessageService.saveMessage(
            appId, userId, AppPreviewMessageType.VIEW_REPORT, SOURCE_HASH, "view", true, NOW.plusSeconds(1));
        appPreviewMessageService.saveMessage(
            appId, userId, AppPreviewMessageType.SELECTION, SOURCE_HASH, "selection", false, NOW.plusSeconds(2));

        assertThat(fetch(userId, SOURCE_HASH, NOW)).contains("report");
        assertThat(fetchLatest(types, SOURCE_HASH)).contains("view");

        save(SOURCE_HASH, "newer report", false, NOW.plusSeconds(3));

        assertThat(fetchLatest(types, SOURCE_HASH)).contains("newer report");
        assertThat(fetchLatest(types, OTHER_SOURCE_HASH)).isEmpty();
    }

    private int count() {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM app_preview_message", Integer.class);

        return count == null ? 0 : count;
    }

    private Optional<String> fetch(long personId, String sourceHash, Instant now) {
        return appPreviewMessageService.fetchContent(
            appId, personId, AppPreviewMessageType.REPORT, sourceHash, now.minus(LIFETIME));
    }

    private Optional<String> fetchLatest(Set<AppPreviewMessageType> types, String sourceHash) {
        return appPreviewMessageService.fetchLatestContent(appId, userId, types, sourceHash, NOW.minus(LIFETIME));
    }

    private void save(String sourceHash, String content, boolean withErrors, Instant createdDate) {
        appPreviewMessageService.saveMessage(
            appId, userId, AppPreviewMessageType.REPORT, sourceHash, content, withErrors, createdDate);
    }

    private void saveUnlessErrors(String sourceHash, String content, Instant createdDate) {
        appPreviewMessageService.saveMessageUnlessErrors(
            appId, userId, AppPreviewMessageType.REPORT, sourceHash, content, createdDate,
            createdDate.minus(LIFETIME));
    }

    private long insertUser(String login) {
        Long id = jdbcTemplate.queryForObject(
            """
                INSERT INTO "user" (login, password_hash, activated, created_by, created_date, last_modified_date, uuid)
                     VALUES (?, 'hash', true, 'system', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, gen_random_uuid())
                  RETURNING id
                """,
            Long.class, login);

        return Objects.requireNonNull(id);
    }
}

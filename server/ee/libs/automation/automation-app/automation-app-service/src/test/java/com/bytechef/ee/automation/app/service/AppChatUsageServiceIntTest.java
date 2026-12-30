/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.automation.app.AppTestFixture;
import com.bytechef.ee.automation.app.config.AppIntTestConfiguration;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.repository.AppRepository;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.LocalDate;
import java.util.Objects;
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
class AppChatUsageServiceIntTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 30);
    private static final LocalDate YESTERDAY = LocalDate.of(2026, 12, 29);

    @Autowired
    private AppChatUsageService appChatUsageService;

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

    private long appInstanceId;
    private long otherAppInstanceId;
    private long otherUserId;
    private long userId;

    @BeforeEach
    void beforeEach() {
        userId = insertUser("ana@example.com");
        otherUserId = insertUser("ben@example.com");

        App app = new App();

        app.setName("chat");
        app.setOwnerUserId(1L);
        app.setProjectId(1L);

        App createdApp = appService.create(app);

        appInstanceId = insertAppInstance(createdApp.getId());
        otherAppInstanceId = insertAppInstance(createdApp.getId());
    }

    @AfterEach
    void afterEach() {
        appRepository.deleteAll();

        jdbcTemplate.update("DELETE FROM \"user\" WHERE login IN ('ana@example.com', 'ben@example.com')");
    }

    @Test
    void testIncrementCountsPerPersonAndDay() {
        assertThat(appChatUsageService.increment(userId, appInstanceId, TODAY)).isEqualTo(1);
        assertThat(appChatUsageService.increment(userId, appInstanceId, TODAY)).isEqualTo(2);
        assertThat(appChatUsageService.increment(userId, appInstanceId, YESTERDAY)).isEqualTo(1);
        assertThat(appChatUsageService.increment(otherUserId, appInstanceId, TODAY)).isEqualTo(1);
        assertThat(appChatUsageService.increment(userId, otherAppInstanceId, TODAY)).isEqualTo(1);
    }

    @Test
    void testTotalSumsAllPeople() {
        appChatUsageService.increment(userId, appInstanceId, TODAY);
        appChatUsageService.increment(userId, appInstanceId, TODAY);
        appChatUsageService.increment(otherUserId, appInstanceId, TODAY);
        appChatUsageService.increment(otherUserId, appInstanceId, YESTERDAY);
        appChatUsageService.increment(userId, otherAppInstanceId, TODAY);

        assertThat(appChatUsageService.getTotal(appInstanceId, TODAY)).isEqualTo(3);
        assertThat(appChatUsageService.getTotal(appInstanceId, TODAY.plusDays(1))).isZero();
    }

    @Test
    void testDeleteUsagesKeepsTheGivenDay() {
        appChatUsageService.increment(userId, appInstanceId, TODAY);
        appChatUsageService.increment(userId, appInstanceId, YESTERDAY);

        assertThat(appChatUsageService.deleteUsages(TODAY)).isEqualTo(1);
        assertThat(appChatUsageService.getTotal(appInstanceId, TODAY)).isEqualTo(1);
        assertThat(appChatUsageService.getTotal(appInstanceId, YESTERDAY)).isZero();
    }

    private long insertAppInstance(long appId) {
        AppTestFixture appTestFixture = new AppTestFixture(
            appInstanceService, appService, appVersionService, jdbcTemplate);

        AppInstance appInstance = appTestFixture.insertAppInstance(
            appId, Environment.PRODUCTION, AppHostingTarget.BYTECHEF);

        return appInstance.getId();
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

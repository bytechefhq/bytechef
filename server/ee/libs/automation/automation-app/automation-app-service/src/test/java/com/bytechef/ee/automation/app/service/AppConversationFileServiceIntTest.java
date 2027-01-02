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
import com.bytechef.ee.automation.app.domain.AppConversation;
import com.bytechef.ee.automation.app.domain.AppConversationFile;
import com.bytechef.ee.automation.app.domain.AppConversationFileInfo;
import com.bytechef.ee.automation.app.domain.AppConversationFileType;
import com.bytechef.ee.automation.app.domain.AppConversationMessage;
import com.bytechef.ee.automation.app.domain.AppConversationMessageState;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.repository.AppRepository;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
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
class AppConversationFileServiceIntTest {

    private static final String AGENT_KEY = "support";
    private static final String AGENT_WORKFLOW_UUID = "5f0c2a7e-0000-4000-8000-000000000001";
    private static final long WORKSPACE_ID = 77L;

    @Autowired
    private AppAgentService appAgentService;

    @Autowired
    private AppConversationFileService appConversationFileService;

    @Autowired
    private AppConversationService appConversationService;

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
    private AppConversation appConversation;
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
        appConversation = createConversation(userId, AGENT_WORKFLOW_UUID);
    }

    @AfterEach
    void afterEach() {
        jdbcTemplate.update("DELETE FROM app_conversation_file");
        jdbcTemplate.update("DELETE FROM app_conversation");

        appRepository.deleteAll();

        jdbcTemplate.update("DELETE FROM \"user\" WHERE login IN ('ana@example.com', 'ben@example.com')");
    }

    @Test
    void testFilesAreSentOnceAndOnlyByTheirOwner() {
        AppConversationFile firstFile = createFile(userId, "a.png");
        AppConversationFile secondFile = createFile(userId, "b.csv");
        AppConversationFile otherFile = createFile(otherUserId, "c.csv");
        long messageId = startAnswer();

        List<String> publicIds = List.of(
            firstFile.getPublicId(), secondFile.getPublicId(), otherFile.getPublicId());

        assertThat(appConversationFileService.getUnsentFilesOfPerson(appInstanceId, userId)).hasSize(2);
        assertThat(appConversationFileService.send(publicIds, messageId, appInstanceId, userId)).isEqualTo(2);
        assertThat(appConversationFileService.send(publicIds, messageId, appInstanceId, userId)).isZero();
        assertThat(appConversationFileService.getUnsentFilesOfPerson(appInstanceId, userId)).isEmpty();
        assertThat(appConversationFileService.getUnsentFilesOfPerson(appInstanceId, otherUserId)).hasSize(1);
        assertThat(appConversationFileService.getMessageFiles(messageId)).containsExactly(firstFile, secondFile);
        assertThat(appConversationFileService.getConversationFiles(appConversation.getId(), 0, 10))
            .containsExactly(firstFile, secondFile);
        assertThat(appConversationFileService.getConversationFiles(appConversation.getId(), firstFile.getId(), 10))
            .containsExactly(secondFile);
        assertThat(appConversationFileService.getFileInfos(List.of(messageId)))
            .containsExactly(
                new AppConversationFileInfo(firstFile.getPublicId(), messageId, "a.png", 3, 1),
                new AppConversationFileInfo(secondFile.getPublicId(), messageId, "b.csv", 3, 1));
    }

    @Test
    void testFileIsReadOnlyByItsOwner() {
        AppConversationFile file = createFile(userId, "a.png");

        assertThat(appConversationFileService.fetchFile(file.getPublicId(), appInstanceId, userId)).contains(file);
        assertThat(appConversationFileService.fetchFile(file.getPublicId(), appInstanceId, otherUserId)).isEmpty();
        assertThat(appConversationFileService.fetchFile(file.getPublicId(), appInstanceId + 1, userId)).isEmpty();
    }

    @Test
    void testSentFileIsNotDeletedAsUnsent() {
        AppConversationFile sentFile = createFile(userId, "a.png");
        AppConversationFile unsentFile = createFile(userId, "b.png");

        appConversationFileService.send(List.of(sentFile.getPublicId()), startAnswer(), appInstanceId, userId);

        assertThat(appConversationFileService.deleteUnsent(sentFile.getId())).isFalse();
        assertThat(appConversationFileService.deleteUnsent(unsentFile.getId())).isTrue();
        assertThat(appConversationFileService.deleteUnsent(unsentFile.getId())).isFalse();
    }

    @Test
    void testCopiesOfTheRunAreFoundUntilTheyAreCleared() {
        AppConversationFile file = createFile(userId, "a.png");

        appConversationFileService.send(List.of(file.getPublicId()), startAnswer(), appInstanceId, userId);

        FileEntry runFile = new FileEntry("a.png", "png", "image/png", "file:///temp/run");

        appConversationFileService.updateRunFile(file.getId(), runFile);

        assertThat(appConversationFileService.getRunFiles(appConversation.getId(), Long.MAX_VALUE))
            .extracting(AppConversationFile::getRunFile)
            .containsExactly(runFile);
        assertThat(appConversationFileService.getRunFiles(appConversation.getId(), 1)).isEmpty();
        assertThat(appConversationFileService.getFinishedRunFiles(0, 10)).isEmpty();

        for (AppConversationMessage answer : appConversationService.getRunningAnswers()) {
            appConversationService.finishAnswer(answer.getId(), AppConversationMessageState.FAILED);
        }

        assertThat(appConversationFileService.getFinishedRunFiles(0, 10)).containsExactly(file);

        appConversationFileService.updateRunFile(file.getId(), null);

        assertThat(appConversationFileService.getRunFiles(appConversation.getId(), Long.MAX_VALUE)).isEmpty();
        assertThat(appConversationFileService.getFinishedRunFiles(0, 10)).isEmpty();
    }

    @Test
    void testFilesWithoutMessageAreUnsent() {
        AppConversationFile sentFile = createFile(userId, "a.png");
        AppConversationFile unsentFile = createFile(userId, "b.png");
        Instant later = Instant.now()
            .plusSeconds(60);

        appConversationFileService.send(List.of(sentFile.getPublicId()), startAnswer(), appInstanceId, userId);

        assertThat(appConversationFileService.getUnsentFiles(later, 0, 10)).containsExactly(unsentFile);
        assertThat(appConversationFileService.getUnsentFiles(later.minusSeconds(3600), 0, 10)).isEmpty();

        appConversationService.deleteMessages(appConversation.getId());

        assertThat(appConversationFileService.getUnsentFiles(later, 0, 10)).containsExactly(sentFile, unsentFile);
        assertThat(appConversationFileService.getUnsentFiles(later, 0, 1)).containsExactly(sentFile);
        assertThat(appConversationFileService.getUnsentFiles(later, sentFile.getId(), 10)).containsExactly(unsentFile);
    }

    @Test
    void testTotalSizeIsOfOneWorkspaceAndEnvironment() {
        createFile(userId, "a.png");
        createFile(otherUserId, "b.png");

        assertThat(appConversationFileService.getTotalSize(WORKSPACE_ID, 0)).isEqualTo(6);
        assertThat(appConversationFileService.getTotalSize(WORKSPACE_ID, 1)).isZero();
        assertThat(appConversationFileService.getTotalSize(WORKSPACE_ID + 1, 0)).isZero();
    }

    private AppConversation createConversation(long conversationUserId, String agentWorkflowUuid) {
        return appConversationService.getOrCreateConversation(
            newConversation(newUuid(), conversationUserId, agentWorkflowUuid));
    }

    private AppConversationFile createFile(long ownerId, String name) {
        AppConversationFile file = new AppConversationFile();

        file.setAppInstanceId(appInstanceId);
        file.setEnvironment(0);
        file.setFile(new FileEntry(name, "png", "image/png", "file:///app_chat_files/" + name));
        file.setName(name);
        file.setPublicId(newUuid());
        file.setSize(3);
        file.setType(AppConversationFileType.PNG);
        file.setUserId(ownerId);
        file.setWorkspaceId(WORKSPACE_ID);

        return appConversationFileService.create(file);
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

    private AppConversation newConversation(String publicId, long conversationUserId, String agentWorkflowUuid) {
        AppConversation appConversation = new AppConversation();

        appConversation.setAgentKey(AGENT_KEY);
        appConversation.setAgentWorkflowUuid(agentWorkflowUuid);
        appConversation.setAppInstanceId(appInstanceId);
        appConversation.setLastMessageDate(Instant.now());
        appConversation.setMemoryId(newUuid());
        appConversation.setPublicId(publicId);
        appConversation.setUserId(conversationUserId);

        return appConversation;
    }

    private static String newUuid() {
        return String.valueOf(UUID.randomUUID());
    }

    private long startAnswer() {
        appConversationService.startAnswer(appConversation.getId(), newUuid(), "Hello");

        List<AppConversationMessage> messages = appConversationService.getMessages(appConversation.getId(), 2);

        AppConversationMessage question = messages.getFirst();

        return question.getId();
    }
}

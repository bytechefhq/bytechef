/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.bytechef.ee.ai.hub.agent.InFlightAiHubRunRegistry;
import com.bytechef.ee.ai.hub.agent.WebhookResumeRegistry;
import com.bytechef.ee.ai.hub.config.AiHubIntTestConfiguration;
import com.bytechef.ee.ai.hub.consent.AiHubToolChangeConsentsImpl;
import com.bytechef.ee.ai.hub.domain.AiHubChat;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifact;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactAction;
import com.bytechef.ee.ai.hub.domain.AiHubChatArtifactType;
import com.bytechef.ee.ai.hub.domain.AiHubChatChangeConsent;
import com.bytechef.ee.ai.hub.domain.AiHubChatStatus;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.repository.AiHubChatArtifactRepository;
import com.bytechef.ee.ai.hub.repository.AiHubChatChangeConsentRepository;
import com.bytechef.ee.ai.hub.repository.AiHubChatRepository;
import com.bytechef.ee.ai.hub.repository.AiHubToolApprovalRepository;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.time.LocalDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = {
        AiHubIntTestConfiguration.class, AiHubChatChangeConsentServiceIntTest.ChangeConsentServiceConfiguration.class
    },
    properties = {
        "bytechef.edition=ee", "spring.liquibase.change-log=classpath:config/liquibase/ai-hub-testint.xml",
        "spring.liquibase.contexts=configuration"
    })
@Import(PostgreSQLContainerConfiguration.class)
public class AiHubChatChangeConsentServiceIntTest {

    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 1, 1, 0, 0);
    private static final String OTHER_THREAD_ID = "thread-2";
    private static final String SERVICE_REPOSITORY = "serviceRepository";
    private static final String THREAD_ID = "thread-1";
    private static final long USER_ID = 3L;
    private static final long WORKSPACE_ID = 7L;

    @Autowired
    private AiHubChatArtifactRepository aiHubChatArtifactRepository;

    @Autowired
    private AiHubChatChangeConsentRepository aiHubChatChangeConsentRepository;

    @Autowired
    private AiHubChatChangeConsentService aiHubChatChangeConsentService;

    @Autowired
    private AiHubChatRepository aiHubChatRepository;

    @Autowired
    private AiHubToolApprovalRepository aiHubToolApprovalRepository;

    @Autowired
    @Qualifier(SERVICE_REPOSITORY)
    private AiHubChatChangeConsentRepository serviceRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private AiHubChat aiHubChat;
    private AiHubChatServiceImpl aiHubChatService;
    private AiHubChat otherChat;
    private AiHubToolChangeConsentsImpl toolChangeConsents;

    @BeforeEach
    public void beforeEach() {
        reset(serviceRepository);

        aiHubChatService = new AiHubChatServiceImpl(
            aiHubChatRepository, new AiHubToolApprovalServiceImpl(aiHubToolApprovalRepository),
            new AiHubSessionMemory(InMemorySessionRepository.builder()
                .build(), null),
            new InFlightAiHubRunRegistry(), transactionManager, mock(WebhookResumeRegistry.class),
            mock(ApplicationEventPublisher.class));

        toolChangeConsents = new AiHubToolChangeConsentsImpl(aiHubChatChangeConsentService, aiHubChatService);

        aiHubChat = aiHubChatRepository.save(newChat(THREAD_ID));
        otherChat = aiHubChatRepository.save(newChat(OTHER_THREAD_ID));
    }

    @AfterEach
    public void afterEach() {
        aiHubChatChangeConsentRepository.deleteAll();
        aiHubChatArtifactRepository.deleteAll();
        aiHubChatRepository.deleteAll();
    }

    @Test
    public void testAConsentCountsForItsChatAndResourceOnly() {
        assertThat(toolChangeConsents.isChangeAllowed(THREAD_ID, USER_ID, "APP", "5")).isFalse();
        assertThat(toolChangeConsents.allowChange(THREAD_ID, USER_ID, "APP", "5")).isTrue();
        assertThat(toolChangeConsents.isChangeAllowed(THREAD_ID, USER_ID, "APP", "5")).isTrue();

        assertThat(toolChangeConsents.isChangeAllowed(OTHER_THREAD_ID, USER_ID, "APP", "5")).isFalse();
        assertThat(toolChangeConsents.isChangeAllowed(THREAD_ID, USER_ID + 1, "APP", "5")).isFalse();
        assertThat(toolChangeConsents.isChangeAllowed(THREAD_ID, USER_ID, "APP", "6")).isFalse();
        assertThat(toolChangeConsents.isChangeAllowed(THREAD_ID, USER_ID, "PROJECT", "5")).isFalse();
    }

    @Test
    public void testAConsentIsStoredOnceWithItsAuthor() {
        assertThat(toolChangeConsents.allowChange(THREAD_ID, USER_ID, "APP", "5")).isTrue();
        assertThat(toolChangeConsents.allowChange(THREAD_ID, USER_ID, "APP", "5")).isTrue();

        assertThat(aiHubChatChangeConsentRepository.findAll()).singleElement()
            .satisfies(consent -> {
                assertThat(consent.getId()).isGreaterThanOrEqualTo(1050);
                assertThat(consent.getChatId()).isEqualTo(aiHubChat.getId());
                assertThat(consent.getCreatedBy()).isNotBlank();
                assertThat(consent.getCreatedDate()).isNotNull();
            });

        AiHubChatChangeConsent duplicate = new AiHubChatChangeConsent(aiHubChat.getId(), "APP", "5");

        assertThatThrownBy(() -> aiHubChatChangeConsentRepository.save(duplicate))
            .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    public void testTwoConsentsAtTheSameTimeAreBothAllowedAndStoredOnce() throws Exception {
        CountDownLatch readLatch = new CountDownLatch(2);

        doAnswer(invocation -> {
            boolean allowed = aiHubChatChangeConsentRepository.existsByChatIdAndResourceTypeAndResourceId(
                aiHubChat.getId(), "APP", "5");

            readLatch.countDown();

            assertThat(readLatch.await(10, TimeUnit.SECONDS)).isTrue();

            return allowed;
        }).when(serviceRepository)
            .existsByChatIdAndResourceTypeAndResourceId(aiHubChat.getId(), "APP", "5");

        try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
            Future<Boolean> firstFuture = executorService.submit(
                () -> toolChangeConsents.allowChange(THREAD_ID, USER_ID, "APP", "5"));
            Future<Boolean> secondFuture = executorService.submit(
                () -> toolChangeConsents.allowChange(THREAD_ID, USER_ID, "APP", "5"));

            assertThat(firstFuture.get(30, TimeUnit.SECONDS)).isTrue();
            assertThat(secondFuture.get(30, TimeUnit.SECONDS)).isTrue();
        }

        verify(serviceRepository, times(2)).save(any());

        assertThat(aiHubChatChangeConsentRepository.findAll()).hasSize(1);
        assertThat(toolChangeConsents.isChangeAllowed(THREAD_ID, USER_ID, "APP", "5")).isTrue();
    }

    @Test
    public void testAConsentThatIsAlreadyStoredKeepsTheTransactionOfTheCaller() {
        toolChangeConsents.allowChange(THREAD_ID, USER_ID, "APP", "5");

        doReturn(false, true)
            .when(serviceRepository)
            .existsByChatIdAndResourceTypeAndResourceId(aiHubChat.getId(), "APP", "5");

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        Boolean allowed = transactionTemplate.execute(transactionStatus -> {
            aiHubChatArtifactRepository.save(newArtifact(AiHubChatArtifactAction.CREATED));

            return toolChangeConsents.allowChange(THREAD_ID, USER_ID, "APP", "5");
        });

        assertThat(allowed).isTrue();
        assertThat(aiHubChatArtifactRepository.findAll()).hasSize(1);
        assertThat(aiHubChatChangeConsentRepository.findAll()).hasSize(1);
    }

    @Test
    public void testAnArtifactOfTheAppAllowsNothing() {
        for (AiHubChatArtifactAction action : AiHubChatArtifactAction.values()) {
            aiHubChatArtifactRepository.save(newArtifact(action));

            assertThat(toolChangeConsents.isChangeAllowed(THREAD_ID, USER_ID, "APP", "5")).isFalse();
        }
    }

    @Test
    public void testDeletingAChatRemovesItsConsents() {
        toolChangeConsents.allowChange(THREAD_ID, USER_ID, "APP", "5");
        toolChangeConsents.allowChange(OTHER_THREAD_ID, USER_ID, "APP", "5");

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate.executeWithoutResult(
            transactionStatus -> aiHubChatService.delete(aiHubChat.getId(), WORKSPACE_ID));

        assertThat(aiHubChatChangeConsentRepository.findAll()).singleElement()
            .satisfies(consent -> assertThat(consent.getChatId()).isEqualTo(otherChat.getId()));
    }

    private AiHubChatArtifact newArtifact(AiHubChatArtifactAction action) {
        AiHubChatArtifact aiHubChatArtifact = new AiHubChatArtifact();

        aiHubChatArtifact.setChatId(aiHubChat.getId());
        aiHubChatArtifact.setType(AiHubChatArtifactType.APP);
        aiHubChatArtifact.setAction(action);
        aiHubChatArtifact.setArtifactId("5");
        aiHubChatArtifact.setArtifactName("Requests");
        aiHubChatArtifact.setCreatedAt(CREATED_AT);

        return aiHubChatArtifact;
    }

    private static AiHubChat newChat(String threadId) {
        AiHubChat aiHubChat = new AiHubChat(USER_ID);

        aiHubChat.setThreadId(threadId);
        aiHubChat.setStatus(AiHubChatStatus.ACTIVE);
        aiHubChat.setCreatedAt(CREATED_AT);
        aiHubChat.setUpdatedAt(CREATED_AT);
        aiHubChat.setWorkspaceId(WORKSPACE_ID);

        return aiHubChat;
    }

    @TestConfiguration
    @EnableTransactionManagement
    static class ChangeConsentServiceConfiguration {

        @Bean
        AiHubChatChangeConsentService aiHubChatChangeConsentService(
            @Qualifier(SERVICE_REPOSITORY) AiHubChatChangeConsentRepository serviceRepository) {

            return new AiHubChatChangeConsentServiceImpl(serviceRepository);
        }

        @Bean(name = SERVICE_REPOSITORY, defaultCandidate = false)
        AiHubChatChangeConsentRepository serviceRepository(
            AiHubChatChangeConsentRepository aiHubChatChangeConsentRepository) {

            return mock(AiHubChatChangeConsentRepository.class, delegatesTo(aiHubChatChangeConsentRepository));
        }
    }
}

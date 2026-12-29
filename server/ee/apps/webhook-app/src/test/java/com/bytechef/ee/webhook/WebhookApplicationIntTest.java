/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.webhook;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.embedded.webhook.facade.AppEventTriggerFacade;
import com.bytechef.ee.embedded.workflow.execution.facade.AppEventDispatchFacade;
import com.bytechef.ee.platform.openquestion.remote.client.service.RemoteOpenQuestionServiceClient;
import com.bytechef.message.broker.MessageBroker;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import com.bytechef.platform.webhook.web.rest.handler.SlackTypedAnswerHandler;
import com.bytechef.platform.webhook.web.rest.handler.TelegramTypedAnswerHandler;
import com.bytechef.platform.webhook.web.rest.handler.WhatsAppTypedAnswerHandler;
import com.bytechef.platform.workflow.execution.token.ApprovalTokens;
import com.bytechef.test.config.testcontainers.RabbitMqContainerConfiguration;
import com.bytechef.test.config.testcontainers.RedisContainerConfiguration;
import java.util.Collection;
import java.util.Map;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.audit.AuditEventRepository;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.test.context.TestPropertySource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Import(RedisContainerConfiguration.class)
@SpringBootTest(classes = WebhookApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class WebhookApplicationIntTest {

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private ApprovalTokens approvalTokens;

    @Autowired
    private ObjectProvider<AuditEventRepository> auditEventRepositoryProvider;

    @Autowired
    private Environment environment;

    @Test
    void testAppEventsAreDispatchedByExecutionApp() {
        Map<String, AppEventDispatchFacade> appEventDispatchFacadeMap = applicationContext.getBeansOfType(
            AppEventDispatchFacade.class);

        Collection<AppEventDispatchFacade> appEventDispatchFacades = appEventDispatchFacadeMap.values();

        assertThat(appEventDispatchFacades)
            .extracting(appEventDispatchFacade -> AopUtils.getTargetClass(appEventDispatchFacade)
                .getName())
            .containsExactly(
                "com.bytechef.ee.embedded.workflow.execution.remote.client.facade.RemoteAppEventDispatchFacadeClient");
        assertThat(applicationContext.getBeanNamesForType(AppEventTriggerFacade.class)).hasSize(1);
        assertThat(environment.getProperty("spring.datasource.url")).isNull();
    }

    @Test
    void testApprovalLinksCanBeSigned() {
        assertThat(approvalTokens.toSignedTokenIfConfigured("resume-id")).isPresent();
    }

    @Test
    void testAuditEventsAreSentToExecutionApp() {
        AuditEventRepository auditEventRepository = auditEventRepositoryProvider.getIfAvailable();

        assertThat(auditEventRepository).isNotNull();

        Class<?> auditEventRepositoryClass = AopUtils.getTargetClass(auditEventRepository);

        assertThat(auditEventRepositoryClass.getName()).isEqualTo(
            "com.bytechef.ee.platform.audit.remote.client.RemoteAuditEventRepositoryClient");
    }

    @Test
    public void testContextLoads() {
    }

    @Test
    public void testSharedAndAppConfigurationLoad() {
        assertThat(environment.getProperty("spring.task.execution.thread-name-prefix")).isEqualTo("webhook-app-task-");
        assertThat(environment.getProperty("docs.documentation-url")).isEqualTo("https://docs.bytechef.io");
    }

    @Test
    public void testOpenQuestionsAreReadFromTheExecutionApp() {
        assertThat(applicationContext.getBean(OpenQuestionService.class))
            .isInstanceOf(RemoteOpenQuestionServiceClient.class);
    }

    @Test
    public void testTypedSlackAnswersAreHandled() {
        assertThat(applicationContext.getBeansOfType(SlackTypedAnswerHandler.class)).hasSize(1);
    }

    @Test
    public void testTypedTelegramAnswersAreHandled() {
        assertThat(applicationContext.getBeansOfType(TelegramTypedAnswerHandler.class)).hasSize(1);
    }

    @Test
    public void testTypedWhatsAppAnswersAreHandled() {
        assertThat(applicationContext.getBeansOfType(WhatsAppTypedAnswerHandler.class)).hasSize(1);
    }

    @Nested
    @Import(RabbitMqContainerConfiguration.class)
    @TestPropertySource(properties = "bytechef.message-broker.provider=amqp")
    class AmqpMessageBrokerProvider {

        @Autowired
        private MessageBroker messageBroker;

        @Test
        void testAmqpMessageBrokerIsAvailable() {
            Class<?> messageBrokerClass = messageBroker.getClass();

            assertThat(messageBrokerClass.getName()).isEqualTo("com.bytechef.message.broker.amqp.AmqpMessageBroker");
        }
    }
}

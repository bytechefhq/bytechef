/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.webhook;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.platform.openquestion.remote.client.service.RemoteOpenQuestionServiceClient;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import com.bytechef.platform.webhook.web.rest.handler.SlackTypedAnswerHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(classes = WebhookApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class WebhookApplicationIntTest {

    @Autowired
    private ApplicationContext applicationContext;

    @Test
    public void testContextLoads() {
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
}

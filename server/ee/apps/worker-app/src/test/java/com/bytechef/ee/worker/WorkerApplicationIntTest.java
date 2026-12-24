/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.worker;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.platform.component.rule.remote.client.service.RemoteComponentRuleSettingsServiceClient;
import com.bytechef.ee.platform.component.rule.service.ComponentRuleSettingsService;
import com.bytechef.ee.platform.openquestion.remote.client.service.RemoteOpenQuestionServiceClient;
import com.bytechef.platform.component.rule.ComponentRuleEnforcer;
import com.bytechef.platform.openquestion.service.OpenQuestionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(classes = WorkerApplication.class)
public class WorkerApplicationIntTest {

    @Autowired
    private ApplicationContext applicationContext;

    @Test
    public void testContextLoads() {
    }

    @Test
    public void testAssetFileComponentIsNotRegistered() {
        assertThat(applicationContext.containsBean("assetFile_v1_ComponentHandler")).isFalse();
    }

    @Test
    public void testComponentRuleEnforcerIsReachable() {
        assertThat(applicationContext.getBeansOfType(ComponentRuleEnforcer.class)).isNotEmpty();
    }

    @Test
    public void testComponentRuleSettingsAreReadFromTheConfigurationApp() {
        assertThat(applicationContext.getBean(ComponentRuleSettingsService.class))
            .isInstanceOf(RemoteComponentRuleSettingsServiceClient.class);
    }

    @Test
    public void testOpenQuestionsAreStoredInTheExecutionApp() {
        assertThat(applicationContext.getBean(OpenQuestionService.class))
            .isInstanceOf(RemoteOpenQuestionServiceClient.class);
    }
}

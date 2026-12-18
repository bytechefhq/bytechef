/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.stt.web.rest;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.platform.ai.stt.SttProvider;
import com.bytechef.ee.platform.ai.stt.service.TranscribeService;
import com.bytechef.ee.platform.ai.stt.service.TranscribeServiceImpl;
import com.bytechef.platform.ai.provider.facade.AiProviderFacade;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class TranscribeControllerConditionTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withUserConfiguration(DependenciesConfiguration.class, TranscribeServiceImpl.class,
            TranscribeController.class);

    @Test
    void testRegistersTranscribeBeansWhenAiHubIsEnabled() {
        contextRunner
            .withPropertyValues(
                "bytechef.edition=ee", "bytechef.ai.copilot.enabled=true", "bytechef.ai.hub.enabled=true")
            .run(context -> {
                assertThat(context).hasSingleBean(TranscribeService.class);
                assertThat(context).hasSingleBean(TranscribeController.class);
            });
    }

    @Test
    void testBacksOffWhenAiHubIsDisabled() {
        contextRunner
            .withPropertyValues(
                "bytechef.edition=ee", "bytechef.ai.copilot.enabled=true", "bytechef.ai.hub.enabled=false")
            .run(context -> {
                assertThat(context).doesNotHaveBean(TranscribeService.class);
                assertThat(context).doesNotHaveBean(TranscribeController.class);
            });
    }

    @Test
    void testBacksOffWhenCopilotIsDisabled() {
        contextRunner
            .withPropertyValues("bytechef.edition=ee", "bytechef.ai.hub.enabled=true")
            .run(context -> {
                assertThat(context).doesNotHaveBean(TranscribeService.class);
                assertThat(context).doesNotHaveBean(TranscribeController.class);
            });
    }

    @Test
    void testBacksOffInCommunityEdition() {
        contextRunner
            .withPropertyValues(
                "bytechef.edition=ce", "bytechef.ai.copilot.enabled=true", "bytechef.ai.hub.enabled=true")
            .run(context -> {
                assertThat(context).doesNotHaveBean(TranscribeService.class);
                assertThat(context).doesNotHaveBean(TranscribeController.class);
            });
    }

    @Configuration
    static class DependenciesConfiguration {

        @Bean
        AiProviderFacade aiProviderFacade() {
            return Mockito.mock(AiProviderFacade.class);
        }

        @Bean
        ApplicationProperties applicationProperties() {
            return new ApplicationProperties();
        }

        @Bean
        SttProvider sttProvider() {
            return Mockito.mock(SttProvider.class);
        }
    }
}

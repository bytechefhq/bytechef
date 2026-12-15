/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.config.ApplicationProperties;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.core.io.ClassPathResource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiHubSystemPromptTest {

    @ParameterizedTest
    @CsvSource({
        "ASK, prompt_ai_hub_ask.txt", "BUILD, prompt_ai_hub_build.txt"
    })
    void testPromptMentionsComponentToolsOnlyWhenTheyAreEnabled(Mode mode, String promptFileName) {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        AiHubConfiguration aiHubConfiguration = new AiHubConfiguration(
            applicationProperties, new ClassPathResource("prompt_ai_hub_ask.txt"),
            new ClassPathResource("prompt_ai_hub_build.txt"),
            new ClassPathResource("prompt_ai_hub_component_tools_ask.txt"),
            new ClassPathResource("prompt_ai_hub_component_tools_build.txt"));

        ClassPathResource promptResource = new ClassPathResource(promptFileName);

        assertThat(aiHubConfiguration.buildSystemPrompt(mode, promptResource))
            .doesNotContainIgnoringCase("component tool")
            .doesNotContain("componentName_actionName");

        applicationProperties.getAi()
            .getHub()
            .getComponentTools()
            .setEnabled(true);

        assertThat(aiHubConfiguration.buildSystemPrompt(mode, promptResource))
            .contains("componentName_actionName");
    }
}

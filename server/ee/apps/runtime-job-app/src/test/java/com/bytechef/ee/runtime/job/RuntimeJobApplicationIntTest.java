/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.runtime.job;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(args = {
    "--workflow=workflow1.json", "--connections={\"openAi\":{\"token\": \"test_token\"}}"
})
@Import(JacksonConfiguration.class)
class RuntimeJobApplicationIntTest {

    @Autowired
    private ComponentDefinitionService componentDefinitionService;

    @Test
    void testContextLoads() {
    }

    @Test
    void testWaitComponentLoads() {
        ComponentDefinition componentDefinition = componentDefinitionService.getComponentDefinition("wait", 1);

        assertThat(componentDefinition.getVersion()).isEqualTo(1);
        assertThat(componentDefinition.getActions()).hasSize(4);
    }
}

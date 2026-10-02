/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.policy.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.platform.component.policy.config.ComponentPolicyIntTestConfiguration;
import com.bytechef.ee.platform.component.policy.domain.ComponentPolicy;
import com.bytechef.ee.platform.component.policy.repository.ComponentPolicyRepository;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(classes = ComponentPolicyIntTestConfiguration.class, properties = "bytechef.edition=ee")
@Import(PostgreSQLContainerConfiguration.class)
class ComponentPolicyServiceIntTest {

    @Autowired
    private ComponentPolicyRepository componentPolicyRepository;

    @Autowired
    private ComponentPolicyService componentPolicyService;

    @AfterEach
    void afterEach() {
        componentPolicyRepository.deleteAll();
    }

    @Test
    void testUpdateComponentPolicyDisablesComponent() {
        ComponentPolicy componentPolicy = componentPolicyService.updateComponentPolicy("slack", false);

        assertThat(componentPolicy.getComponentName()).isEqualTo("slack");
        assertThat(componentPolicy.isEnabled()).isFalse();
        assertThat(componentPolicyService.getDisabledComponentNames()).containsExactly("slack");
    }

    @Test
    void testUpdateComponentPolicyUpdatesExistingRow() {
        componentPolicyService.updateComponentPolicy("slack", false);
        componentPolicyService.updateComponentPolicy("slack", true);

        assertThat(componentPolicyService.getDisabledComponentNames()).isEmpty();
        assertThat(componentPolicyRepository.count()).isEqualTo(1);
    }

    @Test
    void testGetDisabledComponentNamesListsOnlyDisabledComponents() {
        componentPolicyService.updateComponentPolicy("slack", false);
        componentPolicyService.updateComponentPolicy("mailchimp", true);
        componentPolicyService.updateComponentPolicy("github", false);

        assertThat(componentPolicyService.getDisabledComponentNames()).containsExactlyInAnyOrder("slack", "github");
    }
}

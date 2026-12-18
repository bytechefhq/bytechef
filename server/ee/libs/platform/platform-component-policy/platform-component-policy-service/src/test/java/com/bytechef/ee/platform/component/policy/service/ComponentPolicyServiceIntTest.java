/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.policy.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import com.bytechef.ee.platform.component.policy.config.ComponentPolicyIntTestConfiguration;
import com.bytechef.ee.platform.component.policy.domain.ComponentOperationPolicy;
import com.bytechef.ee.platform.component.policy.domain.ComponentOperationPolicy.OperationType;
import com.bytechef.ee.platform.component.policy.domain.ComponentPolicy;
import com.bytechef.ee.platform.component.policy.repository.ComponentOperationPolicyRepository;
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
    private ComponentOperationPolicyRepository componentOperationPolicyRepository;

    @Autowired
    private ComponentPolicyRepository componentPolicyRepository;

    @Autowired
    private ComponentPolicyService componentPolicyService;

    @AfterEach
    void afterEach() {
        componentOperationPolicyRepository.deleteAll();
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

    @Test
    void testUpdateComponentOperationPolicyDisableAddsDenyListRow() {
        componentPolicyService.updateComponentOperationPolicy("slack", OperationType.ACTION, "sendMessage", false);

        assertThat(componentPolicyService.getComponentOperationPolicies("slack"))
            .extracting(ComponentOperationPolicy::getOperationType, ComponentOperationPolicy::getOperationName)
            .containsExactly(tuple(OperationType.ACTION, "sendMessage"));
        assertThat(componentPolicyService.getDisabledOperationKeys()).containsExactly("slack#ACTION#sendMessage");
    }

    @Test
    void testUpdateComponentOperationPolicyDisableIsIdempotent() {
        componentPolicyService.updateComponentOperationPolicy("slack", OperationType.ACTION, "sendMessage", false);
        componentPolicyService.updateComponentOperationPolicy("slack", OperationType.ACTION, "sendMessage", false);

        assertThat(componentOperationPolicyRepository.count()).isEqualTo(1);
    }

    @Test
    void testUpdateComponentOperationPolicyEnableRemovesDenyListRow() {
        componentPolicyService.updateComponentOperationPolicy("slack", OperationType.TRIGGER, "newMessage", false);
        componentPolicyService.updateComponentOperationPolicy("slack", OperationType.TRIGGER, "newMessage", true);

        assertThat(componentPolicyService.getComponentOperationPolicies("slack")).isEmpty();
        assertThat(componentPolicyService.getDisabledOperationKeys()).isEmpty();
    }

    @Test
    void testGetComponentOperationPoliciesFiltersByComponent() {
        componentPolicyService.updateComponentOperationPolicy("slack", OperationType.ACTION, "sendMessage", false);
        componentPolicyService.updateComponentOperationPolicy("github", OperationType.ACTION, "createIssue", false);

        assertThat(componentPolicyService.getComponentOperationPolicies("github"))
            .extracting(ComponentOperationPolicy::getOperationName)
            .containsExactly("createIssue");
    }
}

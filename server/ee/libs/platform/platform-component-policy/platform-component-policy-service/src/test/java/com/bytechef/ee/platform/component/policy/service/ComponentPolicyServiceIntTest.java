/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.policy.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ActionDefinition.PerformFunction;
import com.bytechef.ee.platform.component.policy.config.ComponentPolicyIntTestConfiguration;
import com.bytechef.ee.platform.component.policy.domain.ComponentOperationPolicy;
import com.bytechef.ee.platform.component.policy.domain.ComponentOperationPolicy.OperationType;
import com.bytechef.ee.platform.component.policy.domain.ComponentPolicy;
import com.bytechef.ee.platform.component.policy.repository.ComponentOperationPolicyRepository;
import com.bytechef.ee.platform.component.policy.repository.ComponentPolicyRepository;
import com.bytechef.ee.platform.component.policy.visibility.ComponentPolicyVisibilityProvider;
import com.bytechef.platform.component.ComponentDefinitionRegistry;
import com.bytechef.platform.component.context.ContextFactory;
import com.bytechef.platform.component.service.ActionDefinitionService;
import com.bytechef.platform.component.service.ActionDefinitionServiceImpl;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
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

    @Test
    void testUpdateComponentPolicyStopsAStepWhoseModelIsDisabled() {
        componentPolicyService.updateComponentPolicy("openAi", false);

        assertThatThrownBy(this::executeAgentStep)
            .isInstanceOf(ComponentDisabledException.class)
            .hasMessageContaining("uses the component 'openAi', which is disabled by an administrator.");

        componentPolicyService.updateComponentPolicy("openAi", true);

        assertThat(executeAgentStep()).isEqualTo("answer");
    }

    private Object executeAgentStep() {
        ActionDefinition actionDefinition = mock(ActionDefinition.class);
        ComponentDefinitionRegistry componentDefinitionRegistry = mock(ComponentDefinitionRegistry.class);
        PerformFunction performFunction = (inputParameters, connectionParameters, context) -> "answer";

        doReturn(Optional.of(performFunction)).when(actionDefinition)
            .getPerform();
        when(componentDefinitionRegistry.fetchComponentDefinition(anyString(), anyInt())).thenReturn(Optional.empty());
        when(componentDefinitionRegistry.getActionDefinition("aiAgent", 1, "chat")).thenReturn(actionDefinition);

        ActionDefinitionService actionDefinitionService = new ActionDefinitionServiceImpl(
            componentDefinitionRegistry, mock(ContextFactory.class),
            List.of(new ComponentPolicyVisibilityProvider(componentPolicyService)));

        Map<String, ?> model = Map.of("name", "openAi_1", "type", "openAi/v1/model", "parameters", Map.of());

        return actionDefinitionService.executePerformForPolyglot(
            "aiAgent", 1, "chat", Map.of(), null, Map.of(), Map.of("clusterElements", Map.of("model", model)), null,
            mock(ActionContext.class));
    }
}

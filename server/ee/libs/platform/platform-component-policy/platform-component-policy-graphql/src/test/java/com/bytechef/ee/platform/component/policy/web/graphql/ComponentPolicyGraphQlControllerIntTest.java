/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.policy.web.graphql;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.platform.component.policy.domain.ComponentOperationPolicy;
import com.bytechef.ee.platform.component.policy.domain.ComponentOperationPolicy.OperationType;
import com.bytechef.ee.platform.component.policy.dto.ComponentPolicyDTO;
import com.bytechef.ee.platform.component.policy.facade.ComponentPolicyFacade;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.test.context.ContextConfiguration;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = {
    ComponentPolicyGraphQlControllerIntTest.TestConfig.class,
    ComponentPolicyGraphQlController.class
})
@GraphQlTest(
    controllers = ComponentPolicyGraphQlController.class,
    properties = {
        "bytechef.edition=ee",
        "spring.graphql.schema.locations=classpath*:/graphql/"
    })
class ComponentPolicyGraphQlControllerIntTest {

    @Autowired
    private ComponentPolicyFacade componentPolicyFacade;

    @Autowired
    private GraphQlTester graphQlTester;

    @AfterEach
    void afterEach() {
        reset(componentPolicyFacade);
    }

    @Test
    void testComponentPoliciesResolvesEveryDeclaredField() {
        when(componentPolicyFacade.getComponentPolicies()).thenReturn(List.of(
            new ComponentPolicyDTO("slack", "Slack", "Team chat", "slack.svg", 2, false)));

        graphQlTester
            .document("""
                query {
                    componentPolicies {
                        name
                        title
                        description
                        icon
                        version
                        enabled
                    }
                }
                """)
            .execute()
            .path("componentPolicies[0].name")
            .entity(String.class)
            .isEqualTo("slack")
            .path("componentPolicies[0].title")
            .entity(String.class)
            .isEqualTo("Slack")
            .path("componentPolicies[0].description")
            .entity(String.class)
            .isEqualTo("Team chat")
            .path("componentPolicies[0].icon")
            .entity(String.class)
            .isEqualTo("slack.svg")
            .path("componentPolicies[0].version")
            .entity(Integer.class)
            .isEqualTo(2)
            .path("componentPolicies[0].enabled")
            .entity(Boolean.class)
            .isEqualTo(false);
    }

    @Test
    void testUpdateComponentPolicyPassesNameAndFlag() {
        when(componentPolicyFacade.updateComponentPolicy("slack", false))
            .thenReturn(new ComponentPolicyDTO("slack", "Slack", null, null, 1, false));

        graphQlTester
            .document("""
                mutation {
                    updateComponentPolicy(name: "slack", enabled: false) {
                        name
                        enabled
                    }
                }
                """)
            .execute()
            .path("updateComponentPolicy.name")
            .entity(String.class)
            .isEqualTo("slack")
            .path("updateComponentPolicy.enabled")
            .entity(Boolean.class)
            .isEqualTo(false);
    }

    @Test
    void testComponentOperationPoliciesResolvesEveryDeclaredField() {
        when(componentPolicyFacade.getComponentOperationPolicies("slack"))
            .thenReturn(List.of(new ComponentOperationPolicy("slack", OperationType.ACTION, "sendMessage")));

        graphQlTester
            .document("""
                query {
                    componentOperationPolicies(componentName: "slack") {
                        componentName
                        operationType
                        operationName
                    }
                }
                """)
            .execute()
            .path("componentOperationPolicies[0].componentName")
            .entity(String.class)
            .isEqualTo("slack")
            .path("componentOperationPolicies[0].operationType")
            .entity(String.class)
            .isEqualTo("ACTION")
            .path("componentOperationPolicies[0].operationName")
            .entity(String.class)
            .isEqualTo("sendMessage");
    }

    @Test
    void testUpdateComponentOperationPolicyPassesEveryArgument() {
        graphQlTester
            .document("""
                mutation {
                    updateComponentOperationPolicy(
                        componentName: "slack", operationType: TRIGGER, operationName: "newMessage", enabled: false)
                }
                """)
            .execute()
            .path("updateComponentOperationPolicy")
            .entity(Boolean.class)
            .isEqualTo(true);

        verify(componentPolicyFacade)
            .updateComponentOperationPolicy("slack", OperationType.TRIGGER, "newMessage", false);
    }

    @TestConfiguration
    static class TestConfig {

        @Bean
        ComponentPolicyFacade componentPolicyFacade() {
            return mock(ComponentPolicyFacade.class);
        }
    }
}

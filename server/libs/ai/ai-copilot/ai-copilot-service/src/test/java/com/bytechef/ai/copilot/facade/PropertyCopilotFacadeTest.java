/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.ai.copilot.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.copilot.facade.WorkflowScopeExpressionHandler.WorkflowScopeExpressions;
import com.bytechef.ai.copilot.property.PropertyCopilotExplanation;
import com.bytechef.ai.copilot.property.PropertyCopilotGenerator;
import com.bytechef.ai.copilot.property.PropertyCopilotMode;
import com.bytechef.ai.copilot.property.PropertyCopilotRequest;
import com.bytechef.ai.copilot.property.PropertyCopilotResult;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.expression.method.MethodSecurityExpressionHandler;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

/**
 * @author Ivica Cardic
 */
@SpringJUnitConfig(PropertyCopilotFacadeTest.PropertyCopilotFacadeTestConfiguration.class)
class PropertyCopilotFacadeTest {

    @Autowired
    private WorkflowScopeExpressions workflowScopeExpressions;

    @Autowired
    private PropertyCopilotFacade propertyCopilotFacade;

    @Autowired
    private PropertyCopilotGenerator propertyCopilotGenerator;

    @BeforeEach
    void setUp() {
        reset(workflowScopeExpressions, propertyCopilotGenerator);

        SecurityContextHolder.getContext()
            .setAuthentication(new TestingAuthenticationToken("user", "password", "ROLE_USER"));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testGenerateChecksWorkflowViewOnTheRequestedWorkflow() {
        givenPermission("wf1", true);

        when(propertyCopilotGenerator.generate(any())).thenReturn(PropertyCopilotResult.valid("Hello"));

        PropertyCopilotResult result = propertyCopilotFacade.generatePropertyValue(request("wf1"));

        assertThat(result.value()).isEqualTo("Hello");
        verify(workflowScopeExpressions).hasWorkflowScopeIfProjectWorkflowInEnvironmentId("wf1", "WORKFLOW_VIEW", 0L);
    }

    @Test
    void testGenerateDeniedWhenUserLacksWorkflowView() {
        givenPermission("wf1", false);

        assertThatThrownBy(() -> propertyCopilotFacade.generatePropertyValue(request("wf1")))
            .isInstanceOf(AccessDeniedException.class);

        verify(propertyCopilotGenerator, never()).generate(any());
    }

    @Test
    void testGenerateDeniedForAnUnknownWorkflow() {
        givenPermission("unknown-workflow", false);

        assertThatThrownBy(() -> propertyCopilotFacade.generatePropertyValue(request("unknown-workflow")))
            .isInstanceOf(AccessDeniedException.class);

        verify(propertyCopilotGenerator, never()).generate(any());
    }

    @Test
    void testGenerateRejectedWhenGeneratorIsNotWired() {
        PropertyCopilotFacade facade = new PropertyCopilotFacadeImpl(Optional.empty());

        assertThatThrownBy(() -> facade.generatePropertyValue(request("wf1")))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Property Copilot is not enabled");
    }

    @Test
    void testExplainChecksWorkflowViewOnTheRequestedWorkflow() {
        givenPermission("wf1", true);

        when(propertyCopilotGenerator.explain(any())).thenReturn(new PropertyCopilotExplanation("Adds VAT.", null));

        PropertyCopilotExplanation explanation = propertyCopilotFacade.explainPropertyValue(request("wf1"));

        assertThat(explanation.explanation()).isEqualTo("Adds VAT.");
        verify(workflowScopeExpressions).hasWorkflowScopeIfProjectWorkflowInEnvironmentId("wf1", "WORKFLOW_VIEW", 0L);
    }

    @Test
    void testExplainDeniedWhenUserLacksWorkflowView() {
        givenPermission("wf1", false);

        assertThatThrownBy(() -> propertyCopilotFacade.explainPropertyValue(request("wf1")))
            .isInstanceOf(AccessDeniedException.class);

        verify(propertyCopilotGenerator, never()).explain(any());
    }

    @Test
    void testExplainRejectedWhenGeneratorIsNotWired() {
        PropertyCopilotFacade facade = new PropertyCopilotFacadeImpl(Optional.empty());

        assertThatThrownBy(() -> facade.explainPropertyValue(request("wf1")))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Property Copilot is not enabled");
    }

    private void givenPermission(String workflowId, boolean granted) {
        when(
            workflowScopeExpressions.hasWorkflowScopeIfProjectWorkflowInEnvironmentId(workflowId, "WORKFLOW_VIEW", 0L))
                .thenReturn(granted);
    }

    private static PropertyCopilotRequest request(String workflowId) {
        return new PropertyCopilotRequest(
            "greet", PropertyCopilotMode.TEXT, workflowId, "n1", "p", "STRING", true, 0, null);
    }

    @Configuration
    @EnableMethodSecurity
    static class PropertyCopilotFacadeTestConfiguration {

        @Bean
        WorkflowScopeExpressions workflowScopeExpressions() {
            return mock(WorkflowScopeExpressions.class);
        }

        @Bean
        static MethodSecurityExpressionHandler methodSecurityExpressionHandler(
            WorkflowScopeExpressions workflowScopeExpressions) {

            return new WorkflowScopeExpressionHandler(workflowScopeExpressions);
        }

        @Bean
        PropertyCopilotGenerator propertyCopilotGenerator() {
            return mock(PropertyCopilotGenerator.class);
        }

        @Bean
        PropertyCopilotFacade propertyCopilotFacade(PropertyCopilotGenerator propertyCopilotGenerator) {
            return new PropertyCopilotFacadeImpl(Optional.of(propertyCopilotGenerator));
        }
    }
}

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

package com.bytechef.ai.copilot.web.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.copilot.facade.PropertyCopilotFacade;
import com.bytechef.ai.copilot.property.PropertyCopilotExplanation;
import com.bytechef.ai.copilot.property.PropertyCopilotMode;
import com.bytechef.ai.copilot.property.PropertyCopilotRequest;
import com.bytechef.ai.copilot.property.PropertyCopilotResult;
import com.bytechef.platform.ai.guardrails.exception.GuardrailsException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.graphql.ResponseError;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @author Ivica Cardic
 */
@ContextConfiguration(
    classes = {
        PropertyCopilotGraphQlController.class, PropertyCopilotGraphQlControllerIntTest.ErrorConfiguration.class
    })
@GraphQlTest(
    controllers = PropertyCopilotGraphQlController.class,
    properties = {
        "bytechef.coordinator.enabled=true",
        "spring.graphql.schema.locations=classpath*:/graphql/"
    })
class PropertyCopilotGraphQlControllerIntTest {

    @MockitoBean
    private PropertyCopilotFacade propertyCopilotFacade;

    @Autowired
    private GraphQlTester graphQlTester;

    @Test
    void testGeneratePropertyValueDelegatesToTheGuardedFacade() {
        when(propertyCopilotFacade.generatePropertyValue(any()))
            .thenReturn(new PropertyCopilotResult("Hello", true, null));

        graphQlTester
            .document(
                """
                    mutation {
                        generatePropertyValue(input: {
                            prompt: "greet"
                            mode: TEXT
                            workflowId: "wf1"
                            workflowNodeName: "n1"
                            propertyPath: "p"
                            propertyType: "STRING"
                            dynamic: true
                            environmentId: 0
                        }) {
                            value
                            valid
                            message
                        }
                    }
                    """)
            .execute()
            .path("generatePropertyValue.value")
            .entity(String.class)
            .isEqualTo("Hello")
            .path("generatePropertyValue.valid")
            .entity(Boolean.class)
            .isEqualTo(true);

        ArgumentCaptor<PropertyCopilotRequest> requestArgumentCaptor =
            ArgumentCaptor.forClass(PropertyCopilotRequest.class);

        verify(propertyCopilotFacade).generatePropertyValue(requestArgumentCaptor.capture());

        assertThat(requestArgumentCaptor.getValue()).isEqualTo(
            new PropertyCopilotRequest(
                "greet", PropertyCopilotMode.TEXT, "wf1", "n1", "p", "STRING", true, 0, null));
    }

    @Test
    void testGeneratePropertyValuePassesTheCurrentValue() {
        when(propertyCopilotFacade.generatePropertyValue(any()))
            .thenReturn(new PropertyCopilotResult("=${a} * 2", true, null));

        graphQlTester
            .document(
                """
                    mutation {
                        generatePropertyValue(input: {
                            prompt: "double it"
                            mode: FORMULA
                            workflowId: "wf1"
                            workflowNodeName: "n1"
                            propertyPath: "p"
                            dynamic: true
                            environmentId: 0
                            currentValue: "=${a}"
                        }) {
                            value
                        }
                    }
                    """)
            .execute()
            .path("generatePropertyValue.value")
            .entity(String.class)
            .isEqualTo("=${a} * 2");

        ArgumentCaptor<PropertyCopilotRequest> requestArgumentCaptor =
            ArgumentCaptor.forClass(PropertyCopilotRequest.class);

        verify(propertyCopilotFacade).generatePropertyValue(requestArgumentCaptor.capture());

        assertThat(requestArgumentCaptor.getValue()).isEqualTo(
            new PropertyCopilotRequest(
                "double it", PropertyCopilotMode.FORMULA, "wf1", "n1", "p", null, true, 0, "=${a}"));
    }

    @Test
    void testExplainPropertyValueDelegatesToTheGuardedFacade() {
        when(propertyCopilotFacade.explainPropertyValue(any()))
            .thenReturn(new PropertyCopilotExplanation("It is incomplete.", "Unexpected end of expression"));

        graphQlTester
            .document(
                """
                    mutation {
                        explainPropertyValue(input: {
                            value: "=${a} *"
                            workflowId: "wf1"
                            workflowNodeName: "n1"
                            propertyPath: "p"
                            propertyType: "NUMBER"
                            environmentId: 1
                        }) {
                            explanation
                            error
                        }
                    }
                    """)
            .execute()
            .path("explainPropertyValue.explanation")
            .entity(String.class)
            .isEqualTo("It is incomplete.")
            .path("explainPropertyValue.error")
            .entity(String.class)
            .isEqualTo("Unexpected end of expression");

        ArgumentCaptor<PropertyCopilotRequest> requestArgumentCaptor =
            ArgumentCaptor.forClass(PropertyCopilotRequest.class);

        verify(propertyCopilotFacade).explainPropertyValue(requestArgumentCaptor.capture());

        assertThat(requestArgumentCaptor.getValue()).isEqualTo(
            new PropertyCopilotRequest(
                "", PropertyCopilotMode.FORMULA, "wf1", "n1", "p", "NUMBER", true, 1, "=${a} *"));
    }

    @Test
    void testGuardrailsStopOfAGeneratedValueIsReportedToTheUser() {
        when(propertyCopilotFacade.generatePropertyValue(any()))
            .thenThrow(new GuardrailsException("The message was stopped"));

        graphQlTester
            .document(
                """
                    mutation {
                        generatePropertyValue(input: {
                            prompt: "greet"
                            mode: TEXT
                            workflowId: "wf1"
                            workflowNodeName: "n1"
                            propertyPath: "p"
                            propertyType: "STRING"
                            dynamic: true
                            environmentId: 0
                        }) {
                            value
                        }
                    }
                    """)
            .execute()
            .errors()
            .satisfy(errors -> {
                assertThat(errors).hasSize(1);

                ResponseError responseError = errors.getFirst();

                assertThat(responseError.getErrorType()).isEqualTo(ErrorType.BAD_REQUEST);
                assertThat(responseError.getMessage()).isEqualTo("The message was stopped");
            });
    }

    @Test
    void testGuardrailsStopOfAnExplanationIsReportedToTheUser() {
        when(propertyCopilotFacade.explainPropertyValue(any()))
            .thenThrow(new GuardrailsException("The message was stopped"));

        graphQlTester
            .document(
                """
                    mutation {
                        explainPropertyValue(input: {
                            value: "=${a} *"
                            workflowId: "wf1"
                            workflowNodeName: "n1"
                            propertyPath: "p"
                            propertyType: "NUMBER"
                            environmentId: 1
                        }) {
                            explanation
                        }
                    }
                    """)
            .execute()
            .errors()
            .satisfy(errors -> {
                assertThat(errors).hasSize(1);

                ResponseError responseError = errors.getFirst();

                assertThat(responseError.getErrorType()).isEqualTo(ErrorType.BAD_REQUEST);
                assertThat(responseError.getMessage()).isEqualTo("The message was stopped");
            });
    }

    @Configuration
    @ComponentScan("com.bytechef.graphql.error")
    static class ErrorConfiguration {
    }
}

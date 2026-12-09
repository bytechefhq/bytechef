/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;

import com.bytechef.ee.embedded.configuration.facade.IntegrationCodeWorkflowFacade;
import com.bytechef.ee.embedded.configuration.tool.exception.IntegrationCodeWorkflowToolErrorType;
import com.bytechef.exception.ExecutionException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
class IntegrationCodeWorkflowToolsTest {

    @Mock
    private IntegrationCodeWorkflowFacade integrationCodeWorkflowFacade;

    @Test
    void testCreateIntegrationCodeWorkflowRejectsJavaLanguage() {
        IntegrationCodeWorkflowTools tools = new IntegrationCodeWorkflowTools(integrationCodeWorkflowFacade);

        assertThatThrownBy(() -> tools.createIntegrationCodeWorkflow("my-integration", "JAVA"))
            .isInstanceOf(ExecutionException.class)
            .extracting(thrown -> ((ExecutionException) thrown).getErrorKey())
            .isEqualTo(IntegrationCodeWorkflowToolErrorType.UNSUPPORTED_LANGUAGE.getErrorKey());

        verifyNoInteractions(integrationCodeWorkflowFacade);
    }

    @Test
    void testCreateIntegrationCodeWorkflowRejectsUnknownLanguage() {
        IntegrationCodeWorkflowTools tools = new IntegrationCodeWorkflowTools(integrationCodeWorkflowFacade);

        assertThatThrownBy(() -> tools.createIntegrationCodeWorkflow("my-integration", "COBOL"))
            .isInstanceOf(ExecutionException.class)
            .extracting(thrown -> ((ExecutionException) thrown).getErrorKey())
            .isEqualTo(IntegrationCodeWorkflowToolErrorType.UNSUPPORTED_LANGUAGE.getErrorKey());

        verifyNoInteractions(integrationCodeWorkflowFacade);
    }

    @Test
    void testCreateIntegrationCodeWorkflowRejectsBlankLanguage() {
        IntegrationCodeWorkflowTools tools = new IntegrationCodeWorkflowTools(integrationCodeWorkflowFacade);

        assertThatThrownBy(() -> tools.createIntegrationCodeWorkflow("my-integration", "   "))
            .isInstanceOf(ExecutionException.class)
            .extracting(thrown -> ((ExecutionException) thrown).getErrorKey())
            .isEqualTo(IntegrationCodeWorkflowToolErrorType.UNSUPPORTED_LANGUAGE.getErrorKey());

        verifyNoInteractions(integrationCodeWorkflowFacade);
    }
}

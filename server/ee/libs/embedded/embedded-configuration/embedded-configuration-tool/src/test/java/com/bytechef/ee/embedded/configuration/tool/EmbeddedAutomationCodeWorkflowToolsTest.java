/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;

import com.bytechef.ee.embedded.configuration.facade.AutomationProjectCodeWorkflowFacade;
import com.bytechef.ee.embedded.configuration.tool.exception.EmbeddedAutomationCodeWorkflowToolErrorType;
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
class EmbeddedAutomationCodeWorkflowToolsTest {

    @Mock
    private AutomationProjectCodeWorkflowFacade automationProjectCodeWorkflowFacade;

    @Test
    void testCreateEmbeddedAutomationCodeWorkflowRejectsJavaLanguage() {
        EmbeddedAutomationCodeWorkflowTools tools =
            new EmbeddedAutomationCodeWorkflowTools(automationProjectCodeWorkflowFacade);

        assertThatThrownBy(() -> tools.createEmbeddedAutomationCodeWorkflow("invoice-sync", "JAVA", null))
            .isInstanceOf(ExecutionException.class)
            .extracting(thrown -> ((ExecutionException) thrown).getErrorKey())
            .isEqualTo(EmbeddedAutomationCodeWorkflowToolErrorType.UNSUPPORTED_LANGUAGE.getErrorKey());

        verifyNoInteractions(automationProjectCodeWorkflowFacade);
    }
}

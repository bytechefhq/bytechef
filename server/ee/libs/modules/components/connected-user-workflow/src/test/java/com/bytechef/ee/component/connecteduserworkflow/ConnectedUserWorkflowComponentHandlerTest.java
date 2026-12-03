/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.component.connecteduserworkflow;

import static org.mockito.Mockito.mock;

import com.bytechef.ee.embedded.configuration.hostapp.ConnectedUserRunResolver;
import com.bytechef.test.jsonasssert.JsonFileAssert;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ConnectedUserWorkflowComponentHandlerTest {

    @Test
    @SuppressWarnings("unchecked")
    void testGetComponentDefinition() {
        ConnectedUserWorkflowComponentHandler connectedUserWorkflowComponentHandler =
            new ConnectedUserWorkflowComponentHandler(
                mock(ObjectProvider.class), mock(ConnectedUserRunResolver.class), mock(ObjectProvider.class));

        JsonFileAssert.assertEquals(
            "definition/connected-user-workflow_v1.json", connectedUserWorkflowComponentHandler.getDefinition());
    }
}

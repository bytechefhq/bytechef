/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.web.graphql;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.ai.hub.domain.AiHubDisabledTool;
import com.bytechef.ee.ai.hub.facade.AiHubDisabledToolFacade;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = {
    AiHubGraphQlTestConfiguration.class, AiHubDisabledToolGraphQlController.class
})
@GraphQlTest(
    controllers = AiHubDisabledToolGraphQlController.class,
    properties = {
        "bytechef.ai.copilot.enabled=true", "bytechef.ai.hub.enabled=true", "bytechef.coordinator.enabled=true",
        "bytechef.edition=ee", "spring.graphql.schema.locations=classpath*:/graphql/"
    })
class AiHubDisabledToolGraphQlControllerIntTest {

    @Autowired
    private GraphQlTester graphQlTester;

    @MockitoBean
    private AiHubDisabledToolFacade aiHubDisabledToolFacade;

    @Test
    void testDisabledToolsNameTheirComponentAndTool() {
        when(aiHubDisabledToolFacade.getDisabledTools(7L, "thread-1")).thenReturn(
            List.of(
                new AiHubDisabledTool(3L, 7L, null, "gmail", null),
                new AiHubDisabledTool(3L, 7L, "thread-1", "slack", "sendMessage")));

        GraphQlTester.Response response = graphQlTester
            .document(
                "{ aiHubDisabledTools(workspaceId: \"7\", threadId: \"thread-1\") { componentName threadId toolName } }")
            .execute();

        response.path("aiHubDisabledTools[0].toolName")
            .valueIsNull();
        response.path("aiHubDisabledTools[0].threadId")
            .valueIsNull();
        response.path("aiHubDisabledTools[1].threadId")
            .entity(String.class)
            .isEqualTo("thread-1");
        response.path("aiHubDisabledTools[1].componentName")
            .entity(String.class)
            .isEqualTo("slack");
        response.path("aiHubDisabledTools[1].toolName")
            .entity(String.class)
            .isEqualTo("sendMessage");
    }

    @Test
    void testUpdateEnabledPassesTheArguments() {
        graphQlTester
            .document(
                "mutation { updateAiHubToolEnabled(workspaceId: \"7\", threadId: \"thread-1\", "
                    + "componentName: \"slack\", toolName: \"sendMessage\", enabled: false) }")
            .execute()
            .path("updateAiHubToolEnabled")
            .entity(Boolean.class)
            .isEqualTo(true);

        verify(aiHubDisabledToolFacade).updateEnabled(7L, "thread-1", "slack", "sendMessage", false);
    }

    @Test
    void testUpdateEnabledWithoutAToolSwitchesTheComponent() {
        graphQlTester
            .document(
                "mutation { updateAiHubToolEnabled(workspaceId: \"7\", componentName: \"slack\", enabled: true) }")
            .execute()
            .path("updateAiHubToolEnabled")
            .entity(Boolean.class)
            .isEqualTo(true);

        verify(aiHubDisabledToolFacade).updateEnabled(7L, null, "slack", null, true);
    }
}

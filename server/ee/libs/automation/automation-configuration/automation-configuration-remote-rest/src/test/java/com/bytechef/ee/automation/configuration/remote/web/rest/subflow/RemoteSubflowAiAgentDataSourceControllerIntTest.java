/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.remote.web.rest.subflow;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource.CallableAiAgentEntry;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource.ResolvedAiAgent;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(
    classes = RemoteSubflowAiAgentDataSourceControllerIntTest.RemoteControllerTestConfiguration.class)
@WebMvcTest(RemoteSubflowAiAgentDataSourceController.class)
class RemoteSubflowAiAgentDataSourceControllerIntTest {

    @MockitoBean
    private SubflowAiAgentDataSource subflowAiAgentDataSource;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testGetCallableAgents() throws Exception {
        when(subflowAiAgentDataSource.getCallableAgents("caller-id", "support"))
            .thenReturn(List.of(new CallableAiAgentEntry("agent-uuid", "Support Bot", "Helps.")));

        mockMvc
            .perform(
                post("/remote/subflow-ai-agent-data-source/get-callable-agents")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"callerWorkflowId\":\"caller-id\",\"search\":\"support\"}"))
            .andExpect(status().isOk())
            .andExpect(
                content().json(
                    "[{\"agentUuid\":\"agent-uuid\",\"title\":\"Support Bot\",\"description\":\"Helps.\"}]"));
    }

    @Test
    void testResolveAgent() throws Exception {
        when(subflowAiAgentDataSource.resolveAgent("agent-uuid", "caller-id", false))
            .thenReturn(new ResolvedAiAgent("workflow-uuid", "supportBot", "Helps."));

        mockMvc
            .perform(
                post("/remote/subflow-ai-agent-data-source/resolve-agent")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"agentUuid\":\"agent-uuid\",\"callerWorkflowId\":\"caller-id\"," +
                            "\"editorEnvironment\":false}"))
            .andExpect(status().isOk())
            .andExpect(
                content().json(
                    "{\"workflowUuid\":\"workflow-uuid\",\"name\":\"supportBot\",\"description\":\"Helps.\"}"));
    }

    @Configuration
    @Import(RemoteSubflowAiAgentDataSourceController.class)
    static class RemoteControllerTestConfiguration {
    }
}

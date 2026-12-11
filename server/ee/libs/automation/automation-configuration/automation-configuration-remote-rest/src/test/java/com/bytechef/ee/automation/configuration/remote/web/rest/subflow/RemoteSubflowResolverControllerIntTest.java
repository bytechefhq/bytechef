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

import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver.Subflow;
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
@ContextConfiguration(classes = RemoteSubflowResolverControllerIntTest.RemoteControllerTestConfiguration.class)
@WebMvcTest(RemoteSubflowResolverController.class)
class RemoteSubflowResolverControllerIntTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SubflowResolver subflowResolver;

    @Test
    void testResolveSubflow() throws Exception {
        when(subflowResolver.resolveSubflow("workflow-uuid", "newWorkflowCall", false))
            .thenReturn(new Subflow("workflow-id", "trigger_1"));

        mockMvc
            .perform(
                post("/remote/subflow-resolver/resolve-subflow")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"workflowUuid\":\"workflow-uuid\",\"triggerName\":\"newWorkflowCall\"," +
                            "\"editorEnvironment\":false}"))
            .andExpect(status().isOk())
            .andExpect(content().json("{\"workflowId\":\"workflow-id\",\"inputsName\":\"trigger_1\"}"));
    }

    @Configuration
    @Import(RemoteSubflowResolverController.class)
    static class RemoteControllerTestConfiguration {
    }
}

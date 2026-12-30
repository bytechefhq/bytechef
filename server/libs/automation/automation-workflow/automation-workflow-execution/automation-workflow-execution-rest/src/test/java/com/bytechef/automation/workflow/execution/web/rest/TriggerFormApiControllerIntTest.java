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

package com.bytechef.automation.workflow.execution.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import com.bytechef.web.rest.error.GlobalResponseEntityExceptionHandler;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.convert.ConversionService;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@Import(GlobalResponseEntityExceptionHandler.class)
@WebMvcTest(value = TriggerFormApiController.class)
class TriggerFormApiControllerIntTest {

    private static final String DEFINITION = """
        {
            "triggers": [
                {
                    "name": "trigger_1",
                    "type": "form/v1/newFormRequest",
                    "parameters": {
                        "formTitle": "Contact us"
                    }
                }
            ]
        }
        """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProjectWorkflowService projectWorkflowService;

    @MockitoBean
    private WorkflowService workflowService;

    @Test
    void testGetTriggerFormRunsTheLookupAsTheTenantCarriedInTheId() throws Exception {
        AtomicReference<String> projectWorkflowTenantId = new AtomicReference<>();
        AtomicReference<String> workflowTenantId = new AtomicReference<>();

        when(projectWorkflowService.getProjectWorkflowWorkflowId(1050L, "workflow-uuid")).thenAnswer(invocation -> {
            projectWorkflowTenantId.set(TenantContext.getCurrentTenantId());

            return "workflow-1";
        });
        when(workflowService.getWorkflow("workflow-1")).thenAnswer(invocation -> {
            workflowTenantId.set(TenantContext.getCurrentTenantId());

            return new Workflow("workflow-1", DEFINITION, Workflow.Format.JSON);
        });

        mockMvc.perform(
            get("/internal/trigger-form/{id}", encodeId("000003"))
                .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.formTitle").value("Contact us"));

        assertThat(projectWorkflowTenantId.get()).isEqualTo("000003");
        assertThat(workflowTenantId.get()).isEqualTo("000003");
        assertThat(TenantContext.getCurrentTenantId()).isEqualTo(TenantContext.DEFAULT_TENANT_ID);
    }

    @Test
    void testGetTriggerFormRestoresTheTenantWhenTheLookupFails() throws Exception {
        when(projectWorkflowService.getProjectWorkflowWorkflowId(1050L, "workflow-uuid"))
            .thenThrow(new IllegalArgumentException("ProjectWorkflow not found"));

        mockMvc.perform(
            get("/internal/trigger-form/{id}", encodeId("000003"))
                .accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isBadRequest());

        assertThat(TenantContext.getCurrentTenantId()).isEqualTo(TenantContext.DEFAULT_TENANT_ID);
    }

    @Test
    void testGetTriggerFormRejectsAnInvalidId() throws Exception {
        for (String id : List.of("not-an-id", encodeId("no such tenant"))) {
            mockMvc.perform(
                get("/internal/trigger-form/{id}", id)
                    .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest());
        }

        verifyNoInteractions(projectWorkflowService, workflowService);
    }

    private static String encodeId(String tenantId) {
        return EncodingUtils.base64EncodeToString(tenantId + ":0:1050:workflow-uuid:trigger_1");
    }

    @Configuration
    @ComponentScan(basePackages = {
        "com.bytechef.automation.configuration.web.rest.adapter",
        "com.bytechef.automation.workflow.execution.web.rest.adapter",
        "com.bytechef.automation.workflow.execution.web.rest.mapper",
        "com.bytechef.platform.configuration.web.rest.adapter",
        "com.bytechef.platform.workflow.execution.web.rest.adapter",
        "com.bytechef.platform.workflow.execution.web.rest.mapper",
        "com.bytechef.web.rest.mapper"
    })
    static class TriggerFormApiControllerIntTestConfiguration {

        @Bean
        TriggerFormApiController triggerFormApiController(
            ConversionService conversionService, ProjectWorkflowService projectWorkflowService,
            WorkflowService workflowService) {

            return new TriggerFormApiController(conversionService, projectWorkflowService, workflowService);
        }
    }
}

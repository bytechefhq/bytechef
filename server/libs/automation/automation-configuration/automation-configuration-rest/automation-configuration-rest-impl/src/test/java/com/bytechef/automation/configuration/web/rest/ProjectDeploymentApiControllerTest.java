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

package com.bytechef.automation.configuration.web.rest;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.platform.workflow.execution.exception.RunLimitExceededException;
import com.bytechef.web.rest.error.GlobalResponseEntityExceptionHandler;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.core.convert.ConversionService;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * @author Ivica Cardic
 */
class ProjectDeploymentApiControllerTest {

    private final ProjectDeploymentFacade projectDeploymentFacade = mock(ProjectDeploymentFacade.class);
    private final MockMvc mockMvc = MockMvcBuilders
        .standaloneSetup(new ProjectDeploymentApiController(mock(ConversionService.class), projectDeploymentFacade))
        .addPlaceholderValue("openapi.openAPIDefinition.base-path.automation", "")
        .setControllerAdvice(new GlobalResponseEntityExceptionHandler())
        .build();

    @Test
    void testARefusedManualRunIsAnsweredWithTooManyRequests() throws Exception {
        when(projectDeploymentFacade.createProjectDeploymentWorkflowJob(1L, "workflow-id"))
            .thenThrow(RunLimitExceededException.ofRunRate(Duration.ofSeconds(7)));

        mockMvc.perform(post("/internal/project-deployments/{id}/workflows/{workflowId}/jobs", 1L, "workflow-id"))
            .andExpect(status().isTooManyRequests())
            .andExpect(header().string(HttpHeaders.RETRY_AFTER, "7"))
            .andExpect(jsonPath("$.detail").value("Workflow run limit reached. Try again in 7 seconds."));
    }
}

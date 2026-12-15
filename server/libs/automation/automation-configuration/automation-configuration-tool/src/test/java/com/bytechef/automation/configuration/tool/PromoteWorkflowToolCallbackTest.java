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

package com.bytechef.automation.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.dto.ProjectDeploymentDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.web.mcp.TestMcpApiKeyAuthentications;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class PromoteWorkflowToolCallbackTest {

    private final ProjectDeploymentFacade projectDeploymentFacade = mock(ProjectDeploymentFacade.class);
    private final PromoteWorkflowToolCallback toolCallback = new PromoteWorkflowToolCallback(projectDeploymentFacade);

    @BeforeEach
    void beforeEach() {
        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            TestMcpApiKeyAuthentications.getWorkspaceApiKeyAuthentication(Environment.STAGING, 10L));

        when(projectDeploymentFacade.createProjectDeployment(any(ProjectDeploymentDTO.class))).thenReturn(99L);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testAnApiKeyCannotPromoteToAnotherEnvironment() {
        String result = toolCallback.call(
            "{\"projectId\": 42, \"projectVersion\": 3, \"targetEnvironment\": \"PRODUCTION\", \"enable\": true}");

        assertThat(result).contains("Environment PRODUCTION is not the environment STAGING");

        verify(projectDeploymentFacade, never()).createProjectDeployment(any(ProjectDeploymentDTO.class));
    }

    @Test
    void testAnApiKeyPromotesToItsOwnEnvironment() {
        String result = toolCallback.call(
            "{\"projectId\": 42, \"projectVersion\": 3, \"targetEnvironment\": \"STAGING\"}");

        assertThat(result).contains("\"projectDeploymentId\":99");
    }
}

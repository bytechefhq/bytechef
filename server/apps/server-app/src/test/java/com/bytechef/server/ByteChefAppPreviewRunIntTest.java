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

package com.bytechef.server;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.ee.automation.app.dto.AppWorkflowRunDTO;
import com.bytechef.ee.automation.app.dto.AppWorkflowRunStatus;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO.PlannedWorkflow;
import com.bytechef.ee.automation.app.dto.ByteChefAppWorkflowDeploymentDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppWorkflowDeploymentDTO.Outcome;
import com.bytechef.ee.automation.app.facade.AppFacade;
import com.bytechef.ee.automation.app.facade.AppWorkflowExecutionFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppBuilderFacade;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.ByteChefAppCallAuthorizer;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({
    PostgreSQLContainerConfiguration.class, ServerApplicationIntTest.ServerApplicationIntTestConfiguration.class
})
class ByteChefAppPreviewRunIntTest {

    private static final String DEFINITION =
        """
            {
              "label": "Greet",
              "inputs": [],
              "triggers": [
                {
                  "name": "trigger_1",
                  "type": "workflow/v1/newWorkflowCall",
                  "parameters": {
                    "inputSchema": "{\\"type\\": \\"object\\", \\"properties\\": {\\"name\\": {\\"type\\": \\"string\\"}}, \\"additionalProperties\\": false}"
                  }
                }
              ],
              "tasks": [
                {
                  "name": "responseToWorkflowCall_1",
                  "type": "workflow/v1/responseToWorkflowCall",
                  "parameters": {
                    "outputSchema": "{\\"type\\": \\"object\\", \\"properties\\": {\\"greeting\\": {\\"type\\": \\"string\\"}}}",
                    "response": {"greeting": "Hello ${trigger_1.name}"}
                  }
                }
              ]
            }
            """;

    @Autowired
    private AppFacade appFacade;

    @Autowired
    private AppWorkflowExecutionFacade appWorkflowExecutionFacade;

    @Autowired
    private ByteChefAppBuilderFacade byteChefAppBuilderFacade;

    @Autowired
    private ByteChefAppCallAuthorizer byteChefAppCallAuthorizer;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ProjectFacade projectFacade;

    @Autowired
    private ProjectWorkflowFacade projectWorkflowFacade;

    private @Nullable Long previewInstanceId;
    private @Nullable Long projectId;

    @BeforeEach
    void beforeEach() {
        SecurityContextHolder.getContext()
            .setAuthentication(
                new UsernamePasswordAuthenticationToken(
                    "admin", null, List.of(new SimpleGrantedAuthority(AuthorityConstants.ADMIN))));
    }

    @AfterEach
    void afterEach() {
        try {
            if (projectId != null) {
                jdbcTemplate.update(
                    "DELETE FROM external_invocation_log WHERE app_instance_id = ?", previewInstanceId);
                appFacade.deleteProjectApps(projectId);
                projectFacade.deleteProject(projectId);
            }
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void testPreviewRunsTheDeployedWorkflow() {
        ByteChefAppBuilderStateDTO state = byteChefAppBuilderFacade.createApp(
            Workspace.DEFAULT_WORKSPACE_ID,
            new ByteChefAppPlanDTO(
                "Preview run", null, null, List.of("Greeting"), List.of(),
                List.of(new PlannedWorkflow("greet", "Greets the person", null, null))));

        previewInstanceId = state.previewInstanceId();
        projectId = state.projectId();

        ProjectWorkflow projectWorkflow = projectWorkflowFacade.addWorkflow(state.projectId(), DEFINITION);

        ByteChefAppWorkflowDeploymentDTO deployment = byteChefAppBuilderFacade.deployWorkflows(
            state.appId(), Map.of("greet", projectWorkflow.getUuidAsString()));

        assertThat(deployment.outcome()).isEqualTo(Outcome.DEPLOYED);

        AppPrincipal appPrincipal = byteChefAppCallAuthorizer.authorize(state.previewInstanceId());

        AppWorkflowRunDTO appWorkflowRun = SecurityUtils.runAs(
            UsernamePasswordAuthenticationToken.authenticated(
                appPrincipal, null, List.of(new SimpleGrantedAuthority("ROLE_APP"))),
            () -> appWorkflowExecutionFacade.executeWorkflow("greet", Map.of("name", "Ana"), null));

        assertThat(appWorkflowRun.status()).isEqualTo(AppWorkflowRunStatus.COMPLETED);
        assertThat(appWorkflowRun.result()).isEqualTo(Map.of("greeting", "Hello Ana"));
    }
}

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

package com.bytechef.automation.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.security.AutomationMethodSecurityConfiguration;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.PreBuiltTemplateService;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.service.SharedTemplateService;
import com.bytechef.automation.configuration.service.WorkspaceConnectionService;
import com.bytechef.automation.configuration.service.WorkspaceService;
import com.bytechef.automation.configuration.util.ComponentDefinitionHelper;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.platform.category.service.CategoryService;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.configuration.cache.WorkflowCacheManager;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.facade.ComponentConnectionFacade;
import com.bytechef.platform.configuration.facade.WorkflowFacade;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.configuration.service.WorkflowNodeTestOutputService;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.connection.facade.ConnectionFacade;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.file.storage.SharedTemplateFileStorage;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.tag.service.TagService;
import com.bytechef.platform.workflow.execution.facade.ConnectionLifecycleFacade;
import com.bytechef.platform.workflow.execution.facade.PrincipalJobFacade;
import com.bytechef.platform.workflow.execution.facade.TriggerLifecycleFacade;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import com.bytechef.platform.workflow.test.dto.WorkflowTestRunDTO;
import com.bytechef.platform.workflow.test.facade.TestWorkflowExecutor;
import com.bytechef.platform.workflow.validator.WorkflowValidatorFacade;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = ProjectWorkflowTestFacadeIntTest.Config.class, properties = "bytechef.edition=ee")
@MockitoBean(types = {
    ApplicationProperties.class, CacheManager.class, CategoryService.class, ComponentConnectionFacade.class,
    ComponentDefinitionHelper.class, ConnectionFacade.class,
    ConnectionLifecycleFacade.class, ConnectionService.class, EnvironmentService.class, Evaluator.class,
    JobFacade.class, JobService.class, PreBuiltTemplateService.class, PrincipalJobFacade.class,
    PrincipalJobService.class, ProjectDeploymentService.class,
    ProjectDeploymentWorkflowService.class, ProjectService.class, ProjectWorkflowService.class,
    SharedTemplateFileStorage.class, SharedTemplateService.class, TagService.class, TestWorkflowExecutor.class,
    TriggerDefinitionService.class, TriggerExecutionService.class, TriggerLifecycleFacade.class,
    WorkflowCacheManager.class, WorkflowFacade.class, WorkflowNodeTestOutputService.class, WorkflowService.class,
    WorkflowTestConfigurationService.class, WorkflowValidatorFacade.class, WorkspaceConnectionService.class,
    WorkspaceService.class
})
class ProjectWorkflowTestFacadeIntTest {

    private static final String WORKFLOW_ID = "workflow-41";

    @Autowired
    private PermissionService permissionService;

    @Autowired
    private ProjectWorkflowService projectWorkflowService;

    @Autowired
    private ProjectWorkflowTestFacade projectWorkflowTestFacade;

    @Autowired
    private TestWorkflowExecutor testWorkflowExecutor;

    @BeforeEach
    void beforeEach() {
        reset(permissionService);

        authenticate(AuthorityConstants.USER);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testTestWorkflowIsDeniedToAUserWhoCanOnlyViewTheWorkflow() {
        when(permissionService.hasWorkflowScope(WORKFLOW_ID, "WORKFLOW_VIEW", Environment.DEVELOPMENT))
            .thenReturn(true);

        assertThatThrownBy(() -> projectWorkflowTestFacade.testWorkflow(WORKFLOW_ID, Map.of(), null))
            .isInstanceOf(AccessDeniedException.class);

        verify(testWorkflowExecutor, never()).executeSync(any(), any(), any(), anyLong(), anyBoolean());
    }

    @Test
    void testTestWorkflowIsAllowedToAWorkflowEditor() {
        WorkflowTestRunDTO workflowTestRunDTO = mock(WorkflowTestRunDTO.class);

        when(permissionService.hasWorkflowScope(WORKFLOW_ID, "WORKFLOW_EDIT", Environment.DEVELOPMENT))
            .thenReturn(true);
        when(projectWorkflowService.fetchWorkflowProjectWorkflow(WORKFLOW_ID))
            .thenReturn(Optional.of(mock(ProjectWorkflow.class)));
        when(testWorkflowExecutor.executeSync(WORKFLOW_ID, Map.of(), null, Environment.DEVELOPMENT.ordinal(), true))
            .thenReturn(workflowTestRunDTO);

        assertThat(projectWorkflowTestFacade.testWorkflow(WORKFLOW_ID, Map.of(), null)).isSameAs(workflowTestRunDTO);
    }

    private static void authenticate(String authority) {
        SecurityContextHolder.getContext()
            .setAuthentication(
                new UsernamePasswordAuthenticationToken(
                    "user", "n/a", List.of(new SimpleGrantedAuthority(authority))));
    }

    @EnableMethodSecurity(proxyTargetClass = true)
    @ImportAutoConfiguration(AutomationMethodSecurityConfiguration.class)
    @Import({
        ProjectWorkflowTestFacadeImpl.class
    })
    static class Config {

        @Bean("permissionService")
        PermissionService permissionService() {
            return mock(PermissionService.class);
        }
    }
}

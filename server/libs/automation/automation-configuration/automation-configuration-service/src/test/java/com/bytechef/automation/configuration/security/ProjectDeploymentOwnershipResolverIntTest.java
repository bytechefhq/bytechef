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

package com.bytechef.automation.configuration.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.automation.configuration.config.ProjectIntTestConfiguration;
import com.bytechef.automation.configuration.config.WorkspaceApiKeyIntTestConfigurationSharedMocks;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.repository.ProjectDeploymentRepository;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.automation.configuration.security.ResourceOwnershipResolver.ResourceOwner;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.constant.AuthorityConstants;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = ProjectIntTestConfiguration.class)
@WorkspaceApiKeyIntTestConfigurationSharedMocks
class ProjectDeploymentOwnershipResolverIntTest {

    @Autowired
    private PermissionService permissionService;

    @Autowired
    private ProjectDeploymentOwnershipResolver projectDeploymentOwnershipResolver;

    @Autowired
    private ProjectDeploymentRepository projectDeploymentRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private List<ResourceOwnershipResolver> resourceOwnershipResolvers;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    private long projectDeploymentId;
    private long workspaceId;

    @BeforeEach
    void beforeEach() {
        Workspace workspace = workspaceRepository.save(new Workspace("deployment-ownership"));

        workspaceId = workspace.getId();

        Project project = projectRepository.save(
            Project.builder()
                .name("deployment-ownership")
                .workspaceId(workspaceId)
                .build());

        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnvironment(Environment.DEVELOPMENT);
        projectDeployment.setName("deployment-ownership");
        projectDeployment.setProjectId(project.getId());
        projectDeployment.setProjectVersion(1);
        projectDeployment.setUuid(UUID.randomUUID());

        projectDeployment = projectDeploymentRepository.save(projectDeployment);

        projectDeploymentId = projectDeployment.getId();

        SecurityContextHolder.getContext()
            .setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                    "member@localhost.com", null, List.of(new SimpleGrantedAuthority(AuthorityConstants.USER))));
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();

        projectDeploymentRepository.deleteAll();
        projectRepository.deleteAll();
        workspaceRepository.deleteById(workspaceId);
    }

    @Test
    void testResourceType() {
        assertThat(projectDeploymentOwnershipResolver.resourceType()).isEqualTo("ProjectDeployment");
        assertThat(resourceOwnershipResolvers)
            .filteredOn(
                resourceOwnershipResolver -> "ProjectDeployment".equals(resourceOwnershipResolver.resourceType()))
            .containsExactly(projectDeploymentOwnershipResolver);
    }

    @Test
    void testResolvesTheWorkspaceOfTheDeploymentsProject() {
        assertThat(projectDeploymentOwnershipResolver.resolveOwner(projectDeploymentId))
            .isEqualTo(ResourceOwner.ofWorkspace(workspaceId));
        assertThat(permissionService.hasResourceScope(projectDeploymentId, "ProjectDeployment", "DEPLOYMENT_PUSH"))
            .isTrue();
    }

    @Test
    void testAnUnknownDeploymentHasNoOwner() {
        assertThat(projectDeploymentOwnershipResolver.resolveOwner(Long.MAX_VALUE)).isEqualTo(ResourceOwner.unknown());
        assertThat(permissionService.hasResourceScope(Long.MAX_VALUE, "ProjectDeployment", "DEPLOYMENT_PUSH"))
            .isFalse();
    }
}

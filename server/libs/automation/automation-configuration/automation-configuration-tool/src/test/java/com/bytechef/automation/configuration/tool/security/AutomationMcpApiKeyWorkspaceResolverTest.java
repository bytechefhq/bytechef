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

package com.bytechef.automation.configuration.tool.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.WorkspaceApiKeyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * @author Ivica Cardic
 */
class AutomationMcpApiKeyWorkspaceResolverTest {

    private static final long WORKSPACE_ID = 3L;

    private final StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();
    private final PermissionService permissionService = mock(PermissionService.class);

    private AutomationMcpApiKeyWorkspaceResolver automationMcpApiKeyWorkspaceResolver;

    @BeforeEach
    void beforeEach() {
        automationMcpApiKeyWorkspaceResolver = new AutomationMcpApiKeyWorkspaceResolver(
            beanFactory.getBeanProvider(PermissionService.class),
            beanFactory.getBeanProvider(WorkspaceApiKeyService.class));
    }

    @Test
    void testIsCurrentUserWorkspaceMemberForAMemberWithoutABuiltInRole() {
        beanFactory.addBean("permissionService", permissionService);

        when(permissionService.isCurrentUserWorkspaceMember(WORKSPACE_ID)).thenReturn(true);
        when(permissionService.getMyWorkspaceRole(WORKSPACE_ID)).thenReturn(null);

        assertThat(automationMcpApiKeyWorkspaceResolver.isCurrentUserWorkspaceMember(WORKSPACE_ID)).isTrue();
    }

    @Test
    void testIsCurrentUserWorkspaceMemberFalseForNonMember() {
        beanFactory.addBean("permissionService", permissionService);

        assertThat(automationMcpApiKeyWorkspaceResolver.isCurrentUserWorkspaceMember(WORKSPACE_ID)).isFalse();
    }

    @Test
    void testIsCurrentUserWorkspaceMemberFalseWithoutAPermissionService() {
        assertThat(automationMcpApiKeyWorkspaceResolver.isCurrentUserWorkspaceMember(WORKSPACE_ID)).isFalse();
    }
}

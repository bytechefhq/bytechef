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

package com.bytechef.automation.search.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.search.SearchAssetProvider;
import com.bytechef.automation.search.SearchAssetType;
import com.bytechef.automation.search.SearchResult;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class AutomationSearchFacadeTest {

    private static final Set<SearchAssetType> ALL_TYPES = EnumSet.allOf(SearchAssetType.class);
    private static final long FIRST_WORKSPACE_ID = 1049L;
    private static final long PRODUCTION_ID = Environment.PRODUCTION.ordinal();
    private static final long SECOND_WORKSPACE_ID = 1050L;

    private final SearchAssetProvider agentSearchAssetProvider = mock(SearchAssetProvider.class);
    private final SearchAssetProvider connectionSearchAssetProvider = mock(SearchAssetProvider.class);
    private final PermissionService permissionService = mock(PermissionService.class);
    private final UserService userService = mock(UserService.class);
    private final WorkspaceFacade workspaceFacade = mock(WorkspaceFacade.class);

    private AutomationSearchFacade automationSearchFacade;

    @BeforeEach
    void beforeEach() {
        Workspace firstWorkspace = mock(Workspace.class);
        Workspace secondWorkspace = mock(Workspace.class);
        User user = mock(User.class);

        when(firstWorkspace.getId()).thenReturn(FIRST_WORKSPACE_ID);
        when(secondWorkspace.getId()).thenReturn(SECOND_WORKSPACE_ID);
        when(user.getId()).thenReturn(7L);
        when(userService.getCurrentUser()).thenReturn(user);
        when(workspaceFacade.getUserWorkspaces(7L)).thenReturn(List.of(firstWorkspace, secondWorkspace));

        when(agentSearchAssetProvider.getAssetType()).thenReturn(SearchAssetType.AI_AGENT);
        when(connectionSearchAssetProvider.getAssetType()).thenReturn(SearchAssetType.CONNECTION);

        automationSearchFacade = new AutomationSearchFacadeImpl(
            permissionService, List.of(agentSearchAssetProvider, connectionSearchAssetProvider), userService,
            workspaceFacade);
    }

    @Test
    void testATypeTheUserMayNotViewIsNotSearched() {
        when(permissionService.hasWorkspaceScope(FIRST_WORKSPACE_ID, "AGENT_VIEW")).thenReturn(true);

        SearchResult<?> agentSearchResult = mock(SearchResult.class);

        doReturn(List.of(agentSearchResult)).when(agentSearchAssetProvider)
            .search("slack", 10, Set.of(FIRST_WORKSPACE_ID), PRODUCTION_ID);

        List<SearchResult<?>> searchResults = automationSearchFacade.search(
            "slack", 10, ALL_TYPES, FIRST_WORKSPACE_ID, PRODUCTION_ID);

        assertThat(searchResults).hasSize(1)
            .first()
            .isSameAs(agentSearchResult);

        verifyNotSearched(connectionSearchAssetProvider);
    }

    @Test
    void testOnlyWorkspacesWhereTheUserMayViewTheTypeAreSearched() {
        when(permissionService.hasWorkspaceScope(SECOND_WORKSPACE_ID, "AGENT_VIEW")).thenReturn(true);

        automationSearchFacade.search("slack", 10, Set.of(SearchAssetType.AI_AGENT), null, PRODUCTION_ID);

        verify(agentSearchAssetProvider).search("slack", 10, Set.of(SECOND_WORKSPACE_ID), PRODUCTION_ID);
    }

    @Test
    void testATypeBoundToAnEnvironmentIsCheckedInTheSearchedEnvironment() {
        when(permissionService.hasWorkspaceScope(FIRST_WORKSPACE_ID, "CONNECTION_VIEW")).thenReturn(true);
        when(permissionService.hasWorkspaceScope(FIRST_WORKSPACE_ID, "CONNECTION_VIEW", Environment.DEVELOPMENT))
            .thenReturn(true);

        long developmentId = Environment.DEVELOPMENT.ordinal();

        automationSearchFacade.search("slack", 10, ALL_TYPES, FIRST_WORKSPACE_ID, PRODUCTION_ID);

        verifyNotSearched(connectionSearchAssetProvider);

        automationSearchFacade.search("slack", 10, ALL_TYPES, FIRST_WORKSPACE_ID, developmentId);

        verify(connectionSearchAssetProvider).search("slack", 10, Set.of(FIRST_WORKSPACE_ID), developmentId);
    }

    @Test
    void testATypeBoundToAnEnvironmentNeedsEveryEnvironmentWhenNoneIsNamed() {
        when(permissionService.hasWorkspaceScope(FIRST_WORKSPACE_ID, "CONNECTION_VIEW")).thenReturn(true);
        when(permissionService.hasWorkspaceScopeInEveryEnvironment(SECOND_WORKSPACE_ID, "CONNECTION_VIEW"))
            .thenReturn(true);

        automationSearchFacade.search("slack", 10, ALL_TYPES, null, null);

        verify(connectionSearchAssetProvider).search("slack", 10, Set.of(SECOND_WORKSPACE_ID), null);
    }

    @Test
    void testAnUnknownEnvironmentFindsNothingBoundToAnEnvironment() {
        when(permissionService.hasWorkspaceScope(FIRST_WORKSPACE_ID, "CONNECTION_VIEW")).thenReturn(true);
        when(permissionService.hasWorkspaceScopeInEveryEnvironment(FIRST_WORKSPACE_ID, "CONNECTION_VIEW"))
            .thenReturn(true);

        assertThat(automationSearchFacade.search("slack", 10, ALL_TYPES, FIRST_WORKSPACE_ID, 99L)).isEmpty();

        verifyNotSearched(connectionSearchAssetProvider);
    }

    private static void verifyNotSearched(SearchAssetProvider searchAssetProvider) {
        verify(searchAssetProvider, never()).search(anyString(), anyInt(), any(), any());
    }
}

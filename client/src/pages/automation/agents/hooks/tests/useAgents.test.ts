import useAgents from '@/pages/automation/agents/hooks/useAgents';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {type WorkspaceScopePermissionStateType, permissionStore} from '@/shared/stores/usePermissionStore';
import {renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const WORKSPACE_ID = 42;

const {useAiAgentsQuery} = vi.hoisted(() => ({useAiAgentsQuery: vi.fn()}));

vi.mock('@/shared/middleware/graphql', () => ({useAiAgentsQuery}));

function setScopeState(scopeState: WorkspaceScopePermissionStateType): void {
    permissionStore.setState({
        workspaceScopeStates: {[WORKSPACE_ID]: {[DEVELOPMENT_ENVIRONMENT]: scopeState}},
    });
}

describe('useAgents', () => {
    beforeEach(() => {
        useAiAgentsQuery.mockReset();
        useAiAgentsQuery.mockReturnValue({data: undefined, error: null, isLoading: false});

        applicationInfoStore.setState({application: {edition: EditionType.EE}});
        authenticationStore.setState({
            account: {authorities: ['ROLE_USER'], login: 'tester'} as never,
            authenticated: true,
        });
        environmentStore.setState({currentEnvironmentId: DEVELOPMENT_ENVIRONMENT});
        useWorkspaceStore.setState({currentWorkspaceId: WORKSPACE_ID});
    });

    it('does not request the list from a member without AGENT_VIEW', () => {
        setScopeState({scopes: ['WORKFLOW_VIEW'], status: 'loaded'});

        const {result} = renderHook(() => useAgents());

        expect(useAiAgentsQuery).toHaveBeenLastCalledWith({workspaceId: '42'}, {enabled: false});
        expect(result.current.agents).toEqual([]);
        expect(result.current.agentsIsLoading).toBe(false);
    });

    it('requests the list for a member with AGENT_VIEW', () => {
        setScopeState({scopes: ['AGENT_VIEW'], status: 'loaded'});

        renderHook(() => useAgents());

        expect(useAiAgentsQuery).toHaveBeenLastCalledWith({workspaceId: '42'}, {enabled: true});
    });

    it('reports loading while the scopes load', () => {
        setScopeState({status: 'loading'});

        const {result} = renderHook(() => useAgents());

        expect(useAiAgentsQuery).toHaveBeenLastCalledWith({workspaceId: '42'}, {enabled: false});
        expect(result.current.agentsIsLoading).toBe(true);
    });

    it('leaves the decision to the server when the scopes failed to load', () => {
        setScopeState({status: 'error'});

        renderHook(() => useAgents());

        expect(useAiAgentsQuery).toHaveBeenLastCalledWith({workspaceId: '42'}, {enabled: true});
    });
});

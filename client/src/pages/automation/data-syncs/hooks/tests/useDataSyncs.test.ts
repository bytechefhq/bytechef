import useDataSyncs from '@/pages/automation/data-syncs/hooks/useDataSyncs';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {type WorkspaceScopePermissionStateType, permissionStore} from '@/shared/stores/usePermissionStore';
import {renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const WORKSPACE_ID = 42;

const {useDataSyncsQuery} = vi.hoisted(() => ({useDataSyncsQuery: vi.fn()}));

vi.mock('@/shared/middleware/graphql', () => ({useDataSyncsQuery}));

function setScopeState(scopeState: WorkspaceScopePermissionStateType): void {
    permissionStore.setState({
        workspaceScopeStates: {[WORKSPACE_ID]: {[DEVELOPMENT_ENVIRONMENT]: scopeState}},
    });
}

describe('useDataSyncs', () => {
    beforeEach(() => {
        useDataSyncsQuery.mockReset();
        useDataSyncsQuery.mockReturnValue({data: undefined, error: null, isLoading: false});

        applicationInfoStore.setState({application: {edition: EditionType.EE}});
        authenticationStore.setState({
            account: {authorities: ['ROLE_USER'], login: 'tester'} as never,
            authenticated: true,
        });
        environmentStore.setState({currentEnvironmentId: DEVELOPMENT_ENVIRONMENT});
        useWorkspaceStore.setState({currentWorkspaceId: WORKSPACE_ID});
    });

    it('does not request the list from a member without DATA_SYNC_VIEW', () => {
        setScopeState({scopes: ['WORKFLOW_VIEW'], status: 'loaded'});

        const {result} = renderHook(() => useDataSyncs());

        expect(useDataSyncsQuery).toHaveBeenLastCalledWith({workspaceId: '42'}, {enabled: false});
        expect(result.current.dataSyncs).toEqual([]);
        expect(result.current.dataSyncsIsLoading).toBe(false);
    });

    it('requests the list for a member with DATA_SYNC_VIEW', () => {
        setScopeState({scopes: ['DATA_SYNC_VIEW'], status: 'loaded'});

        renderHook(() => useDataSyncs());

        expect(useDataSyncsQuery).toHaveBeenLastCalledWith({workspaceId: '42'}, {enabled: true});
    });

    it('reports loading while the scopes load', () => {
        setScopeState({status: 'loading'});

        const {result} = renderHook(() => useDataSyncs());

        expect(useDataSyncsQuery).toHaveBeenLastCalledWith({workspaceId: '42'}, {enabled: false});
        expect(result.current.dataSyncsIsLoading).toBe(true);
    });

    it('leaves the decision to the server when the scopes failed to load', () => {
        setScopeState({status: 'error'});

        renderHook(() => useDataSyncs());

        expect(useDataSyncsQuery).toHaveBeenLastCalledWith({workspaceId: '42'}, {enabled: true});
    });
});

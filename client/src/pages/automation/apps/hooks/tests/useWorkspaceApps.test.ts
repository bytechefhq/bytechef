import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {permissionStore} from '@/shared/stores/usePermissionStore';
import {renderHook} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useWorkspaceApps from '../useWorkspaceApps';

vi.mock('@/shared/middleware/graphql', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql')),
    useWorkspaceAppsQuery: vi.fn(() => ({data: {apps: [{id: '5', projectId: '3'}]}})),
}));

const {useWorkspaceAppsQuery} = await import('@/shared/middleware/graphql');

const grantScopes = (scopes: string[]) =>
    permissionStore
        .getState()
        .setWorkspaceScopePermissions(7, environmentStore.getState().currentEnvironmentId, scopes);

describe('useWorkspaceApps', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        applicationInfoStore.setState({application: {edition: EditionType.EE}} as never);
        useWorkspaceStore.setState({currentWorkspaceId: 7});
        permissionStore.getState().clearPermissions();
    });

    it('lists the apps of the workspace for someone who may view them', () => {
        grantScopes(['APP_VIEW']);

        const {result} = renderHook(() => useWorkspaceApps());

        expect(vi.mocked(useWorkspaceAppsQuery)).toHaveBeenLastCalledWith({workspaceId: '7'}, {enabled: true});
        expect(result.current.appsEnabled).toBe(true);
        expect(result.current.apps).toHaveLength(1);
    });

    it('asks for nothing and turns apps off for someone who may not view them', () => {
        grantScopes(['PROJECT_PUBLISH']);

        const {result} = renderHook(() => useWorkspaceApps());

        expect(vi.mocked(useWorkspaceAppsQuery)).toHaveBeenLastCalledWith({workspaceId: '7'}, {enabled: false});
        expect(result.current.appsEnabled).toBe(false);
        expect(result.current.apps).toEqual([]);
    });
});

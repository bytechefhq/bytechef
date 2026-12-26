import {APP_ENVIRONMENT_ENUMS, DATA_TABLE_EDIT_SCOPE, DATA_TABLE_VIEW_SCOPE} from '@/pages/automation/apps/constants';
import {useMyWorkspaceScopesQuery} from '@/shared/middleware/graphql';

export interface AppNeedListScopesI {
    apiCollections: boolean;
    connections: boolean;
    editTables: boolean;
    failed: boolean;
    loading: boolean;
    projectDeployments: boolean;
    projects: boolean;
    tables: boolean;
}

interface AppNeedListTargetI {
    environmentId: string;
    workspaceId: string;
}

export default function useAppNeedListScopes(target: AppNeedListTargetI): AppNeedListScopesI {
    const {data, isError} = useMyWorkspaceScopesQuery({
        environment: APP_ENVIRONMENT_ENUMS[Number(target.environmentId)],
        workspaceId: target.workspaceId,
    });

    const scopes = data?.myWorkspaceScopes ?? [];

    return {
        apiCollections: scopes.includes('API_PLATFORM_VIEW'),
        connections: scopes.includes('CONNECTION_VIEW'),
        editTables: scopes.includes(DATA_TABLE_EDIT_SCOPE),
        failed: !data && isError,
        loading: !data && !isError,
        projectDeployments: scopes.includes('DEPLOYMENT_VIEW'),
        projects: scopes.includes('WORKFLOW_VIEW'),
        tables: scopes.includes(DATA_TABLE_VIEW_SCOPE),
    };
}

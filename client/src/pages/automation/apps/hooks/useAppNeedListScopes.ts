import {DATA_TABLE_EDIT_SCOPE, DATA_TABLE_VIEW_SCOPE} from '@/pages/automation/apps/constants';
import useAppWorkspaceScopes from '@/pages/automation/apps/hooks/useAppWorkspaceScopes';

export interface AppNeedListScopesI {
    apiCollections: boolean;
    connections: boolean;
    editTables: boolean;
    projectDeployments: boolean;
    projects: boolean;
    tables: boolean;
}

interface AppNeedListTargetI {
    environmentId: string;
    workspaceId: string;
}

export default function useAppNeedListScopes(target: AppNeedListTargetI): AppNeedListScopesI {
    const hasApiCollectionScope = useAppWorkspaceScopes([target], 'API_PLATFORM_VIEW');
    const hasConnectionScope = useAppWorkspaceScopes([target], 'CONNECTION_VIEW');
    const hasDeploymentScope = useAppWorkspaceScopes([target], 'DEPLOYMENT_VIEW');
    const hasTableEditScope = useAppWorkspaceScopes([target], DATA_TABLE_EDIT_SCOPE);
    const hasTableScope = useAppWorkspaceScopes([target], DATA_TABLE_VIEW_SCOPE);
    const hasWorkflowScope = useAppWorkspaceScopes([target], 'WORKFLOW_VIEW');

    return {
        apiCollections: hasApiCollectionScope(target.workspaceId, target.environmentId),
        connections: hasConnectionScope(target.workspaceId, target.environmentId),
        editTables: hasTableEditScope(target.workspaceId, target.environmentId),
        projectDeployments: hasDeploymentScope(target.workspaceId, target.environmentId),
        projects: hasWorkflowScope(target.workspaceId, target.environmentId),
        tables: hasTableScope(target.workspaceId, target.environmentId),
    };
}

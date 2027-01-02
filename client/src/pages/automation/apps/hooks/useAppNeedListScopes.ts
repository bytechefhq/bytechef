import useAppWorkspaceScopes from '@/pages/automation/apps/hooks/useAppWorkspaceScopes';

export interface AppNeedListScopesI {
    apiCollections: boolean;
    connections: boolean;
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
    const hasTableScope = useAppWorkspaceScopes([target], 'DATA_TABLE_VIEW');
    const hasWorkflowScope = useAppWorkspaceScopes([target], 'WORKFLOW_VIEW');

    return {
        apiCollections: hasApiCollectionScope(target.workspaceId, target.environmentId),
        connections: hasConnectionScope(target.workspaceId, target.environmentId),
        projectDeployments: hasDeploymentScope(target.workspaceId, target.environmentId),
        projects: hasWorkflowScope(target.workspaceId, target.environmentId),
        tables: hasTableScope(target.workspaceId, target.environmentId),
    };
}

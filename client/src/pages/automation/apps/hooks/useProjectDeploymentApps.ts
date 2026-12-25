import {
    APP_DEPLOYMENT_POLL_INTERVAL_MILLIS,
    APP_DEPLOY_SCOPE,
    APP_MANAGE_SCOPE,
    APP_VIEW_SCOPE,
    isAppDeploymentInProgress,
} from '@/pages/automation/apps/constants';
import useAppWorkspaceScopes, {AppWorkspaceScopeTargetI} from '@/pages/automation/apps/hooks/useAppWorkspaceScopes';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import useEeEdition from '@/shared/edition/useEeEdition';
import {
    AppDeploymentStatus,
    ProjectDeploymentAppsQuery,
    useProjectDeploymentAppsQuery,
} from '@/shared/middleware/graphql';
import {useMemo} from 'react';

export type ProjectDeploymentAppInstanceType = ProjectDeploymentAppsQuery['projectDeploymentApps'][number];

export interface ProjectDeploymentRefI {
    enabled?: boolean;
    environmentId?: number;
    id?: number;
    name?: string;
    projectId?: number;
    projectVersion?: number;
}

const JUST_FINISHED_MILLIS = 60_000;

const isWaitingToBecomeCurrent = ({currentDeployment, deployments}: ProjectDeploymentAppInstanceType) => {
    const latestRelease = deployments[0];

    if (
        latestRelease?.status !== AppDeploymentStatus.Ready ||
        latestRelease.id === currentDeployment?.id ||
        !latestRelease.finishedDate
    ) {
        return false;
    }

    return Date.now() - new Date(latestRelease.finishedDate).getTime() < JUST_FINISHED_MILLIS;
};

export const projectDeploymentAppsRefetchInterval = (query: {state: {data?: ProjectDeploymentAppsQuery}}) =>
    (query.state.data?.projectDeploymentApps ?? []).some(
        (appInstance) =>
            appInstance.deployments.some((appRelease) => isAppDeploymentInProgress(appRelease.status)) ||
            isWaitingToBecomeCurrent(appInstance)
    )
        ? APP_DEPLOYMENT_POLL_INTERVAL_MILLIS
        : false;

const toScopeTargets = (
    eeEdition: boolean,
    currentWorkspaceId: number | undefined,
    projectDeployment: ProjectDeploymentRefI
): AppWorkspaceScopeTargetI[] =>
    eeEdition && currentWorkspaceId !== undefined && projectDeployment.environmentId !== undefined
        ? [{environmentId: String(projectDeployment.environmentId), workspaceId: String(currentWorkspaceId)}]
        : [];

export default function useProjectDeploymentApps(projectDeployment: ProjectDeploymentRefI, enabled = true) {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const eeEdition = useEeEdition();

    const hasViewScope = useAppWorkspaceScopes(
        toScopeTargets(eeEdition, currentWorkspaceId, projectDeployment),
        APP_VIEW_SCOPE
    );
    const hasDeployScope = useAppWorkspaceScopes(
        toScopeTargets(eeEdition, currentWorkspaceId, projectDeployment),
        APP_DEPLOY_SCOPE
    );
    const hasManageScope = useAppWorkspaceScopes(
        toScopeTargets(eeEdition, currentWorkspaceId, projectDeployment),
        APP_MANAGE_SCOPE
    );

    const {data, error, isLoading} = useProjectDeploymentAppsQuery(
        {projectDeploymentId: String(projectDeployment.id ?? '')},
        {
            enabled:
                enabled &&
                eeEdition &&
                currentWorkspaceId !== undefined &&
                projectDeployment.id !== undefined &&
                hasViewScope(String(currentWorkspaceId), String(projectDeployment.environmentId ?? '')),
            refetchInterval: projectDeploymentAppsRefetchInterval,
        }
    );

    const workspaceId = currentWorkspaceId !== undefined ? String(currentWorkspaceId) : undefined;
    const environmentId = projectDeployment.environmentId !== undefined ? String(projectDeployment.environmentId) : '';

    const appsEnabled =
        eeEdition && !!workspaceId && projectDeployment.id !== undefined && hasViewScope(workspaceId, environmentId);

    const appInstances = useMemo(
        () =>
            appsEnabled
                ? [...(data?.projectDeploymentApps ?? [])].sort((first, second) =>
                      first.app.name.localeCompare(second.app.name)
                  )
                : [],
        [appsEnabled, data]
    );

    return {
        appInstances,
        appsEnabled,
        canDeploy: appsEnabled && hasDeployScope(workspaceId!, environmentId),
        canManage: appsEnabled && hasManageScope(workspaceId!, environmentId),
        error,
        isLoading: appsEnabled && enabled && isLoading,
    };
}

import useAppManageScopes from '@/pages/automation/apps/hooks/useAppManageScopes';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';

const DEVELOPMENT_ENVIRONMENT_ID = String(DEVELOPMENT_ENVIRONMENT);

export default function useCanCreateApps(workspaceId?: number) {
    const targetWorkspaceId = String(workspaceId);

    const canManageApps = useAppManageScopes(
        workspaceId === undefined ? [] : [{environmentId: DEVELOPMENT_ENVIRONMENT_ID, workspaceId: targetWorkspaceId}]
    );

    return canManageApps(targetWorkspaceId, DEVELOPMENT_ENVIRONMENT_ID);
}

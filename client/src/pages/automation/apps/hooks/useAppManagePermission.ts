import {APP_MANAGE_SCOPE} from '@/pages/automation/apps/constants';
import {EnvironmentEnum, useMyWorkspaceScopesQuery} from '@/shared/middleware/graphql';

export interface AppManagePermissionI {
    canManage: boolean;
    permissionFailed: boolean;
    permissionPending: boolean;
    retryPermission: () => void;
}

const useAppManagePermission = (workspaceId: number | undefined, enabled = true): AppManagePermissionI => {
    const {data, isError, refetch} = useMyWorkspaceScopesQuery(
        {environment: EnvironmentEnum.Development, workspaceId: String(workspaceId)},
        {enabled: enabled && workspaceId != null}
    );

    return {
        canManage: !!data?.myWorkspaceScopes.includes(APP_MANAGE_SCOPE),
        permissionFailed: !data && isError,
        permissionPending: !data && !isError,
        retryPermission: () => void refetch(),
    };
};

export default useAppManagePermission;

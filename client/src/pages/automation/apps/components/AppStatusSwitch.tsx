import Switch from '@/components/Switch/Switch';
import {APP_ENVIRONMENT_IDS, APP_STATUS_LABELS} from '@/pages/automation/apps/constants';
import useAppManageScopes from '@/pages/automation/apps/hooks/useAppManageScopes';
import useInvalidateAppDeploymentQueries from '@/pages/automation/apps/hooks/useInvalidateAppDeploymentQueries';
import {App, AppStatus, useUpdateAppStatusMutation} from '@/shared/middleware/graphql';

interface AppStatusSwitchProps {
    app: Pick<App, 'id' | 'name' | 'status' | 'workspaceId'>;
}

const AppStatusSwitch = ({app}: AppStatusSwitchProps) => {
    const invalidateAppDeploymentQueries = useInvalidateAppDeploymentQueries();

    const canManageApps = useAppManageScopes(
        APP_ENVIRONMENT_IDS.map((environmentId) => ({
            environmentId: String(environmentId),
            workspaceId: app.workspaceId,
        }))
    );

    const canChangeStatus = APP_ENVIRONMENT_IDS.every((environmentId) =>
        canManageApps(app.workspaceId, String(environmentId))
    );

    const updateAppStatusMutation = useUpdateAppStatusMutation({onSuccess: invalidateAppDeploymentQueries});

    return (
        <div className="flex items-center gap-2">
            <span className="text-xs text-content-neutral-secondary">{APP_STATUS_LABELS[app.status]}</span>

            <Switch
                aria-label={`${app.name} active`}
                checked={app.status === AppStatus.Active}
                disabled={!canChangeStatus || app.status === AppStatus.Archived}
                onCheckedChange={(checked) =>
                    updateAppStatusMutation.mutate({
                        id: app.id,
                        status: checked ? AppStatus.Active : AppStatus.Suspended,
                    })
                }
            />
        </div>
    );
};

export default AppStatusSwitch;

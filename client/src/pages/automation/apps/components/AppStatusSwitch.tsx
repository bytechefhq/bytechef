import Switch from '@/components/Switch/Switch';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {APP_ENVIRONMENT_IDS, APP_STATUS_LABELS} from '@/pages/automation/apps/constants';
import useAppManageScopes from '@/pages/automation/apps/hooks/useAppManageScopes';
import useInvalidateAppDeploymentQueries from '@/pages/automation/apps/hooks/useInvalidateAppDeploymentQueries';
import {App, AppStatus, useUpdateAppStatusMutation} from '@/shared/middleware/graphql';

const STATUS_HINT =
    'On: people can use this app where it is deployed. Off: it stops in every environment, also in the preview.';

const DRAFT_HINT = 'A new app. Its preview works. Switch it on so that it can appear in the App Portal.';

const getStatusHint = (status: AppStatus) => (status === AppStatus.Draft ? DRAFT_HINT : STATUS_HINT);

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
        <Tooltip>
            <TooltipTrigger asChild>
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
            </TooltipTrigger>

            <TooltipContent>{getStatusHint(app.status)}</TooltipContent>
        </Tooltip>
    );
};

export default AppStatusSwitch;

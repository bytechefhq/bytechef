import Switch from '@/components/Switch/Switch';
import useInvalidateAppDeploymentQueries from '@/pages/automation/apps/hooks/useInvalidateAppDeploymentQueries';
import {ProjectDeploymentAppInstanceType} from '@/pages/automation/apps/hooks/useProjectDeploymentApps';
import {useEnableAppInstanceMutation} from '@/shared/middleware/graphql';

interface AppInstanceEnableSwitchProps {
    appInstance: ProjectDeploymentAppInstanceType;
    canDeploy: boolean;
    hasMissingNeeds: boolean;
}

const AppInstanceEnableSwitch = ({appInstance, canDeploy, hasMissingNeeds}: AppInstanceEnableSwitchProps) => {
    const invalidateAppDeploymentQueries = useInvalidateAppDeploymentQueries();

    const enableAppInstanceMutation = useEnableAppInstanceMutation({onSettled: invalidateAppDeploymentQueries});

    return (
        <Switch
            aria-label={`Enable app ${appInstance.app.name}`}
            checked={appInstance.enabled}
            disabled={
                !canDeploy ||
                (!appInstance.enabled && (!appInstance.inVersion || hasMissingNeeds)) ||
                enableAppInstanceMutation.isPending
            }
            onCheckedChange={(checked) => enableAppInstanceMutation.mutate({enable: checked, id: appInstance.id})}
        />
    );
};

export default AppInstanceEnableSwitch;

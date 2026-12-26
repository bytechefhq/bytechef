import {ProjectDeploymentAppInstanceType} from '@/pages/automation/apps/hooks/useProjectDeploymentApps';
import {AppDeploymentStatus, AppHostingTarget} from '@/shared/middleware/graphql';

const getLiveProjectVersions = ({
    currentDeployment,
    deploymentConnectionId,
    deployments,
    hostingTarget,
    projectVersion,
}: Pick<
    ProjectDeploymentAppInstanceType,
    'currentDeployment' | 'deploymentConnectionId' | 'deployments' | 'hostingTarget' | 'projectVersion'
>): (number | null | undefined)[] => {
    if (hostingTarget === AppHostingTarget.Bytechef || !deploymentConnectionId) {
        return [projectVersion];
    }

    return [
        currentDeployment?.appVersion.projectVersion ?? projectVersion,
        ...deployments
            .filter(({status}) => status === AppDeploymentStatus.Building)
            .map(({appVersion}) => appVersion.projectVersion),
    ];
};

export default getLiveProjectVersions;

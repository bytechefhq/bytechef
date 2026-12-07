import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import useNavigateInEnvironment from '@/shared/hooks/useNavigateInEnvironment';
import {useCallback} from 'react';

interface UseOpenSavedProjectDeploymentProps {
    onDevelopmentDeploymentSaved: (projectDeploymentId: number) => void;
    projectId?: number;
}

export default function useOpenSavedProjectDeployment({
    onDevelopmentDeploymentSaved,
    projectId,
}: UseOpenSavedProjectDeploymentProps) {
    const navigateInEnvironment = useNavigateInEnvironment();

    return useCallback(
        (projectDeploymentId: number, environmentId?: number) => {
            if (environmentId === undefined || environmentId === DEVELOPMENT_ENVIRONMENT) {
                onDevelopmentDeploymentSaved(projectDeploymentId);

                return;
            }

            const search = projectId != null ? `?projectId=${projectId}` : '';

            navigateInEnvironment(environmentId, `/automation/deployments${search}`, {state: {projectDeploymentId}});
        },
        [navigateInEnvironment, onDevelopmentDeploymentSaved, projectId]
    );
}

import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {useEnvironmentTransitionPending} from '@/shared/navigation/environmentHistory';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {ReactNode} from 'react';
import {Navigate, useLocation, useSearchParams} from 'react-router-dom';

interface DevelopmentProjectDeploymentsRedirectProps {
    children: ReactNode;
    projectsPath?: string;
}

const DevelopmentProjectDeploymentsRedirect = ({
    children,
    projectsPath = '/automation/projects',
}: DevelopmentProjectDeploymentsRedirectProps) => {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const environmentTransitionPending = useEnvironmentTransitionPending();

    const location = useLocation();
    const [searchParams] = useSearchParams();

    if (currentEnvironmentId !== DEVELOPMENT_ENVIRONMENT) {
        return <>{children}</>;
    }

    if (environmentTransitionPending) {
        return null;
    }

    const projectId = searchParams.get('projectId');

    return (
        <Navigate
            replace
            state={location.state}
            to={projectId ? `${projectsPath}?projectId=${projectId}&tab=deployments` : projectsPath}
        />
    );
};

export default DevelopmentProjectDeploymentsRedirect;

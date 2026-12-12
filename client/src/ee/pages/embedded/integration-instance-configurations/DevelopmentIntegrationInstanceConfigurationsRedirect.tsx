import useIntegrationsListPath from '@/ee/pages/embedded/integrations/hooks/useIntegrationsListPath';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {useEnvironmentTransitionPending} from '@/shared/navigation/environmentHistory';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {ReactNode} from 'react';
import {Navigate, useLocation, useSearchParams} from 'react-router-dom';

interface DevelopmentIntegrationInstanceConfigurationsRedirectProps {
    children: ReactNode;
}

const DevelopmentIntegrationInstanceConfigurationsRedirect = ({
    children,
}: DevelopmentIntegrationInstanceConfigurationsRedirectProps) => {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const environmentTransitionPending = useEnvironmentTransitionPending();
    const integrationsListPath = useIntegrationsListPath();

    const location = useLocation();
    const [searchParams] = useSearchParams();

    if (currentEnvironmentId !== DEVELOPMENT_ENVIRONMENT) {
        return <>{children}</>;
    }

    if (environmentTransitionPending) {
        return null;
    }

    const integrationId = searchParams.get('integrationId');

    return (
        <Navigate
            replace
            state={location.state}
            to={
                integrationId
                    ? `${integrationsListPath}?integrationId=${integrationId}&tab=configurations`
                    : integrationsListPath
            }
        />
    );
};

export default DevelopmentIntegrationInstanceConfigurationsRedirect;

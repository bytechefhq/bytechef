import useNavigateInEnvironment from '@/shared/hooks/useNavigateInEnvironment';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useCallback} from 'react';
import {To, useLocation, useNavigate} from 'react-router-dom';

export default function useSwitchEnvironment() {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const setCurrentEnvironmentId = useEnvironmentStore((state) => state.setCurrentEnvironmentId);

    const location = useLocation();
    const navigate = useNavigate();
    const navigateInEnvironment = useNavigateInEnvironment();

    return useCallback(
        async (environmentId: number, to?: To) => {
            if (environmentId === currentEnvironmentId) {
                return;
            }

            if (to !== undefined) {
                navigateInEnvironment(environmentId, to);

                return;
            }

            await navigate(
                {hash: location.hash, pathname: location.pathname, search: location.search},
                {flushSync: true, replace: false, state: location.state}
            );

            setCurrentEnvironmentId(environmentId);
        },
        [currentEnvironmentId, location, navigate, navigateInEnvironment, setCurrentEnvironmentId]
    );
}

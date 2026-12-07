import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {withReturnEnvironmentId} from '@/shared/navigation/returnEnvironment';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useCallback} from 'react';
import {flushSync} from 'react-dom';
import {useLocation, useNavigate} from 'react-router-dom';

export default function useNavigateInDevelopment() {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const setCurrentEnvironmentId = useEnvironmentStore((state) => state.setCurrentEnvironmentId);

    const location = useLocation();
    const navigate = useNavigate();

    return useCallback(
        async (path: string) => {
            if (currentEnvironmentId !== DEVELOPMENT_ENVIRONMENT) {
                await navigate(
                    {hash: location.hash, pathname: location.pathname, search: location.search},
                    {
                        flushSync: true,
                        replace: true,
                        state: withReturnEnvironmentId(location.state, currentEnvironmentId),
                    }
                );

                flushSync(() => setCurrentEnvironmentId(DEVELOPMENT_ENVIRONMENT));
            }

            await navigate(path);
        },
        [currentEnvironmentId, location, navigate, setCurrentEnvironmentId]
    );
}

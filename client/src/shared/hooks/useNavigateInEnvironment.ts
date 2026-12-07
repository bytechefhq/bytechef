import {beginEnvironmentTransition} from '@/shared/navigation/environmentHistory';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {useCallback} from 'react';
import {flushSync} from 'react-dom';
import {NavigateOptions, To, useNavigate} from 'react-router-dom';

export default function useNavigateInEnvironment() {
    const navigate = useNavigate();

    return useCallback(
        (environmentId: number, to: To, options?: NavigateOptions) => {
            const {currentEnvironmentId, setCurrentEnvironmentId} = environmentStore.getState();

            if (environmentId !== currentEnvironmentId) {
                beginEnvironmentTransition();

                flushSync(() => setCurrentEnvironmentId(environmentId));
            }

            void navigate(to, options);
        },
        [navigate]
    );
}

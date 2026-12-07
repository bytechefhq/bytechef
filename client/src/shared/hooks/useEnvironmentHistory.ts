import {
    endEnvironmentTransition,
    isEnvironmentTransitionPending,
    recordHistoryEntryEnvironment,
} from '@/shared/navigation/environmentHistory';
import {environmentStore, useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useEffect, useLayoutEffect} from 'react';
import {useLocation} from 'react-router-dom';

export default function useEnvironmentHistory() {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const location = useLocation();

    useLayoutEffect(() => {
        endEnvironmentTransition();

        recordHistoryEntryEnvironment(environmentStore.getState().currentEnvironmentId);
    }, [location.key]);

    useEffect(() => {
        if (!isEnvironmentTransitionPending()) {
            recordHistoryEntryEnvironment(currentEnvironmentId);
        }
    }, [currentEnvironmentId]);
}

import {getReturnEnvironmentId, withoutReturnEnvironmentId} from '@/shared/navigation/returnEnvironment';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useEffect} from 'react';
import {NavigationType, useLocation, useNavigate, useNavigationType} from 'react-router-dom';

export default function useRestoreReturnEnvironment() {
    const setCurrentEnvironmentId = useEnvironmentStore((state) => state.setCurrentEnvironmentId);

    const location = useLocation();
    const navigate = useNavigate();
    const navigationType = useNavigationType();

    useEffect(() => {
        const returnEnvironmentId = getReturnEnvironmentId(location.state);

        if (returnEnvironmentId === undefined || navigationType !== NavigationType.Pop) {
            return;
        }

        setCurrentEnvironmentId(returnEnvironmentId);

        void navigate(
            {hash: location.hash, pathname: location.pathname, search: location.search},
            {replace: true, state: withoutReturnEnvironmentId(location.state)}
        );
    }, [location, navigate, navigationType, setCurrentEnvironmentId]);
}

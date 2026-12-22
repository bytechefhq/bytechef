import {useAuthenticationStore} from '@/shared/stores/useAuthenticationStore';
import {resendTestRunStops} from '@/shared/util/resendTestRunStops';
import {useEffect} from 'react';

export function useResendTestRunStops() {
    const authenticated = useAuthenticationStore((state) => state.authenticated);

    useEffect(() => {
        if (authenticated) {
            resendTestRunStops();
        }
    }, [authenticated]);
}

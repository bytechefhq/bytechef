/* eslint-disable sort-keys */

import {TrustedLogin, TrustedLoginApi} from '@/ee/shared/middleware/embedded/security';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useQuery} from '@tanstack/react-query';

export const TrustedLoginKeys = {
    trustedLogins: ['trustedLogins'] as const,
    environmentTrustedLogins: (environmentId: number) => [...TrustedLoginKeys.trustedLogins, environmentId] as const,
};

export const useGetTrustedLoginsQuery = () => {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    return useQuery<TrustedLogin[], Error>({
        queryKey: TrustedLoginKeys.environmentTrustedLogins(currentEnvironmentId),
        queryFn: () => new TrustedLoginApi().getTrustedLogins({environmentId: currentEnvironmentId}),
    });
};

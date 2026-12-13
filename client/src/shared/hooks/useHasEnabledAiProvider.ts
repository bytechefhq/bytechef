import {useAiDefaultModelQuery} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';

export interface HasEnabledAiProviderStateI {
    hasEnabledAiProvider: boolean;
    isPending: boolean;
}

export const useHasEnabledAiProvider = (): HasEnabledAiProviderStateI => {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const {data, isError, isPending} = useAiDefaultModelQuery({environment: String(currentEnvironmentId)});

    return {
        hasEnabledAiProvider: data?.aiDefaultModel != null,
        isPending: isPending || Boolean(isError),
    };
};

import {ApiCollectionKeys} from '@/ee/shared/mutations/automation/apiCollections.queries';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {useQueryClient} from '@tanstack/react-query';
import {useEffect, useMemo} from 'react';

const useApiCollectionSheet = (apiCollectionId: number | undefined) => {
    const registerPostTurn = useCopilotPostTurnRegistry((state) => state.register);

    const queryClient = useQueryClient();

    const copilotParameters = useMemo(() => ({apiCollectionId}), [apiCollectionId]);

    useEffect(() => {
        return registerPostTurn(Source.API_COLLECTION, () => {
            void queryClient.invalidateQueries({queryKey: ApiCollectionKeys.apiCollections});
        });
    }, [queryClient, registerPostTurn]);

    return {copilotParameters};
};

export default useApiCollectionSheet;

import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {useQueryClient} from '@tanstack/react-query';
import {useEffect} from 'react';

const useKnowledgeBaseCopilotRefresh = () => {
    const registerPostTurn = useCopilotPostTurnRegistry((state) => state.register);

    const queryClient = useQueryClient();

    useEffect(() => {
        return registerPostTurn(Source.KNOWLEDGE_BASE, () => {
            void queryClient.invalidateQueries({queryKey: ['knowledgeBase']});
            void queryClient.invalidateQueries({queryKey: ['knowledgeBases']});
        });
    }, [queryClient, registerPostTurn]);
};

export default useKnowledgeBaseCopilotRefresh;

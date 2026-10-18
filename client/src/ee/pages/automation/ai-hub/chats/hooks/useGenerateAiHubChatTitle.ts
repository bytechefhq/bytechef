import {AI_HUB_CHATS_QUERY_KEY} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {useGenerateAiHubChatTitleMutation} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';

export function useGenerateAiHubChatTitle() {
    const queryClient = useQueryClient();

    return useGenerateAiHubChatTitleMutation({
        onError: (error, variables) =>
            aiHubChatsStore
                .getState()
                .markTitleGenerationFailed(
                    Number(variables.id),
                    error instanceof Error ? error.message : String(error)
                ),
        onSuccess: (_data, variables) => {
            aiHubChatsStore.getState().clearTitleGenerationFailure(Number(variables.id));

            void queryClient.invalidateQueries({queryKey: AI_HUB_CHATS_QUERY_KEY});
        },
    });
}

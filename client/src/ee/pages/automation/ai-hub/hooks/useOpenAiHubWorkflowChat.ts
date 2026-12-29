import {AI_HUB_CHATS_QUERY_KEY} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {aiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useCreateWorkflowChatAiHubChatMutation} from '@/shared/middleware/graphql';
import {environmentStore, useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useQueryClient} from '@tanstack/react-query';
import {useCallback} from 'react';
import {useNavigate} from 'react-router-dom';

export const useOpenAiHubWorkflowChat = () => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const navigate = useNavigate();
    const queryClient = useQueryClient();

    const createWorkflowChatMutation = useCreateWorkflowChatAiHubChatMutation();

    return useCallback(
        async (workflowExecutionId: string, title: string) => {
            if (currentWorkspaceId == null) {
                return;
            }

            let result;

            try {
                result = await createWorkflowChatMutation.mutateAsync({
                    environment: currentEnvironmentId,
                    title,
                    workflowExecutionId,
                    workspaceId: String(currentWorkspaceId),
                });
            } catch {
                return;
            }

            const chat = result.createWorkflowChatAiHubChat;

            void queryClient.invalidateQueries({queryKey: AI_HUB_CHATS_QUERY_KEY});

            if (
                useWorkspaceStore.getState().currentWorkspaceId !== currentWorkspaceId ||
                environmentStore.getState().currentEnvironmentId !== currentEnvironmentId
            ) {
                return;
            }

            aiHubStore.setState({
                chatId: chat.threadId,
                messages: [],
            });

            aiHubChatsStore.getState().setOwnChatId(Number(chat.id));
            aiHubChatsStore.getState().setCurrentChatId(Number(chat.id));

            void navigate(`/automation/ai-hub/chats/${chat.id}`);
        },
        [createWorkflowChatMutation, currentEnvironmentId, currentWorkspaceId, navigate, queryClient]
    );
};

export default useOpenAiHubWorkflowChat;

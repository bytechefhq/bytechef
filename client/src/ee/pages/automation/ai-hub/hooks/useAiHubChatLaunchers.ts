import {AI_HUB_CHATS_QUERY_KEY} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {aiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {ModelPickerWorkflowChatI} from '@/shared/components/ai/model-picker/ModelPicker';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {useLoadWorkspaceScopes} from '@/shared/hooks/useLoadWorkspaceScopes';
import {useCreateWorkflowChatAiHubChatMutation, useWorkspaceChatWorkflowsQuery} from '@/shared/middleware/graphql';
import {environmentStore, useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useQueryClient} from '@tanstack/react-query';
import {useCallback, useMemo} from 'react';
import {useNavigate} from 'react-router-dom';

export interface AiHubWorkflowChatI extends ModelPickerWorkflowChatI {
    projectName: string;
    workflowLabel: string;
}

export interface AiHubChatLaunchersI {
    onSelectWorkflowChat: (workflowExecutionId: string, label: string) => void;
    workflowChats: AiHubWorkflowChatI[];
}

export const useAiHubChatLaunchers = (): AiHubChatLaunchersI => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const navigate = useNavigate();
    const queryClient = useQueryClient();

    useLoadWorkspaceScopes(currentWorkspaceId);

    const canViewWorkflows = useHasWorkspaceScope(currentWorkspaceId, 'WORKFLOW_VIEW');

    const {data: chatWorkflowsData} = useWorkspaceChatWorkflowsQuery(
        {environmentId: String(currentEnvironmentId), workspaceId: String(currentWorkspaceId ?? 0)},
        {enabled: currentWorkspaceId != null && canViewWorkflows}
    );

    const createWorkflowChatMutation = useCreateWorkflowChatAiHubChatMutation();

    const pickerWorkflowChats = useMemo(
        () =>
            (chatWorkflowsData?.workspaceChatWorkflows ?? []).map((chat) => ({
                label: `${chat.projectName} - ${chat.workflowLabel}`,
                projectName: chat.projectName,
                workflowExecutionId: chat.workflowExecutionId,
                workflowLabel: chat.workflowLabel,
            })),
        [chatWorkflowsData]
    );

    const handleSelectWorkflowChat = useCallback(
        async (workflowExecutionId: string, label: string) => {
            if (currentWorkspaceId == null) {
                return;
            }

            let result;

            try {
                result = await createWorkflowChatMutation.mutateAsync({
                    environment: currentEnvironmentId,
                    title: label,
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

            aiHubChatsStore.getState().setCurrentChatId(Number(chat.id));

            void navigate(`/automation/ai-hub/chats/${chat.id}`);
        },
        [createWorkflowChatMutation, currentEnvironmentId, currentWorkspaceId, navigate, queryClient]
    );

    return {
        onSelectWorkflowChat: handleSelectWorkflowChat,
        workflowChats: pickerWorkflowChats,
    };
};

export default useAiHubChatLaunchers;

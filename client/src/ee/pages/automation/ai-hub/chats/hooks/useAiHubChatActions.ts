import {AI_HUB_CHATS_QUERY_KEY, type AiHubChatI} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {isWorkspaceIdKnown} from '@/ee/pages/automation/ai-hub/chats/isWorkspaceIdKnown';
import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {
    aiHubRunStateStore,
    isChatRunning,
} from '@/ee/pages/automation/ai-hub/runtime-providers/stores/useAiHubRunStateStore';
import {aiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {
    AiHubChatStatus,
    useCancelAiHubRunMutation,
    useDeleteAiHubChatMutation,
    useUpdateAiHubChatMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {useState} from 'react';
import {useNavigate} from 'react-router-dom';

export function cancelChatRunIfStreaming(
    chat: Pick<AiHubChatI, 'id' | 'threadId'>,
    workspaceId: number | undefined,
    cancelAiHubRun: (variables: {id: string; runId: string | undefined; workspaceId: string}) => void
): void {
    const runState = aiHubRunStateStore.getState();

    if (!isChatRunning(runState, chat.threadId) || workspaceId == null) {
        return;
    }

    cancelAiHubRun({
        id: String(chat.id),
        runId: runState.runIdByChat[chat.threadId],
        workspaceId: String(workspaceId),
    });

    runState.setChatRunning(chat.threadId, false);
}

export interface AiHubChatActionsI {
    archiveChat: (chat: AiHubChatI) => void;
    cancelDelete: () => void;
    cancelRename: () => void;
    confirmDelete: () => void;
    deleteTarget: AiHubChatI | null;
    renameTarget: AiHubChatI | null;
    requestDelete: (chat: AiHubChatI) => void;
    requestRename: (chat: AiHubChatI) => void;
    submitRename: (title: string) => void;
    unarchiveChat: (chat: AiHubChatI) => void;
}

export function useAiHubChatActions(): AiHubChatActionsI {
    const [deleteTarget, setDeleteTarget] = useState<AiHubChatI | null>(null);
    const [renameTarget, setRenameTarget] = useState<AiHubChatI | null>(null);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const navigate = useNavigate();

    const queryClient = useQueryClient();

    const invalidateChats = () => queryClient.invalidateQueries({queryKey: AI_HUB_CHATS_QUERY_KEY});

    const cancelAiHubRunMutation = useCancelAiHubRunMutation();
    const deleteChatMutation = useDeleteAiHubChatMutation({onSuccess: invalidateChats});
    const updateChatMutation = useUpdateAiHubChatMutation({onSuccess: invalidateChats});

    const updateChat = (chatId: number, workspaceId: number, patch: {status?: AiHubChatStatus; title?: string}) =>
        updateChatMutation.mutate({input: {...patch, id: String(chatId), workspaceId: String(workspaceId)}});

    const leaveIfCurrent = (chat: AiHubChatI) => {
        if (aiHubChatsStore.getState().currentChatId !== chat.id) {
            return;
        }

        aiHubChatsStore.getState().setCurrentChatId(undefined);
        aiHubStore.getState().resetMessages();
        aiHubStore.getState().generateChatId();

        void navigate('/automation/ai-hub');
    };

    const archiveChat = (chat: AiHubChatI) => {
        if (!isWorkspaceIdKnown(currentWorkspaceId)) {
            return;
        }

        updateChat(chat.id, currentWorkspaceId, {status: AiHubChatStatus.Archived});

        leaveIfCurrent(chat);
    };

    const unarchiveChat = (chat: AiHubChatI) => {
        if (!isWorkspaceIdKnown(currentWorkspaceId)) {
            return;
        }

        updateChat(chat.id, currentWorkspaceId, {status: AiHubChatStatus.Active});
    };

    const submitRename = (title: string) => {
        if (!renameTarget) {
            return;
        }

        const trimmedTitle = title.trim();

        if (isWorkspaceIdKnown(currentWorkspaceId) && trimmedTitle && trimmedTitle !== (renameTarget.title ?? '')) {
            updateChat(renameTarget.id, currentWorkspaceId, {title: trimmedTitle});
        }

        setRenameTarget(null);
    };

    const confirmDelete = () => {
        if (!deleteTarget || !isWorkspaceIdKnown(currentWorkspaceId)) {
            return;
        }

        const chat = deleteTarget;

        cancelChatRunIfStreaming(chat, currentWorkspaceId, (variables) => cancelAiHubRunMutation.mutate(variables));

        deleteChatMutation.mutate({id: String(chat.id), workspaceId: String(currentWorkspaceId)});

        leaveIfCurrent(chat);

        setDeleteTarget(null);
    };

    return {
        archiveChat,
        cancelDelete: () => setDeleteTarget(null),
        cancelRename: () => setRenameTarget(null),
        confirmDelete,
        deleteTarget,
        renameTarget,
        requestDelete: setDeleteTarget,
        requestRename: setRenameTarget,
        submitRename,
        unarchiveChat,
    };
}

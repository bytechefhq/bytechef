import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {aiChatAskedQuestionsStore} from '@/shared/components/ai-chat/stores/useAiChatAskedQuestionsStore';
import {aiChatRetryableErrorStore} from '@/shared/components/ai-chat/stores/useAiChatRetryableErrorStore';
import {aiChatToolCallStore} from '@/shared/components/ai-chat/stores/useAiChatToolCallStore';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useEffect, useRef} from 'react';
import {useNavigate} from 'react-router-dom';

import {aiHubChatsStore} from '../chats/stores/useAiHubChatsStore';
import {aiHubStore} from '../stores/useAiHubStore';
import {aiHubTabsStore} from '../stores/useAiHubTabsStore';

interface AiHubScopeI {
    environmentId: number;
    workspaceId: number | undefined;
}

export function useResetAiHubOnScopeChange(): void {
    const previousScopeRef = useRef<AiHubScopeI | null>(null);

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const navigate = useNavigate();

    useEffect(() => {
        const previousScope = previousScopeRef.current;

        previousScopeRef.current = {environmentId: currentEnvironmentId, workspaceId: currentWorkspaceId};

        if (
            previousScope == null ||
            (previousScope.environmentId === currentEnvironmentId && previousScope.workspaceId === currentWorkspaceId)
        ) {
            return;
        }

        if (previousScope.workspaceId === currentWorkspaceId) {
            aiHubChatsStore.getState().setCurrentChatId(undefined);
        } else {
            aiHubChatsStore.getState().reset();
            aiHubTabsStore.getState().reset();
            aiChatAskedQuestionsStore.getState().reset();
            aiChatRetryableErrorStore.getState().clearError();
            aiChatToolCallStore.getState().reset();
        }

        aiHubStore.getState().resetMessages();
        aiHubStore.getState().generateChatId();

        void navigate('/automation/ai-hub');
    }, [currentEnvironmentId, currentWorkspaceId, navigate]);
}

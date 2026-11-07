import {
    type AiHubTabType,
    type AiHubWorkflowTabI,
    getTabGenericId,
    useAiHubTabsStore,
} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {AiHubChatArtifactKind, useRecordReferencedAiHubChatArtifactMutation} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {useEffect, useRef} from 'react';

import {isWorkspaceIdKnown} from '../isWorkspaceIdKnown';
import {AiHubChatsKeys} from './useChats';

export default function useRecordReferencedArtifacts(
    chatId: number | undefined,
    workspaceId: number | undefined,
    enabled = true
) {
    const seenRef = useRef<Set<string>>(new Set());
    const previousChatIdRef = useRef<number | undefined>(chatId);

    const openTabs = useAiHubTabsStore((state) => state.openTabs);
    const tabsActiveChatId = useAiHubTabsStore((state) => state.activeChatId);

    const queryClient = useQueryClient();

    const recordMutation = useRecordReferencedAiHubChatArtifactMutation({
        onSuccess: () => {
            queryClient.invalidateQueries({queryKey: [...AiHubChatsKeys.all, 'artifacts']});
        },
    });

    useEffect(() => {
        if (previousChatIdRef.current !== chatId) {
            seenRef.current = new Set();
            previousChatIdRef.current = chatId;
        }

        if (!enabled || chatId == null || tabsActiveChatId !== chatId || !isWorkspaceIdKnown(workspaceId)) {
            return;
        }

        for (const tab of openTabs) {
            const artifactId = getTabGenericId(tab);
            const kind = toArtifactKind(tab);

            const dedupeKey = `${chatId}:${kind}:${artifactId}`;

            if (seenRef.current.has(dedupeKey)) {
                continue;
            }

            seenRef.current.add(dedupeKey);

            recordMutation.mutate({
                input: {
                    artifactId,
                    artifactName: tab.name,
                    chatId: String(chatId),
                    kind,
                    metadataJson: tab.kind === 'workflow' ? JSON.stringify(toWorkflowMetadata(tab)) : undefined,
                    workspaceId: String(workspaceId),
                },
            });
        }
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [enabled, openTabs, chatId, tabsActiveChatId, workspaceId]);
}

function toArtifactKind(tab: AiHubTabType): AiHubChatArtifactKind {
    switch (tab.kind) {
        case 'aiAgent':
            return AiHubChatArtifactKind.AiAgentReferenced;
        case 'codeWorkflow':
            return AiHubChatArtifactKind.CodeWorkflowReferenced;
        case 'customComponent':
            return AiHubChatArtifactKind.CustomComponentReferenced;
        case 'workflow':
            return AiHubChatArtifactKind.WorkflowReferenced;
    }
}

function toWorkflowMetadata(tab: AiHubWorkflowTabI): {projectId: string; projectWorkflowId: number} {
    return {projectId: tab.projectId, projectWorkflowId: tab.projectWorkflowId};
}

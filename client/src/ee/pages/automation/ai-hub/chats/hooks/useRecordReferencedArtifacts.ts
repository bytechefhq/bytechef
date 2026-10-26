import {AI_HUB_CHAT_ARTIFACTS_QUERY_KEY} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {
    type AiHubTabType,
    type AiHubWorkflowTabI,
    getTabResourceId,
    useAiHubTabsStore,
} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {useRecordReferencedAiHubChatArtifactMutation} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {useEffect, useRef} from 'react';

import {isWorkspaceIdKnown} from '../isWorkspaceIdKnown';

const AI_AGENT_REFERENCED_KIND = 'AI_AGENT_REFERENCED';
const WORKFLOW_REFERENCED_KIND = 'WORKFLOW_REFERENCED';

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
            void queryClient.invalidateQueries({queryKey: AI_HUB_CHAT_ARTIFACTS_QUERY_KEY});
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
            const artifactId = getTabResourceId(tab);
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

function toArtifactKind(tab: AiHubTabType): string {
    return tab.kind === 'aiAgent' ? AI_AGENT_REFERENCED_KIND : WORKFLOW_REFERENCED_KIND;
}

function toWorkflowMetadata(tab: AiHubWorkflowTabI): {projectId: string; projectWorkflowId: number} {
    return {projectId: tab.projectId, projectWorkflowId: tab.projectWorkflowId};
}

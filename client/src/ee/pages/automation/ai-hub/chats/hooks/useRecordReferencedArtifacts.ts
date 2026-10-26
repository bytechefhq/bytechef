import {AI_HUB_CHAT_ARTIFACTS_QUERY_KEY} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {
    type AiHubTabType,
    type AiHubWorkflowTabI,
    aiHubTabsStore,
    getTabResourceId,
    isTabInContext,
} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {useRecordReferencedAiHubChatArtifactMutation} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {useCallback, useRef} from 'react';

const AI_AGENT_TYPE = 'AI_AGENT';
const WORKFLOW_TYPE = 'WORKFLOW';

export default function useRecordReferencedArtifacts() {
    const recordedKeysRef = useRef<Set<string>>(new Set());

    const queryClient = useQueryClient();

    const {mutate: recordArtifact} = useRecordReferencedAiHubChatArtifactMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: AI_HUB_CHAT_ARTIFACTS_QUERY_KEY});
        },
    });

    return useCallback(
        (chatId: number, workspaceId: number) => {
            for (const tab of aiHubTabsStore.getState().openTabs.filter(isTabInContext)) {
                const artifactId = getTabResourceId(tab);
                const type = toArtifactType(tab);

                const recordedKey = `${chatId}:${type}:${artifactId}`;

                if (recordedKeysRef.current.has(recordedKey)) {
                    continue;
                }

                recordedKeysRef.current.add(recordedKey);

                recordArtifact({
                    input: {
                        artifactId,
                        artifactName: tab.name,
                        chatId: String(chatId),
                        metadataJson: tab.kind === 'workflow' ? JSON.stringify(toWorkflowMetadata(tab)) : undefined,
                        type,
                        workspaceId: String(workspaceId),
                    },
                });
            }
        },
        [recordArtifact]
    );
}

export function toArtifactType(tab: AiHubTabType): string {
    return tab.kind === 'aiAgent' ? AI_AGENT_TYPE : WORKFLOW_TYPE;
}

function toWorkflowMetadata(tab: AiHubWorkflowTabI): {projectId: string; projectWorkflowId: number} {
    return {projectId: tab.projectId, projectWorkflowId: tab.projectWorkflowId};
}

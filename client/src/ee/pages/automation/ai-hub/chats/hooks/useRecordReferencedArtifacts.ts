import {AI_HUB_CHAT_ARTIFACTS_QUERY_KEY} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {type AiHubTabI, aiHubTabsStore, isTabInContext} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {useRecordReferencedAiHubChatArtifactMutation} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {useCallback, useRef} from 'react';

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
                const recordedKey = `${chatId}:${WORKFLOW_TYPE}:${tab.workflowId}`;

                if (recordedKeysRef.current.has(recordedKey)) {
                    continue;
                }

                recordedKeysRef.current.add(recordedKey);

                recordArtifact({
                    input: {
                        artifactId: tab.workflowId,
                        artifactName: tab.name,
                        chatId: String(chatId),
                        metadataJson: JSON.stringify(toWorkflowMetadata(tab)),
                        type: WORKFLOW_TYPE,
                        workspaceId: String(workspaceId),
                    },
                });
            }
        },
        [recordArtifact]
    );
}

function toWorkflowMetadata(tab: AiHubTabI): {projectId: string; projectWorkflowId: number} {
    return {projectId: tab.projectId, projectWorkflowId: tab.projectWorkflowId};
}

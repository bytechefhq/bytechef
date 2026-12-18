import {AI_HUB_CHAT_ARTIFACTS_QUERY_KEY} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {AI_HUB_RESOURCES} from '@/ee/pages/automation/ai-hub/resources/aiHubResources';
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
const CODE_WORKFLOW_TYPE = 'CODE_WORKFLOW';
const CUSTOM_COMPONENT_TYPE = 'CUSTOM_COMPONENT';
const DATA_TABLE_TYPE = 'DATA_TABLE';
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
                        metadataJson: toArtifactMetadataJson(tab),
                        type,
                        workspaceId: String(workspaceId),
                    },
                });
            }
        },
        [recordArtifact]
    );
}

export function toArtifactMetadataJson(tab: AiHubTabType): string | undefined {
    switch (tab.kind) {
        case 'dataTable':
            return JSON.stringify({environmentId: tab.environmentId});
        case 'workflow':
            return JSON.stringify(toWorkflowMetadata(tab));
        default:
            return undefined;
    }
}

export function toArtifactType(tab: AiHubTabType): string {
    switch (tab.kind) {
        case 'aiAgent':
            return AI_AGENT_TYPE;
        case 'codeWorkflow':
            return CODE_WORKFLOW_TYPE;
        case 'customComponent':
            return CUSTOM_COMPONENT_TYPE;
        case 'dataTable':
            return DATA_TABLE_TYPE;
        case 'workflow':
            return WORKFLOW_TYPE;
        default:
            return AI_HUB_RESOURCES[tab.kind].artifactTypes[0];
    }
}

function toWorkflowMetadata(tab: AiHubWorkflowTabI): {projectId: string; projectWorkflowId: number} {
    return {projectId: tab.projectId, projectWorkflowId: tab.projectWorkflowId};
}

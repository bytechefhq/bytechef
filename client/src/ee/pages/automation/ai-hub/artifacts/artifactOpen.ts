import {AiHubChatArtifactI} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {toArtifactType} from '@/ee/pages/automation/ai-hub/chats/hooks/useRecordReferencedArtifacts';
import {aiHubTabsStore, getTabResourceId} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';

export function isAiAgentArtifactType(type: string): boolean {
    return type === 'AI_AGENT';
}

export function isDataTableArtifactType(type: string): boolean {
    return type === 'DATA_TABLE';
}

export function isWorkflowArtifactType(type: string): boolean {
    return type === 'WORKFLOW';
}

export function parseArtifactMetadata(metadataJson: string | null | undefined): Record<string, string> {
    if (!metadataJson) {
        return {};
    }

    try {
        const parsed = JSON.parse(metadataJson);

        return parsed != null && typeof parsed === 'object' ? (parsed as Record<string, string>) : {};
    } catch (parseError) {
        console.warn('[artifactOpen] Failed to parse artifact metadataJson; quick-open will be disabled', {
            parseError,
            raw: metadataJson,
        });

        return {};
    }
}

export function closeArtifactTab(artifact: AiHubChatArtifactI): void {
    const tabsState = aiHubTabsStore.getState();

    tabsState.openTabs
        .filter((tab) => toArtifactType(tab) === artifact.type && getTabResourceId(tab) === artifact.artifactId)
        .forEach((tab) => tabsState.closeTab(tab.id));
}

export function handleArtifactQuickOpen(artifact: AiHubChatArtifactI): void {
    if (isAiAgentArtifactType(artifact.type)) {
        aiHubTabsStore
            .getState()
            .openAiAgentTab({aiAgentId: artifact.artifactId, name: artifact.artifactName}, {addToContext: false});

        return;
    }

    if (isDataTableArtifactType(artifact.type)) {
        const environmentId = Number(parseArtifactMetadata(artifact.metadataJson)['environmentId']);

        if (Number.isNaN(environmentId)) {
            return;
        }

        aiHubTabsStore.getState().openDataTableTab(
            {
                dataTableId: artifact.artifactId,
                environmentId,
                name: artifact.artifactName,
            },
            {addToContext: false}
        );

        return;
    }

    if (!isWorkflowArtifactType(artifact.type)) {
        return;
    }

    const metadata = parseArtifactMetadata(artifact.metadataJson);

    const projectId = metadata['projectId'];

    if (!projectId) {
        return;
    }

    aiHubTabsStore.getState().openWorkflowTab(
        {
            name: artifact.artifactName,
            projectId: String(projectId),
            projectWorkflowId: Number(metadata['projectWorkflowId'] ?? 0),
            workflowId: artifact.artifactId,
        },
        {addToContext: false}
    );
}

export function isArtifactClickable(artifact: AiHubChatArtifactI): boolean {
    if (isAiAgentArtifactType(artifact.type)) {
        return true;
    }

    if (isDataTableArtifactType(artifact.type)) {
        return parseArtifactMetadata(artifact.metadataJson)['environmentId'] != null;
    }

    if (!isWorkflowArtifactType(artifact.type)) {
        return false;
    }

    return !!parseArtifactMetadata(artifact.metadataJson)['projectId'];
}

import {AiHubChatArtifactI} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {aiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';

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
    if (!isWorkflowArtifactType(artifact.type)) {
        return;
    }

    const tabsState = aiHubTabsStore.getState();

    tabsState.openTabs
        .filter((tab) => tab.workflowId === artifact.artifactId)
        .forEach((tab) => tabsState.closeTab(tab.id));
}

export function handleArtifactQuickOpen(artifact: AiHubChatArtifactI): void {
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

export function isArtifactRemovable(artifact: AiHubChatArtifactI): boolean {
    return artifact.action === 'REFERENCED';
}

export function isArtifactClickable(artifact: AiHubChatArtifactI): boolean {
    if (!isWorkflowArtifactType(artifact.type)) {
        return false;
    }

    return !!parseArtifactMetadata(artifact.metadataJson)['projectId'];
}

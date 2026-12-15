import {AiHubChatArtifactI} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {toArtifactType} from '@/ee/pages/automation/ai-hub/chats/hooks/useRecordReferencedArtifacts';
import {findResourceKindByArtifactType} from '@/ee/pages/automation/ai-hub/resources/aiHubResources';
import {aiHubTabsStore, getTabResourceId} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {ProjectApi} from '@/shared/middleware/automation/configuration';
import {toast} from 'sonner';

export function isAiAgentArtifactType(type: string): boolean {
    return type === 'AI_AGENT';
}

export function isCodeWorkflowArtifactType(type: string): boolean {
    return type === 'CODE_WORKFLOW';
}

export function isCustomComponentArtifactType(type: string): boolean {
    return type === 'CUSTOM_COMPONENT';
}

export async function openCodeWorkflowArtifactTab(projectId: string, name: string, language?: string): Promise<void> {
    if (language) {
        aiHubTabsStore.getState().openCodeWorkflowTab({language, name, projectId}, {addToContext: false});

        return;
    }

    try {
        const project = await new ProjectApi().getProject({id: Number(projectId)});

        if (!project.codeWorkflowLanguage) {
            toast.error(`"${name}" is no longer a code workflow.`);

            return;
        }

        aiHubTabsStore
            .getState()
            .openCodeWorkflowTab({language: project.codeWorkflowLanguage, name, projectId}, {addToContext: false});
    } catch (error) {
        const message = error instanceof Error ? error.message : String(error);

        toast.error(`Failed to open "${name}": ${message}`);
    }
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

    const resourceKind = findResourceKindByArtifactType(artifact.type);

    tabsState.openTabs
        .filter(
            (tab) =>
                (resourceKind ? tab.kind === resourceKind : toArtifactType(tab) === artifact.type) &&
                getTabResourceId(tab) === artifact.artifactId
        )
        .forEach((tab) => tabsState.closeTab(tab.id));
}

export function handleArtifactQuickOpen(artifact: AiHubChatArtifactI): void {
    if (isAiAgentArtifactType(artifact.type)) {
        aiHubTabsStore
            .getState()
            .openAiAgentTab({aiAgentId: artifact.artifactId, name: artifact.artifactName}, {addToContext: false});

        return;
    }

    if (isCustomComponentArtifactType(artifact.type)) {
        aiHubTabsStore
            .getState()
            .openCustomComponentTab(
                {customComponentId: artifact.artifactId, name: artifact.artifactName},
                {addToContext: false}
            );

        return;
    }

    if (isCodeWorkflowArtifactType(artifact.type)) {
        void openCodeWorkflowArtifactTab(artifact.artifactId, artifact.artifactName);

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

    const resourceKind = findResourceKindByArtifactType(artifact.type);

    if (resourceKind) {
        aiHubTabsStore
            .getState()
            .openResourceTab(
                {kind: resourceKind, name: artifact.artifactName, resourceId: artifact.artifactId},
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
    if (
        isAiAgentArtifactType(artifact.type) ||
        isCodeWorkflowArtifactType(artifact.type) ||
        isCustomComponentArtifactType(artifact.type) ||
        findResourceKindByArtifactType(artifact.type) !== undefined
    ) {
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

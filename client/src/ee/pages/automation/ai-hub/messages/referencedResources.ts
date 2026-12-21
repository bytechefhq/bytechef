import {AI_HUB_RESOURCE_LABELS} from '@/ee/pages/automation/ai-hub/resources/aiHubResources';

export interface AiHubReferencedResourceI {
    id: string;
    kind: string;
    name: string;
}

export const REFERENCED_RESOURCE_KIND_LABELS: Record<string, string> = {
    ...AI_HUB_RESOURCE_LABELS,
    aiAgent: 'AI Agent',
    codeWorkflow: 'Code Workflow',
    customComponent: 'Custom Component',
    dataTable: 'Data Table',
    skill: 'Skill',
    workflow: 'Workflow',
};

function isReferencedResource(value: unknown): value is AiHubReferencedResourceI {
    if (value == null || typeof value !== 'object') {
        return false;
    }

    const record = value as Record<string, unknown>;

    return typeof record.id === 'string' && typeof record.kind === 'string' && typeof record.name === 'string';
}

export function toReferencedResources(value: unknown): AiHubReferencedResourceI[] {
    return Array.isArray(value) ? value.filter(isReferencedResource) : [];
}

export function parseReferencedResourcesJson(json: string | null | undefined): AiHubReferencedResourceI[] {
    if (!json) {
        return [];
    }

    try {
        return toReferencedResources(JSON.parse(json));
    } catch {
        console.warn('[AiHubChats] Unparseable referencedResourcesJson, showing the message without its resources');

        return [];
    }
}

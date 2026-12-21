import {getMcpServerToolSelection} from '@/shared/components/mcp-server/utils/mcpServerToolComponents';

import {toOptionalString, toRecord} from '../shared/toRecord';

export interface AiAgentChannelI {
    channelType: string;
    id?: number;
}

export interface AiAgentModelI {
    model?: string;
    provider?: string;
}

export interface AiAgentReferenceI {
    id?: number;
    referenceId?: number;
}

export interface AiAgentToolI {
    actionName?: string;
    componentName?: string;
    id?: number;
    permissionsSummary?: string;
    requiresApproval: boolean;
}

export interface AiAgentDataI {
    approvalGate: boolean;
    approvalTool: boolean;
    channels: AiAgentChannelI[];
    chatMemory: boolean;
    description?: string;
    id?: number;
    instructions?: string;
    knowledgeBases: AiAgentReferenceI[];
    lastPublishedVersion: number;
    model?: AiAgentModelI;
    name: string;
    skills: AiAgentReferenceI[];
    subAgents: AiAgentReferenceI[];
    title?: string;
    tools: AiAgentToolI[];
    unpublishedChanges: boolean;
}

function toOptionalNumber(value: unknown): number | undefined {
    return typeof value === 'number' ? value : undefined;
}

function toRecords(value: unknown): Record<string, unknown>[] {
    if (!Array.isArray(value)) {
        return [];
    }

    return value.map(toRecord).filter((record): record is Record<string, unknown> => record !== undefined);
}

function toReferences(value: unknown): AiAgentReferenceI[] {
    return toRecords(value).map((record) => ({
        id: toOptionalNumber(record.id),
        referenceId: toOptionalNumber(record.referenceId),
    }));
}

function getPermissionsSummary(value: unknown): string | undefined {
    const {filterType, summary} = getMcpServerToolSelection(toRecord(value));

    return filterType === 'permissions' ? summary : undefined;
}

export function extractAiAgentData(structuredContent: unknown): AiAgentDataI | undefined {
    const content = toRecord(structuredContent);
    const name = toOptionalString(content?.name);

    if (!content || name === undefined) {
        return undefined;
    }

    const model = toRecord(content.model);

    return {
        approvalGate: content.approvalGate === true,
        approvalTool: content.approvalTool === true,
        channels: toRecords(content.channels)
            .filter((record) => typeof record.channelType === 'string')
            .map((record) => ({channelType: record.channelType as string, id: toOptionalNumber(record.id)})),
        chatMemory: content.chatMemory === true,
        description: toOptionalString(content.description),
        id: toOptionalNumber(content.id),
        instructions: toOptionalString(content.instructions),
        knowledgeBases: toReferences(content.knowledgeBases),
        lastPublishedVersion: toOptionalNumber(content.lastPublishedVersion) ?? 0,
        model: model ? {model: toOptionalString(model.model), provider: toOptionalString(model.provider)} : undefined,
        name,
        skills: toReferences(content.skills),
        subAgents: toReferences(content.subAgents),
        title: toOptionalString(content.title),
        tools: toRecords(content.tools).map((record) => ({
            actionName: toOptionalString(record.actionName),
            componentName: toOptionalString(record.componentName),
            id: toOptionalNumber(record.id),
            permissionsSummary: getPermissionsSummary(record.toolPermissions),
            requiresApproval: record.requiresApproval === true,
        })),
        unpublishedChanges: content.unpublishedChanges === true,
    };
}

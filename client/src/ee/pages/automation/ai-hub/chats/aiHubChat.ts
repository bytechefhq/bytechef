import {AiHubChatKind, AiHubChatStatus, AiHubChatsQuery} from '@/shared/middleware/graphql';

export const AI_HUB_CHATS_QUERY_KEY = ['aiHubChats'] as const;

export const AI_HUB_CHAT_ARTIFACTS_QUERY_KEY = ['aiHubChatArtifactsByAiHubChat'] as const;

export const AI_HUB_RUNNING_CHAT_IDS_QUERY_KEY = ['aiHubRunningChatIds'] as const;

export const AI_HUB_RUNNING_CHATS_POLL_INTERVAL = 3_000;

export const AI_HUB_CLOSED_REQUESTS_QUERY_KEY = ['followAiHubWorkflowChatRequests'] as const;

export const AI_HUB_CLOSED_REQUESTS_POLL_INTERVAL = 10_000;

export const AI_HUB_CLOSED_REQUESTS_LONG_POLL_INTERVAL = 60_000;

export const AI_HUB_CLOSED_REQUESTS_SHORT_POLL_DURATION = 5 * 60_000;

export const AI_HUB_CLOSED_REQUESTS_UNKNOWN_POLL_DURATION = 2 * 60_000;

export const AI_HUB_CHATS_STALE_TIME = 30_000;

export const AI_HUB_CHAT_ARTIFACTS_STALE_TIME = 60_000;

export interface AiHubChatI {
    id: number;
    isOwner: boolean;
    kind: AiHubChatKind;
    lastPreview?: string | null;
    status: AiHubChatStatus;
    threadId: string;
    title?: string | null;
    workflowExecutionId?: string | null;
}

export interface AiHubChatArtifactI {
    action: string;
    artifactId: string;
    artifactName: string;
    createdAt?: number | null;
    id: string;
    metadataJson?: string | null;
    type: string;
}

export function toChats(data: AiHubChatsQuery): AiHubChatI[] {
    return data.aiHubChats.map((chat) => ({
        id: Number(chat.id),
        isOwner: chat.isOwner,
        kind: chat.kind,
        lastPreview: chat.lastPreview,
        status: chat.status,
        threadId: chat.threadId,
        title: chat.title,
        workflowExecutionId: chat.workflowExecutionId,
    }));
}

export function isWebhookBridgedChat(kind: AiHubChatKind | null | undefined): boolean {
    return kind === AiHubChatKind.WorkflowChat;
}

export function getChatDisplayTitle(chat: Pick<AiHubChatI, 'title'>): string {
    return chat.title || 'New Chat';
}

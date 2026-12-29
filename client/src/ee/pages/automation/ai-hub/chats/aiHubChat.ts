import {
    AiHubChatKind,
    AiHubChatParticipation,
    AiHubChatStatus,
    AiHubChatVisibility,
    AiHubChatsQuery,
    AiHubSharedChatsQuery,
} from '@/shared/middleware/graphql';

export const AI_HUB_CHATS_QUERY_KEY = ['aiHubChats'] as const;

export const AI_HUB_CHAT_GRANTS_QUERY_KEY = ['aiHubChatGrants'] as const;

export const AI_HUB_SHARED_CHATS_QUERY_KEY = ['aiHubSharedChats'] as const;

export const AI_HUB_CHAT_ARTIFACTS_QUERY_KEY = ['aiHubChatArtifactsByAiHubChat'] as const;

export const AI_HUB_RUNNING_CHAT_IDS_QUERY_KEY = ['aiHubRunningChatIds'] as const;

export const AI_HUB_RUNNING_CHATS_POLL_INTERVAL = 3_000;

export const AI_HUB_CHATS_STALE_TIME = 30_000;

export const AI_HUB_CHAT_ARTIFACTS_STALE_TIME = 60_000;

export interface AiHubChatUserI {
    displayName: string;
    id: string;
}

export interface AiHubChatI {
    canParticipate?: boolean;
    id: number;
    isOwner: boolean;
    kind: AiHubChatKind;
    lastPreview?: string | null;
    owner?: AiHubChatUserI | null;
    participation?: AiHubChatParticipation;
    status: AiHubChatStatus;
    threadId: string;
    title?: string | null;
    visibility?: AiHubChatVisibility;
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

type ChatRowType = AiHubChatsQuery['aiHubChats'][number];

const toChat = (chat: ChatRowType): AiHubChatI => ({
    canParticipate: chat.canParticipate,
    id: Number(chat.id),
    isOwner: chat.isOwner,
    kind: chat.kind,
    lastPreview: chat.lastPreview,
    owner: chat.owner,
    participation: chat.participation,
    status: chat.status,
    threadId: chat.threadId,
    title: chat.title,
    visibility: chat.visibility,
    workflowExecutionId: chat.workflowExecutionId,
});

export function toChats(data: AiHubChatsQuery): AiHubChatI[] {
    return data.aiHubChats.map(toChat);
}

export function toSharedChats(data: AiHubSharedChatsQuery): AiHubChatI[] {
    return data.aiHubSharedChats.map(toChat);
}

export function isWebhookBridgedChat(kind: AiHubChatKind | null | undefined): boolean {
    return kind === AiHubChatKind.WorkflowChat;
}

export function getChatDisplayTitle(chat: Pick<AiHubChatI, 'title'>): string {
    return chat.title || 'New Chat';
}

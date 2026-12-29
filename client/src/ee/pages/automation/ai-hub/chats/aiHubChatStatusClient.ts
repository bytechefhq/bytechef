const STATUS_URL = '/api/platform/internal/ai/chat/ai_hub/status';

export interface AiHubChatStatusI {
    activeRunId?: string | null;
    activeRunUserId?: number | null;
    eventVersion: number;
    pendingApproval: boolean;
    threadId: string;
}

export async function fetchAiHubChatStatus(threadId: string, signal?: AbortSignal): Promise<AiHubChatStatusI | null> {
    const response = await fetch(`${STATUS_URL}?threadIds=${encodeURIComponent(threadId)}`, {signal});

    if (!response.ok) {
        throw new Error(`AI Hub chat status request failed with ${response.status}`);
    }

    const chatStatuses: AiHubChatStatusI[] = await response.json();

    return chatStatuses.find((chatStatus) => chatStatus.threadId === threadId) ?? null;
}

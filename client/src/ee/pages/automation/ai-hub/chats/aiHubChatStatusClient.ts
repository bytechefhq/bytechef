import {getCookie} from '@/shared/util/cookie-utils';
import {generateUuid} from '@/shared/util/random-utils';

const STATUS_URL = '/api/platform/internal/ai/chat/ai_hub/status';

const CLIENT_ID = generateUuid();

export type AiHubChatPresenceStateType = 'LEFT' | 'TYPING' | 'VIEWING';

export interface AiHubChatPresenceI {
    displayName: string;
    typing: boolean;
    userId: number;
}

export interface AiHubChatStatusI {
    activeRunId?: string | null;
    activeRunUserId?: number | null;
    activeRunUserName?: string | null;
    eventVersion: number;
    pendingApproval: boolean;
    presence?: AiHubChatPresenceI[];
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

export async function sendAiHubChatPresence(threadId: string, state: AiHubChatPresenceStateType): Promise<void> {
    try {
        await fetch(`/api/platform/internal/ai/chat/ai_hub/${encodeURIComponent(threadId)}/presence`, {
            body: JSON.stringify({clientId: CLIENT_ID, state}),
            headers: {
                'Content-Type': 'application/json',
                'X-XSRF-TOKEN': getCookie('XSRF-TOKEN') || '',
            },
            keepalive: state === 'LEFT',
            method: 'POST',
        });
    } catch {
        return;
    }
}

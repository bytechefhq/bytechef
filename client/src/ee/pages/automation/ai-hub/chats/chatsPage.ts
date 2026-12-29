import {type AiHubChatI} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';

export const CHATS_PAGE_SIZE = 25;

export function getChatsPage<T>(chats: T[], visibleCount: number): {hiddenCount: number; visibleChats: T[]} {
    return {
        hiddenCount: Math.max(0, chats.length - visibleCount),
        visibleChats: chats.slice(0, visibleCount),
    };
}

export function filterChats(chats: AiHubChatI[], searchTerm: string): AiHubChatI[] {
    const lowerSearch = searchTerm.toLowerCase();

    if (!lowerSearch) {
        return chats;
    }

    return chats.filter((chat) =>
        [chat.title, chat.lastPreview, chat.isOwner ? null : chat.owner?.displayName].some((text) =>
            (text ?? '').toLowerCase().includes(lowerSearch)
        )
    );
}

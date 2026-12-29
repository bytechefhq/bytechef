import AiHubChatTitle from '@/ee/pages/automation/ai-hub/chats/AiHubChatTitle';
import {type AiHubChatI, getChatDisplayTitle} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {CHATS_PAGE_SIZE, filterChats, getChatsPage} from '@/ee/pages/automation/ai-hub/chats/chatsPage';
import useAiHubSharedChats from '@/ee/pages/automation/ai-hub/chats/hooks/useAiHubSharedChats';
import {useAiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {
    isChatRunning,
    useAiHubRunStateStore,
} from '@/ee/pages/automation/ai-hub/runtime-providers/stores/useAiHubRunStateStore';
import {Loader2Icon, MessageSquareIcon} from 'lucide-react';
import {useEffect, useState} from 'react';
import {twMerge} from 'tailwind-merge';

interface SharedChatItemProps {
    chat: AiHubChatI;
    isCurrent: boolean;
    onSelect: () => void;
}

const SharedChatItem = ({chat, isCurrent, onSelect}: SharedChatItemProps) => {
    const isRunning = useAiHubRunStateStore((state) => isChatRunning(state, chat.threadId));

    return (
        <button
            className={twMerge(
                'flex w-full items-center gap-1.5 rounded-md px-2 py-1.5 text-left text-sm text-sidebar-foreground hover:bg-accent hover:text-sidebar-accent-foreground',
                isCurrent && 'bg-accent text-sidebar-accent-foreground'
            )}
            onClick={onSelect}
            type="button"
        >
            <MessageSquareIcon aria-hidden className="size-3.5 shrink-0 text-muted-foreground" />

            <AiHubChatTitle className={twMerge(isCurrent && 'font-semibold')} title={getChatDisplayTitle(chat)} />

            {isRunning && (
                <Loader2Icon
                    aria-label="Chat is running"
                    className="size-3 shrink-0 animate-spin text-muted-foreground"
                />
            )}

            {chat.owner && (
                <span className="ml-auto max-w-20 shrink-0 truncate text-xs text-muted-foreground">
                    {chat.owner.displayName}
                </span>
            )}
        </button>
    );
};

interface AiHubSharedChatsProps {
    onSelect: (chat: AiHubChatI) => void;
}

const AiHubSharedChats = ({onSelect}: AiHubSharedChatsProps) => {
    const [visibleCount, setVisibleCount] = useState(CHATS_PAGE_SIZE);

    const currentChatId = useAiHubChatsStore((state) => state.currentChatId);
    const searchTerm = useAiHubChatsStore((state) => state.searchTerm);

    const {data: sharedChats} = useAiHubSharedChats();

    const {hiddenCount, visibleChats} = getChatsPage(filterChats(sharedChats ?? [], searchTerm), visibleCount);

    useEffect(() => {
        setVisibleCount(CHATS_PAGE_SIZE);
    }, [searchTerm]);

    if (visibleChats.length === 0) {
        return null;
    }

    return (
        <section aria-labelledby="shared-chats-heading" className="flex flex-col gap-2 pt-2">
            <h4 className="px-2 text-sm font-semibold text-foreground" id="shared-chats-heading">
                Shared with me
            </h4>

            <div className="flex flex-col gap-0.5">
                {visibleChats.map((chat) => (
                    <SharedChatItem
                        chat={chat}
                        isCurrent={currentChatId === chat.id}
                        key={chat.id}
                        onSelect={() => onSelect(chat)}
                    />
                ))}

                {hiddenCount > 0 && (
                    <button
                        className="rounded-md px-2 py-1.5 text-left text-sm text-muted-foreground hover:bg-accent hover:text-foreground"
                        onClick={() => setVisibleCount((previousCount) => previousCount + CHATS_PAGE_SIZE)}
                        type="button"
                    >
                        {`Show ${Math.min(hiddenCount, CHATS_PAGE_SIZE)} more`}
                    </button>
                )}
            </div>
        </section>
    );
};

export default AiHubSharedChats;

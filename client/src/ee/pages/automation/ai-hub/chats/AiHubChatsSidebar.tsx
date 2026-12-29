import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu';
import {Input} from '@/components/ui/input';
import {Skeleton} from '@/components/ui/skeleton';
import {
    AI_HUB_CHATS_STALE_TIME,
    AiHubChatI,
    getChatDisplayTitle,
    isWebhookBridgedChat,
    toChats,
} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {useAiHubChatActions} from '@/ee/pages/automation/ai-hub/chats/hooks/useAiHubChatActions';
import {useGenerateAiHubChatTitle} from '@/ee/pages/automation/ai-hub/chats/hooks/useGenerateAiHubChatTitle';
import {useLiveWorkflowLabel} from '@/ee/pages/automation/ai-hub/chats/hooks/useLiveWorkflowLabel';
import {useRunningChatIds} from '@/ee/pages/automation/ai-hub/chats/hooks/useRunningChatIds';
import {useSwitchChat} from '@/ee/pages/automation/ai-hub/chats/hooks/useSwitchChat';
import {isWorkspaceIdKnown} from '@/ee/pages/automation/ai-hub/chats/isWorkspaceIdKnown';
import {useAiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {
    isChatRunning,
    useAiHubRunStateStore,
} from '@/ee/pages/automation/ai-hub/runtime-providers/stores/useAiHubRunStateStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {AiHubChatStatus, useAiHubChatsQuery} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {
    ArchiveIcon,
    ArchiveRestoreIcon,
    ChevronLeftIcon,
    Loader2Icon,
    MessageCircleQuestionIcon,
    MessageSquareIcon,
    MessageSquarePlusIcon,
    MoreVerticalIcon,
    PencilIcon,
    RotateCcwIcon,
    Share2Icon,
    Trash2Icon,
    WorkflowIcon,
} from 'lucide-react';
import {type MouseEvent, useEffect, useMemo, useRef, useState} from 'react';
import {Link, useLocation} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

import AiHubChatActionDialogs from './AiHubChatActionDialogs';
import AiHubChatShareDialog from './AiHubChatShareDialog';

export const CHATS_PAGE_SIZE = 25;

export function getChatsPage<T>(chats: T[], visibleCount: number): {hiddenCount: number; visibleChats: T[]} {
    return {
        hiddenCount: Math.max(0, chats.length - visibleCount),
        visibleChats: chats.slice(0, visibleCount),
    };
}

const ChatsSidebarSkeleton = () => (
    <div className="flex flex-col gap-0.5">
        {Array.from({length: 8}).map((_, itemIndex) => (
            <Skeleton className="h-8 w-full" key={itemIndex} />
        ))}
    </div>
);

const matchesSearch = (chat: AiHubChatI, lowerSearch: string) =>
    (chat.title ?? '').toLowerCase().includes(lowerSearch) ||
    (chat.lastPreview ?? '').toLowerCase().includes(lowerSearch);

const ChatTitle = ({className, title}: {className?: string; title: string}) => {
    const [tooltipOpen, setTooltipOpen] = useState(false);

    const titleRef = useRef<HTMLSpanElement>(null);

    const handleTooltipOpenChange = (open: boolean) => {
        const element = titleRef.current;

        setTooltipOpen(open && !!element && element.scrollWidth > element.clientWidth);
    };

    return (
        <Tooltip onOpenChange={handleTooltipOpenChange} open={tooltipOpen}>
            <TooltipTrigger asChild>
                <span className={twMerge('truncate', className)} ref={titleRef}>
                    {title}
                </span>
            </TooltipTrigger>

            <TooltipContent side="right">{title}</TooltipContent>
        </Tooltip>
    );
};

interface ChatItemProps {
    chat: AiHubChatI;
    isCurrent: boolean;
    isRunningOnServer: boolean;
    onArchive: () => void;
    onDelete: () => void;
    onRename: () => void;
    onSelect: () => void;
    onShare: () => void;
    onUnarchive: () => void;
    workspaceId: number | undefined;
}

const ChatItem = ({
    chat,
    isCurrent,
    isRunningOnServer,
    onArchive,
    onDelete,
    onRename,
    onSelect,
    onShare,
    onUnarchive,
    workspaceId,
}: ChatItemProps) => {
    const activityState = useAiHubChatsStore((state) => state.chatActivity[chat.threadId]);
    const titleGenerationError = useAiHubChatsStore((state) => state.titleGenerationFailures[chat.id]);
    const isRunningHere = useAiHubRunStateStore((state) => isChatRunning(state, chat.threadId));

    const generateChatTitleMutation = useGenerateAiHubChatTitle();

    const liveWorkflowLabel = useLiveWorkflowLabel(chat);

    const isRunning = isRunningHere || isRunningOnServer;
    const isArchived = chat.status === AiHubChatStatus.Archived;

    const handleRetryTitleGeneration = (event: MouseEvent<HTMLButtonElement>) => {
        event.stopPropagation();

        if (generateChatTitleMutation.isPending || !isWorkspaceIdKnown(workspaceId)) {
            return;
        }

        generateChatTitleMutation.mutate({id: String(chat.id), workspaceId: String(workspaceId)});
    };

    return (
        <div
            className={twMerge(
                'group flex w-full items-center justify-between rounded-md py-1.5 pl-2 text-sm text-sidebar-foreground hover:bg-accent hover:text-sidebar-accent-foreground',
                isCurrent && 'bg-accent text-sidebar-accent-foreground'
            )}
        >
            <button className="flex flex-1 items-center gap-1.5 truncate text-left" onClick={onSelect} type="button">
                {isWebhookBridgedChat(chat.kind) ? (
                    <Tooltip>
                        <TooltipTrigger asChild>
                            <WorkflowIcon
                                aria-label="Workflow chat"
                                className="size-3.5 shrink-0 text-muted-foreground"
                                role="img"
                            />
                        </TooltipTrigger>

                        <TooltipContent side="right">
                            Workflow chat: messages go to the workflow&apos;s chat trigger instead of an LLM.
                            {liveWorkflowLabel && liveWorkflowLabel !== chat.title && (
                                <div className="mt-1 text-xs opacity-90">
                                    Current workflow label: <span className="font-medium">{liveWorkflowLabel}</span>
                                </div>
                            )}
                        </TooltipContent>
                    </Tooltip>
                ) : (
                    <MessageSquareIcon aria-hidden className="size-3.5 shrink-0 text-muted-foreground" />
                )}

                <ChatTitle className={twMerge(isCurrent && 'font-semibold')} title={getChatDisplayTitle(chat)} />

                {isRunning && (
                    <Loader2Icon
                        aria-label="Chat is running"
                        className="size-3 shrink-0 animate-spin text-muted-foreground"
                    />
                )}

                {activityState === 'paused' && (
                    <Tooltip>
                        <TooltipTrigger asChild>
                            <MessageCircleQuestionIcon
                                aria-label="Chat is waiting for your answer or approval"
                                className="size-3.5 shrink-0 text-content-warning-primary"
                                role="img"
                            />
                        </TooltipTrigger>

                        <TooltipContent side="right">This chat is waiting for your answer or approval.</TooltipContent>
                    </Tooltip>
                )}
            </button>

            <div className="ml-1 flex shrink-0 items-center gap-0.5">
                {titleGenerationError && (
                    <button
                        aria-label="Retry title generation"
                        className="rounded p-0.5 text-content-warning-primary hover:bg-muted"
                        disabled={generateChatTitleMutation.isPending}
                        onClick={handleRetryTitleGeneration}
                        title={`Title generation failed: ${titleGenerationError}. Click to retry.`}
                        type="button"
                    >
                        <RotateCcwIcon
                            className={twMerge('size-3.5', generateChatTitleMutation.isPending && 'animate-spin')}
                        />
                    </button>
                )}

                <DropdownMenu>
                    <DropdownMenuTrigger asChild>
                        <button
                            aria-label="Chat actions"
                            className="hidden rounded p-0.5 group-focus-within:flex group-hover:flex hover:bg-muted focus:flex data-[state=open]:flex"
                            onClick={(event) => event.stopPropagation()}
                            type="button"
                        >
                            <MoreVerticalIcon className="size-4" />
                        </button>
                    </DropdownMenuTrigger>

                    <DropdownMenuContent align="end">
                        <DropdownMenuItem onClick={onRename}>
                            <PencilIcon />
                            Rename
                        </DropdownMenuItem>

                        {!isWebhookBridgedChat(chat.kind) && (
                            <DropdownMenuItem onClick={onShare}>
                                <Share2Icon />
                                Share
                            </DropdownMenuItem>
                        )}

                        {isArchived ? (
                            <DropdownMenuItem onClick={onUnarchive}>
                                <ArchiveRestoreIcon />
                                Unarchive
                            </DropdownMenuItem>
                        ) : (
                            <DropdownMenuItem onClick={onArchive}>
                                <ArchiveIcon />
                                Archive
                            </DropdownMenuItem>
                        )}

                        <DropdownMenuSeparator />

                        <DropdownMenuItem onClick={onDelete} variant="destructive">
                            <Trash2Icon />
                            Delete
                        </DropdownMenuItem>
                    </DropdownMenuContent>
                </DropdownMenu>
            </div>
        </div>
    );
};

const AiHubChatsSidebar = () => {
    const [shareChatId, setShareChatId] = useState<number | null>(null);
    const [visibleCount, setVisibleCount] = useState(CHATS_PAGE_SIZE);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const activeFilter = useAiHubChatsStore((state) => state.activeFilter);
    const currentChatId = useAiHubChatsStore((state) => state.currentChatId);
    const searchTerm = useAiHubChatsStore((state) => state.searchTerm);
    const setActiveFilter = useAiHubChatsStore((state) => state.setActiveFilter);
    const setSearchTerm = useAiHubChatsStore((state) => state.setSearchTerm);

    const {pathname} = useLocation();

    const runningChatIds = useRunningChatIds();
    const switchChat = useSwitchChat();
    const chatActions = useAiHubChatActions();

    const isViewingArchived = activeFilter === AiHubChatStatus.Archived;

    const {data: chats, isLoading} = useAiHubChatsQuery(
        {
            environment: currentEnvironmentId,
            status: isViewingArchived ? AiHubChatStatus.Archived : AiHubChatStatus.Active,
            workspaceId: String(currentWorkspaceId),
        },
        {enabled: isWorkspaceIdKnown(currentWorkspaceId), select: toChats, staleTime: AI_HUB_CHATS_STALE_TIME}
    );

    const filteredChats = useMemo(() => {
        if (!chats) {
            return [];
        }

        const lowerSearch = searchTerm.toLowerCase();

        if (!lowerSearch) {
            return chats;
        }

        return chats.filter((chat) => matchesSearch(chat, lowerSearch));
    }, [chats, searchTerm]);

    const {hiddenCount, visibleChats} = useMemo(
        () => getChatsPage(filteredChats, visibleCount),
        [filteredChats, visibleCount]
    );

    const shareTarget = chats?.find((chat) => chat.id === shareChatId);

    const isOnNewChat = pathname === '/automation/ai-hub';

    useEffect(() => {
        setVisibleCount(CHATS_PAGE_SIZE);
    }, [searchTerm, activeFilter]);

    return (
        <div className="flex flex-col gap-2 pb-2">
            <div className="flex flex-col gap-0.5">
                <Link
                    className={twMerge(
                        'flex items-center gap-2 rounded-md px-2 py-1.5 text-sm font-medium text-muted-foreground hover:bg-accent hover:text-foreground',
                        isOnNewChat && 'bg-accent font-semibold text-foreground'
                    )}
                    to="/automation/ai-hub"
                >
                    <MessageSquarePlusIcon className="size-4 shrink-0 text-muted-foreground" />

                    <span>New Chat</span>
                </Link>
            </div>

            <div className="flex items-center justify-between gap-2 px-2">
                <h4 className="text-sm font-semibold text-foreground">
                    {isViewingArchived ? 'Archived chats' : 'Chats'}
                </h4>

                <Tooltip>
                    <TooltipTrigger asChild>
                        <button
                            aria-label={isViewingArchived ? 'Back to active chats' : 'Archive'}
                            aria-pressed={isViewingArchived}
                            className={twMerge(
                                '-mr-1 inline-flex size-7 items-center justify-center rounded-md text-muted-foreground hover:bg-surface-neutral-secondary-hover hover:text-foreground dark:hover:bg-surface-neutral-secondary-hover',
                                isViewingArchived && 'bg-accent text-foreground'
                            )}
                            onClick={() =>
                                setActiveFilter(isViewingArchived ? AiHubChatStatus.Active : AiHubChatStatus.Archived)
                            }
                            type="button"
                        >
                            {isViewingArchived ? (
                                <ChevronLeftIcon className="size-4" />
                            ) : (
                                <ArchiveIcon className="size-4" />
                            )}
                        </button>
                    </TooltipTrigger>

                    <TooltipContent>{isViewingArchived ? 'Back to active' : 'Archive'}</TooltipContent>
                </Tooltip>
            </div>

            <Input
                onChange={(event) => setSearchTerm(event.target.value)}
                placeholder="Search chats..."
                value={searchTerm}
            />

            {isLoading ? (
                <ChatsSidebarSkeleton />
            ) : filteredChats.length === 0 ? (
                <div className="px-2 py-4">
                    <span className="text-xs text-muted-foreground">
                        {isViewingArchived ? 'No archived chats yet.' : 'No chats yet.'}
                    </span>
                </div>
            ) : (
                <div className="flex flex-col gap-0.5">
                    {visibleChats.map((chat) => (
                        <ChatItem
                            chat={chat}
                            isCurrent={currentChatId === chat.id}
                            isRunningOnServer={runningChatIds.has(chat.id)}
                            key={chat.id}
                            onArchive={() => chatActions.archiveChat(chat)}
                            onDelete={() => chatActions.requestDelete(chat)}
                            onRename={() => chatActions.requestRename(chat)}
                            onSelect={() => void switchChat(chat)}
                            onShare={() => setShareChatId(chat.id)}
                            onUnarchive={() => chatActions.unarchiveChat(chat)}
                            workspaceId={currentWorkspaceId}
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
            )}

            <AiHubChatActionDialogs {...chatActions} />

            {shareTarget && isWorkspaceIdKnown(currentWorkspaceId) && (
                <AiHubChatShareDialog
                    chat={shareTarget}
                    onClose={() => setShareChatId(null)}
                    workspaceId={currentWorkspaceId}
                />
            )}
        </div>
    );
};

export default AiHubChatsSidebar;

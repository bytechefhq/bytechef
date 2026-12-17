import {Input} from '@/components/ui/input';
import {Skeleton} from '@/components/ui/skeleton';
import AiHubChatsSidebarToggle from '@/ee/pages/automation/ai-hub/AiHubChatsSidebarToggle';
import AiHubHomeSkeleton from '@/ee/pages/automation/ai-hub/AiHubHomeSkeleton';
import {useAiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import BetaBadge from '@/shared/components/BetaBadge';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {ArchiveIcon, MessageSquarePlusIcon} from 'lucide-react';

const AiHubPageSkeleton = () => {
    const chatsSidebarCollapsed = useAiHubTabsStore((state) => state.chatsSidebarCollapsed);

    return (
        <LayoutContainer
            className="bg-surface-main"
            leftSidebarBody={
                <div className="flex flex-col gap-2 pb-2" data-testid="ai-hub-page-skeleton-sidebar">
                    <div className="flex items-center gap-2 rounded-md px-2 py-1.5 text-sm font-medium text-muted-foreground">
                        <MessageSquarePlusIcon className="size-4 shrink-0 text-muted-foreground" />

                        <span>New Chat</span>
                    </div>

                    <div className="flex items-center justify-between gap-2 px-2">
                        <h4 className="text-sm font-semibold text-foreground">Chats</h4>

                        <span className="-mr-1 inline-flex size-7 items-center justify-center text-muted-foreground">
                            <ArchiveIcon className="size-4" />
                        </span>
                    </div>

                    <Input aria-hidden placeholder="Search chats..." readOnly tabIndex={-1} />

                    <div className="flex flex-col gap-0.5">
                        {Array.from({length: 8}).map((_, itemIndex) => (
                            <Skeleton className="h-8 w-full" key={itemIndex} />
                        ))}
                    </div>
                </div>
            }
            leftSidebarHeader={
                <Header
                    className={chatsSidebarCollapsed ? undefined : 'pr-2'}
                    position="sidebar"
                    right={<AiHubChatsSidebarToggle placement="sidebar" />}
                    title={
                        <span className="flex items-center gap-2">
                            AI Hub
                            <BetaBadge />
                        </span>
                    }
                />
            }
            leftSidebarOpen={!chatsSidebarCollapsed}
            leftSidebarWidth="64"
        >
            <div className="relative flex size-full flex-col" data-testid="ai-hub-page-skeleton">
                <div className="flex items-center justify-between p-4">
                    <AiHubChatsSidebarToggle className="self-start" />
                </div>

                <div className="flex flex-1 items-center justify-center px-4">
                    <AiHubHomeSkeleton />
                </div>
            </div>
        </LayoutContainer>
    );
};

export default AiHubPageSkeleton;

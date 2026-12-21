import {Skeleton} from '@/components/ui/skeleton';

const AgentTestChatPanelSkeleton = () => (
    <div aria-busy="true" className="flex h-full flex-col bg-surface-main" data-testid="agent-test-chat-panel-skeleton">
        <header className="flex items-center justify-between gap-2 px-4 py-3">
            <h4>Test Agent</h4>

            <Skeleton className="size-9" />
        </header>

        <div className="flex min-h-0 flex-1 flex-col justify-center gap-6 p-4">
            <div className="flex flex-col gap-2 px-4">
                <Skeleton className="h-7 w-44" />

                <Skeleton className="h-5 w-72 max-w-full" />
            </div>

            <Skeleton className="h-24 w-full rounded-2xl" />
        </div>
    </div>
);

export default AgentTestChatPanelSkeleton;

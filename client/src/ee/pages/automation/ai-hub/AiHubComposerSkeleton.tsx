import {Skeleton} from '@/components/ui/skeleton';

const AiHubComposerSkeleton = () => (
    <div className="mx-auto flex w-full max-w-[var(--thread-max-width,44.5rem)] flex-col px-3 pb-2">
        <div
            className="flex w-full flex-col rounded-2xl border border-border bg-muted/40 shadow-sm"
            data-testid="ai-hub-composer-skeleton"
        >
            <div className="flex h-12 items-start px-4 pt-2.5">
                <Skeleton className="h-4 w-40" />
            </div>

            <div className="flex h-10 items-center justify-between gap-1 px-2 pb-2">
                <Skeleton className="h-8 w-36" />

                <div className="flex items-center gap-2">
                    <Skeleton className="h-5 w-16" />

                    <Skeleton className="size-8 rounded-full" />
                </div>
            </div>
        </div>
    </div>
);

export default AiHubComposerSkeleton;

import {Skeleton} from '@/components/ui/skeleton';
import AiHubComposerSkeleton from '@/ee/pages/automation/ai-hub/AiHubComposerSkeleton';
import {twMerge} from 'tailwind-merge';

const SUGGESTION_WIDTHS = ['w-[30rem]', 'w-[29rem]', 'w-[26rem]', 'w-[28rem]'];

const AiHubHomeSkeleton = () => (
    <div className="flex w-full max-w-2xl flex-col gap-6" data-testid="ai-hub-home-skeleton">
        <div className="flex flex-col items-center">
            <div className="flex h-8 items-center">
                <Skeleton className="h-7 w-72" />
            </div>

            <div className="mt-2 flex h-5 w-full items-center justify-center">
                <Skeleton className="h-4 w-[28rem] max-w-full" />
            </div>
        </div>

        <AiHubComposerSkeleton />

        <div className="flex w-full flex-wrap items-center justify-center gap-2 px-4">
            {SUGGESTION_WIDTHS.map((suggestionWidth) => (
                <Skeleton
                    className={twMerge('h-[34px] max-w-full rounded-full', suggestionWidth)}
                    key={suggestionWidth}
                />
            ))}
        </div>
    </div>
);

export default AiHubHomeSkeleton;

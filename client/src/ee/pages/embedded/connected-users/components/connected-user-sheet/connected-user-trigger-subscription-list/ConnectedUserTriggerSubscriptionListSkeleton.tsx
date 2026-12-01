import {Skeleton} from '@/components/ui/skeleton';
import {TRIGGER_SUBSCRIPTION_COLUMN_CLASS_NAMES} from '@/ee/pages/embedded/connected-users/components/connected-user-sheet/connected-user-trigger-subscription-list/ConnectedUserTriggerSubscriptionListItem';
import {twMerge} from 'tailwind-merge';

interface ConnectedUserTriggerSubscriptionListSkeletonProps {
    rowCount?: number;
}

const ConnectedUserTriggerSubscriptionListSkeleton = ({
    rowCount = 3,
}: ConnectedUserTriggerSubscriptionListSkeletonProps) => (
    <div aria-busy="true" aria-label="Loading trigger subscriptions" role="status">
        <ul className="flex flex-col gap-y-1">
            {Array.from({length: rowCount}, (_, rowIndex) => (
                <li className="flex min-h-12 items-center justify-between gap-x-4 px-3 py-1" key={rowIndex}>
                    <div className="flex min-w-0 flex-1 items-center gap-2.5">
                        <Skeleton className="size-5 shrink-0" />

                        <div className="flex flex-col gap-y-1.5">
                            <Skeleton className="h-4 w-48" />

                            <Skeleton className="h-3 w-32" />
                        </div>
                    </div>

                    <div className={TRIGGER_SUBSCRIPTION_COLUMN_CLASS_NAMES.lastEvent}>
                        <Skeleton className="h-3 w-32" />
                    </div>

                    <div className={twMerge('flex', TRIGGER_SUBSCRIPTION_COLUMN_CLASS_NAMES.status)}>
                        <Skeleton className="h-5 w-20 rounded-full" />
                    </div>

                    <div
                        className={twMerge(
                            'flex items-center justify-center',
                            TRIGGER_SUBSCRIPTION_COLUMN_CLASS_NAMES.actions
                        )}
                    >
                        <Skeleton className="size-5" />
                    </div>
                </li>
            ))}
        </ul>
    </div>
);

export default ConnectedUserTriggerSubscriptionListSkeleton;

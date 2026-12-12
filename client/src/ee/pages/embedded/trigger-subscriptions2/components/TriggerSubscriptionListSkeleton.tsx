import {Skeleton} from '@/components/ui/skeleton';
import {LIST_COLUMN_HEADER_TEXT_CLASS_NAME} from '@/shared/components/list2/ListColumnSortButton';
import {LIST_BODY_CLASS_NAME, LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {twMerge} from 'tailwind-merge';

import {
    TRIGGER_SUBSCRIPTION_ROW_AREA_CLASS_NAMES,
    TRIGGER_SUBSCRIPTION_ROW_GRID_CLASS_NAME,
} from './triggerSubscriptionRowGrid';

const SKELETON_ROW_COUNT = 8;

export const TriggerSubscriptionListColumnHeader = () => (
    <div
        className={twMerge(
            TRIGGER_SUBSCRIPTION_ROW_GRID_CLASS_NAME,
            'hidden h-9 border-b border-stroke-neutral-secondary bg-surface-neutral-secondary @4xl/list2:grid'
        )}
        role="row"
    >
        <span
            className={twMerge(TRIGGER_SUBSCRIPTION_ROW_AREA_CLASS_NAMES.name, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}
            role="columnheader"
        >
            Subscription
        </span>

        <span
            className={twMerge(TRIGGER_SUBSCRIPTION_ROW_AREA_CLASS_NAMES.user, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}
            role="columnheader"
        >
            Connected user
        </span>

        <span
            className={twMerge(TRIGGER_SUBSCRIPTION_ROW_AREA_CLASS_NAMES.event, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}
            role="columnheader"
        >
            Last event
        </span>

        <span
            className={twMerge(TRIGGER_SUBSCRIPTION_ROW_AREA_CLASS_NAMES.status, LIST_COLUMN_HEADER_TEXT_CLASS_NAME)}
            role="columnheader"
        >
            Status
        </span>

        <span className={TRIGGER_SUBSCRIPTION_ROW_AREA_CLASS_NAMES.menu} />
    </div>
);

const TriggerSubscriptionListSkeleton = () => (
    <div
        aria-busy="true"
        aria-label="Loading trigger subscriptions"
        className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME)}
    >
        <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
            <TriggerSubscriptionListColumnHeader />

            {Array.from({length: SKELETON_ROW_COUNT}, (_, index) => (
                <div className="border-b border-stroke-neutral-secondary last:border-b-0" key={index}>
                    <div className={twMerge(TRIGGER_SUBSCRIPTION_ROW_GRID_CLASS_NAME, 'min-h-14 py-2')}>
                        <div className={twMerge(TRIGGER_SUBSCRIPTION_ROW_AREA_CLASS_NAMES.name, 'flex gap-2.5')}>
                            <Skeleton className="size-5 shrink-0" />

                            <Skeleton className="my-0.5 h-4 w-40" />
                        </div>

                        <Skeleton className={twMerge(TRIGGER_SUBSCRIPTION_ROW_AREA_CLASS_NAMES.user, 'h-4 w-24')} />

                        <Skeleton className={twMerge(TRIGGER_SUBSCRIPTION_ROW_AREA_CLASS_NAMES.event, 'h-4 w-28')} />

                        <Skeleton className={twMerge(TRIGGER_SUBSCRIPTION_ROW_AREA_CLASS_NAMES.status, 'h-5 w-16')} />

                        <span className={twMerge(TRIGGER_SUBSCRIPTION_ROW_AREA_CLASS_NAMES.menu, 'size-9')} />
                    </div>
                </div>
            ))}
        </div>
    </div>
);

export default TriggerSubscriptionListSkeleton;

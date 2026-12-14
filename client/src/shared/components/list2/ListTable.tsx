import Button from '@/components/Button/Button';
import {Skeleton} from '@/components/ui/skeleton';
import useSkeletonDelayPassed from '@/shared/layout/useSkeletonDelayPassed';
import {type ReactNode} from 'react';
import {twMerge} from 'tailwind-merge';

import {LIST_BODY_CLASS_NAME, LIST_CONTAINER_CLASS_NAME} from './ListToolbar';
import {LIST_ROW_DATA_ATTRIBUTE, LIST_VIEW_TRANSITION_CSS} from './listViewTransition';

export const LIST_TABLE_CLASS_NAME = 'overflow-hidden rounded-md border border-stroke-neutral-secondary';

export const LIST_COLUMN_HEADER_ROW_CLASS_NAME =
    'hidden h-9 border-b border-stroke-neutral-secondary bg-surface-neutral-secondary @4xl/list2:grid';

export const LIST_ROW_CLASS_NAME =
    'group/list-row border-b border-stroke-neutral-secondary bg-background last:border-b-0';

export const LIST_ROW_CONTENT_CLASS_NAME = 'min-h-12 py-2 @4xl/list2:py-1.5';

export const LIST_ROW_HOVER_CLASS_NAME = 'cursor-pointer transition-colors hover:bg-surface-neutral-primary-hover';

export const LIST_ROW_NAME_BUTTON_CLASS_NAME =
    'min-w-0 truncate rounded-sm text-left text-sm font-medium focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none';

export const LIST_ROW_NAME_LINK_CLASS_NAME = twMerge(
    LIST_ROW_NAME_BUTTON_CLASS_NAME,
    'underline-offset-4 group-hover/list-row:underline'
);

export const listRowAttributes = (viewTransitionName: string) => ({
    [LIST_ROW_DATA_ATTRIBUTE]: '',
    style: {viewTransitionName},
});

interface ListTableProps {
    children: ReactNode;
    columnHeader: ReactNode;
    itemCount: number;
    label: string;
    listSearchText: string;
    onClearSearch: () => void;
    pluralLabel: string;
    top?: ReactNode;
}

const ListTable = ({
    children,
    columnHeader,
    itemCount,
    label,
    listSearchText,
    onClearSearch,
    pluralLabel,
    top,
}: ListTableProps) => (
    <div className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME)}>
        <style>{LIST_VIEW_TRANSITION_CSS}</style>

        {top}

        <div className={LIST_TABLE_CLASS_NAME}>
            {itemCount > 0 ? (
                <>
                    {columnHeader}

                    <ul aria-label={label}>{children}</ul>
                </>
            ) : (
                <div className="flex flex-col items-center gap-3 px-4 py-12 text-center">
                    <p className="text-sm text-content-neutral-secondary">
                        {listSearchText.trim()
                            ? `No ${pluralLabel} match “${listSearchText.trim()}”.`
                            : `No ${pluralLabel} match the selected filters.`}
                    </p>

                    <Button label="Clear search" onClick={onClearSearch} size="sm" variant="outline" />
                </div>
            )}
        </div>
    </div>
);

interface ListTableSkeletonProps {
    columnHeader: ReactNode;
    label: string;
    renderSkeletonRow: () => ReactNode;
    rowCount?: number;
    rowGridClassName: string;
}

export const ListTableSkeleton = ({
    columnHeader,
    label,
    renderSkeletonRow,
    rowCount = 6,
    rowGridClassName,
}: ListTableSkeletonProps) => {
    const skeletonDelayPassed = useSkeletonDelayPassed();

    return (
        <div
            aria-busy="true"
            aria-label={label}
            className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME, !skeletonDelayPassed && 'invisible')}
            data-list-loading={skeletonDelayPassed ? undefined : 'rows'}
        >
            <div className={LIST_TABLE_CLASS_NAME}>
                {columnHeader}

                {Array.from({length: rowCount}, (_, index) => (
                    <div className="border-b border-stroke-neutral-secondary last:border-b-0" key={index}>
                        <div className={twMerge(rowGridClassName, LIST_ROW_CONTENT_CLASS_NAME)}>
                            {renderSkeletonRow()}
                        </div>
                    </div>
                ))}
            </div>
        </div>
    );
};

export const ListSkeletonText = ({className}: {className?: string}) => (
    <Skeleton className={twMerge('my-0.5 h-4 w-24', className)} />
);

export default ListTable;

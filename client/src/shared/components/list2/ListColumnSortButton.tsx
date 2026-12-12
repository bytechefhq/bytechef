import {ArrowDownIcon, ArrowUpDownIcon, ArrowUpIcon} from 'lucide-react';
import {twMerge} from 'tailwind-merge';

import {type ListSortI, type SortDirectionType} from './listSort';

export const LIST_COLUMN_HEADER_TEXT_CLASS_NAME =
    'inline-flex h-5 items-center text-xs font-medium tracking-wide text-content-neutral-secondary uppercase';

interface ListColumnSortButtonProps<SortKeyType extends string> {
    defaultDirection: SortDirectionType;
    directionLabel: (key: SortKeyType, direction: SortDirectionType) => string;
    label: string;
    onSortClick: (key: SortKeyType) => void;
    sort: ListSortI<SortKeyType>;
    sortKey: SortKeyType;
}

const ListColumnSortButton = <SortKeyType extends string>({
    defaultDirection,
    directionLabel,
    label,
    onSortClick,
    sort,
    sortKey,
}: ListColumnSortButtonProps<SortKeyType>) => {
    const isActive = sort.key === sortKey;

    let nextDirection = defaultDirection;

    if (isActive) {
        nextDirection = sort.direction === 'asc' ? 'desc' : 'asc';
    }

    let directionIcon = (
        <ArrowUpDownIcon
            aria-hidden="true"
            className="size-3 opacity-0 transition-opacity group-hover/sort:opacity-100 group-focus-visible/sort:opacity-100"
        />
    );

    if (isActive) {
        directionIcon =
            sort.direction === 'asc' ? (
                <ArrowUpIcon aria-hidden="true" className="size-3" />
            ) : (
                <ArrowDownIcon aria-hidden="true" className="size-3" />
            );
    }

    const sortDescription = `Sort ${directionLabel(sortKey, nextDirection).toLowerCase()}`;

    return (
        <button
            aria-label={`${label}: ${sortDescription.toLowerCase()}`}
            aria-pressed={isActive}
            className={twMerge(
                LIST_COLUMN_HEADER_TEXT_CLASS_NAME,
                'group/sort -mx-1.5 gap-1 rounded px-1.5 transition-colors hover:bg-surface-neutral-primary-hover hover:text-content-neutral-primary focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none',
                isActive && 'text-content-brand-primary hover:text-content-brand-primary'
            )}
            onClick={() => onSortClick(sortKey)}
            title={sortDescription}
            type="button"
        >
            {label}

            {directionIcon}
        </button>
    );
};

export default ListColumnSortButton;

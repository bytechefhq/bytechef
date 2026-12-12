import {Skeleton} from '@/components/ui/skeleton';
import {LIST_BODY_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {ArrowDownIcon, ArrowUpDownIcon, ArrowUpIcon} from 'lucide-react';
import {twMerge} from 'tailwind-merge';

import {type ConnectionSortI, type ConnectionSortKeyType, DEFAULT_SORT_DIRECTIONS} from '../utils/connectionStatus';
import {SORT_KEY_LABELS, getSortDirectionLabel} from './ConnectionsToolbar';
import {
    CONNECTION_LIST_CONTAINER_CLASS_NAME,
    CONNECTION_ROW_AREA_CLASS_NAMES,
    CONNECTION_ROW_GRID_CLASS_NAME,
} from './connectionRowGrid';

const SKELETON_ROW_COUNT = 8;

interface ConnectionListColumnHeaderProps {
    onColumnSortClick?: (key: ConnectionSortKeyType) => void;
    sort?: ConnectionSortI;
}

const COLUMN_HEADER_TEXT_CLASS_NAME =
    'inline-flex h-5 items-center text-xs font-medium tracking-wide text-content-neutral-secondary uppercase';

/**
 * Every column sorts: a click sorts by it, a second click reverses it. The arrow shows the direction on the sorted
 * column and appears faintly on hover elsewhere. Below `xl`, where this header is hidden, the toolbar's sort menu
 * does the same.
 */
export const ConnectionListColumnHeader = ({onColumnSortClick, sort}: ConnectionListColumnHeaderProps) => {
    const renderColumn = (key: ConnectionSortKeyType) => {
        const label = SORT_KEY_LABELS[key];

        if (!onColumnSortClick || !sort) {
            return <span className={COLUMN_HEADER_TEXT_CLASS_NAME}>{label}</span>;
        }

        const isActive = sort.key === key;

        const nextDirection = isActive ? (sort.direction === 'asc' ? 'desc' : 'asc') : DEFAULT_SORT_DIRECTIONS[key];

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

        return (
            <button
                aria-label={`${label}: sort ${getSortDirectionLabel(key, nextDirection).toLowerCase()}`}
                aria-pressed={isActive}
                className={twMerge(
                    COLUMN_HEADER_TEXT_CLASS_NAME,
                    'group/sort -mx-1.5 gap-1 rounded px-1.5 transition-colors hover:bg-surface-neutral-primary-hover hover:text-content-neutral-primary focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:ring-offset-1 focus-visible:ring-offset-surface-neutral-primary focus-visible:outline-none',
                    isActive && 'text-content-brand-primary hover:text-content-brand-primary'
                )}
                onClick={() => onColumnSortClick(key)}
                title={`Sort ${getSortDirectionLabel(key, nextDirection).toLowerCase()}`}
                type="button"
            >
                {label}

                {directionIcon}
            </button>
        );
    };

    return (
        <div
            className={twMerge(
                CONNECTION_ROW_GRID_CLASS_NAME,
                'hidden h-9 border-b border-stroke-neutral-secondary bg-surface-neutral-secondary @4xl/connections:grid'
            )}
        >
            <span className={CONNECTION_ROW_AREA_CLASS_NAMES.expand} />

            <span className={twMerge(CONNECTION_ROW_AREA_CLASS_NAMES.name, 'flex items-center')}>
                {renderColumn('name')}
            </span>

            <span className={twMerge(CONNECTION_ROW_AREA_CLASS_NAMES.tags, 'flex items-center')}>
                {renderColumn('tags')}
            </span>

            <span className={CONNECTION_ROW_AREA_CLASS_NAMES.status}>{renderColumn('status')}</span>

            <span className={CONNECTION_ROW_AREA_CLASS_NAMES.date}>{renderColumn('created')}</span>

            <span className={CONNECTION_ROW_AREA_CLASS_NAMES.menu} />
        </div>
    );
};

const ConnectionListSkeleton = () => (
    <div
        aria-busy="true"
        aria-label="Loading connections"
        className={twMerge(CONNECTION_LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME)}
    >
        <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
            <ConnectionListColumnHeader />

            {Array.from({length: SKELETON_ROW_COUNT}, (_, index) => (
                <div className="border-b border-stroke-neutral-secondary last:border-b-0" key={index}>
                    <div className={twMerge(CONNECTION_ROW_GRID_CLASS_NAME, 'min-h-12 py-2 @4xl/connections:py-1.5')}>
                        <Skeleton className={twMerge(CONNECTION_ROW_AREA_CLASS_NAMES.expand, 'size-5')} />

                        <Skeleton className={twMerge(CONNECTION_ROW_AREA_CLASS_NAMES.name, 'my-0.5 h-4 w-40')} />

                        <Skeleton className={twMerge(CONNECTION_ROW_AREA_CLASS_NAMES.tags, 'h-5 w-12 rounded-full')} />

                        <Skeleton className={twMerge(CONNECTION_ROW_AREA_CLASS_NAMES.status, 'my-0.5 h-4 w-16')} />

                        <Skeleton className={twMerge(CONNECTION_ROW_AREA_CLASS_NAMES.date, 'my-0.5 h-4 w-20')} />

                        <span className={twMerge(CONNECTION_ROW_AREA_CLASS_NAMES.menu, 'size-9')} />
                    </div>
                </div>
            ))}
        </div>
    </div>
);

export default ConnectionListSkeleton;

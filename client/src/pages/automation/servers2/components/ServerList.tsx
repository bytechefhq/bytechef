import Button from '@/components/Button/Button';
import {Skeleton} from '@/components/ui/skeleton';
import {LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {LIST_VIEW_TRANSITION_CSS} from '@/shared/components/list2/listViewTransition';
import {ArrowDownIcon, ArrowUpDownIcon, ArrowUpIcon} from 'lucide-react';
import {ReactNode} from 'react';
import {twMerge} from 'tailwind-merge';

import {
    DEFAULT_SERVER_SORT_DIRECTIONS,
    type ServerListEntryI,
    type ServerSortKeyType,
    type ServerStatusFilterType,
    getServerSortDirectionLabel,
    getServerSortKeyLabels,
} from '../utils/serverStatus';
import {SERVER_ROW_AREA_CLASS_NAMES, SERVER_ROW_GRID_CLASS_NAME} from './serverRowGrid';

const LIST_CLASS_NAME = 'flex w-full flex-col self-start px-4 pt-1 pb-6 3xl:mx-auto 3xl:w-4/5';

const COLUMN_HEADER_TEXT_CLASS_NAME =
    'inline-flex h-5 items-center text-xs font-medium tracking-wide text-content-neutral-secondary uppercase';

const SKELETON_ROW_COUNT = 6;

interface ServerListColumnHeaderProps {
    onColumnSortClick?: (key: ServerSortKeyType) => void;
    sort?: ListSortI<ServerSortKeyType>;
    toolsLabel: string;
}

const ServerListColumnHeader = ({onColumnSortClick, sort, toolsLabel}: ServerListColumnHeaderProps) => {
    const sortKeyLabels = getServerSortKeyLabels(toolsLabel);

    const renderSortableColumn = (key: ServerSortKeyType) => {
        const label = sortKeyLabels[key];

        if (!onColumnSortClick || !sort) {
            return <span className={COLUMN_HEADER_TEXT_CLASS_NAME}>{label}</span>;
        }

        const isActive = sort.key === key;

        const nextDirection = isActive
            ? sort.direction === 'asc'
                ? 'desc'
                : 'asc'
            : DEFAULT_SERVER_SORT_DIRECTIONS[key];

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

        const sortDescription = `Sort ${getServerSortDirectionLabel(key, nextDirection).toLowerCase()}`;

        return (
            <button
                aria-label={`${label}: ${sortDescription.toLowerCase()}`}
                aria-pressed={isActive}
                className={twMerge(
                    COLUMN_HEADER_TEXT_CLASS_NAME,
                    'group/sort -mx-1.5 gap-1 rounded px-1.5 transition-colors hover:bg-surface-neutral-primary-hover hover:text-content-neutral-primary focus-visible:ring-2 focus-visible:ring-stroke-brand-focus focus-visible:outline-none',
                    isActive && 'text-content-brand-primary hover:text-content-brand-primary'
                )}
                onClick={() => onColumnSortClick(key)}
                title={sortDescription}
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
                SERVER_ROW_GRID_CLASS_NAME,
                'hidden h-9 border-b border-stroke-neutral-secondary bg-surface-neutral-secondary @4xl/list2:grid'
            )}
        >
            <span className={twMerge(SERVER_ROW_AREA_CLASS_NAMES.name, 'flex items-center')}>
                {renderSortableColumn('name')}
            </span>

            <span className={twMerge(SERVER_ROW_AREA_CLASS_NAMES.tools, 'flex items-center')}>
                {renderSortableColumn('tools')}
            </span>

            <span className={twMerge(SERVER_ROW_AREA_CLASS_NAMES.tags, COLUMN_HEADER_TEXT_CLASS_NAME)}>Tags</span>

            <span className={SERVER_ROW_AREA_CLASS_NAMES.date}>{renderSortableColumn('modified')}</span>

            <span className={SERVER_ROW_AREA_CLASS_NAMES.switch} />

            <span className={SERVER_ROW_AREA_CLASS_NAMES.menu} />
        </div>
    );
};

interface ServerListProps<ServerType extends ServerListEntryI> {
    emptyStatusMessages: Record<ServerStatusFilterType, string>;
    listLabel: string;
    listSearchText: string;
    onClearListFilters: () => void;
    onColumnSortClick: (key: ServerSortKeyType) => void;
    renderServer: (server: ServerType) => ReactNode;
    servers: ServerType[];
    sort: ListSortI<ServerSortKeyType>;
    statusFilter: ServerStatusFilterType;
    toolsLabel: string;
}

const ServerList = <ServerType extends ServerListEntryI>({
    emptyStatusMessages,
    listLabel,
    listSearchText,
    onClearListFilters,
    onColumnSortClick,
    renderServer,
    servers,
    sort,
    statusFilter,
    toolsLabel,
}: ServerListProps<ServerType>) => {
    const trimmedSearchText = listSearchText.trim();

    let clearLabel = 'Show all';

    if (trimmedSearchText && statusFilter !== 'all') {
        clearLabel = 'Clear search and status';
    } else if (trimmedSearchText) {
        clearLabel = 'Clear search';
    }

    return (
        <div className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_CLASS_NAME)}>
            <style>{LIST_VIEW_TRANSITION_CSS}</style>

            <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
                {servers.length > 0 ? (
                    <>
                        <ServerListColumnHeader
                            onColumnSortClick={onColumnSortClick}
                            sort={sort}
                            toolsLabel={toolsLabel}
                        />

                        <ul aria-label={listLabel} role="list">
                            {servers.map(renderServer)}
                        </ul>
                    </>
                ) : (
                    <div className="flex flex-col items-center gap-3 px-4 py-12 text-center">
                        <p className="text-sm text-content-neutral-secondary">
                            {trimmedSearchText
                                ? `No ${listLabel} match “${trimmedSearchText}”.`
                                : emptyStatusMessages[statusFilter]}
                        </p>

                        <Button label={clearLabel} onClick={onClearListFilters} size="sm" variant="outline" />
                    </div>
                )}
            </div>
        </div>
    );
};

interface ServerListSkeletonProps {
    label: string;
    toolsLabel: string;
}

export const ServerListSkeleton = ({label, toolsLabel}: ServerListSkeletonProps) => (
    <div aria-busy="true" aria-label={label} className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_CLASS_NAME)}>
        <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
            <ServerListColumnHeader toolsLabel={toolsLabel} />

            {Array.from({length: SKELETON_ROW_COUNT}, (_, index) => (
                <div
                    className={twMerge(
                        SERVER_ROW_GRID_CLASS_NAME,
                        'min-h-12 border-b border-stroke-neutral-secondary py-2 last:border-b-0 @4xl/list2:py-0'
                    )}
                    key={index}
                >
                    <Skeleton className={twMerge(SERVER_ROW_AREA_CLASS_NAMES.name, 'h-4 w-40')} />

                    <Skeleton className={twMerge(SERVER_ROW_AREA_CLASS_NAMES.tools, 'h-4 w-16')} />

                    <Skeleton className={twMerge(SERVER_ROW_AREA_CLASS_NAMES.tags, 'h-5 w-12 rounded-full')} />

                    <Skeleton className={twMerge(SERVER_ROW_AREA_CLASS_NAMES.date, 'h-4 w-20')} />

                    <Skeleton className={twMerge(SERVER_ROW_AREA_CLASS_NAMES.switch, 'h-5 w-9 rounded-full')} />

                    <span className={SERVER_ROW_AREA_CLASS_NAMES.menu} />
                </div>
            ))}
        </div>
    </div>
);

export default ServerList;

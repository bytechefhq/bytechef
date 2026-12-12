import ListToolbar from '@/shared/components/list2/ListToolbar';
import {type Ref} from 'react';

import {
    CONNECTION_SORT_KEYS,
    CONNECTION_STATUS_FILTERS,
    type ConnectionSortI,
    type ConnectionSortKeyType,
    type ConnectionStatusFilterType,
    DEFAULT_SORT_DIRECTIONS,
    type SortDirectionType,
    parseStatusFilter,
} from '../utils/connectionStatus';

const STATUS_FILTER_LABELS: Record<ConnectionStatusFilterType, string> = {
    all: 'All',
    attention: 'Needs attention',
    inUse: 'In use',
    unused: 'Unused',
};

export const SORT_KEY_LABELS: Record<ConnectionSortKeyType, string> = {
    created: 'Created',
    name: 'Name',
    status: 'Status',
    tags: 'Tags',
};

/** How each direction reads for a column: dates by age, everything else alphabetically or by status. */
export const getSortDirectionLabel = (key: ConnectionSortKeyType, direction: SortDirectionType) => {
    if (key === 'created') {
        return direction === 'desc' ? 'Newest first' : 'Oldest first';
    }

    if (key === 'status') {
        return direction === 'asc' ? 'In use first' : 'Unused first';
    }

    return direction === 'asc' ? 'A to Z' : 'Z to A';
};

interface ConnectionsToolbarProps {
    counts: Record<ConnectionStatusFilterType, number>;
    groupByApp: boolean;
    onGroupByAppChange: (groupByApp: boolean) => void;
    onSearchTextChange: (searchText: string) => void;
    onSortChange: (sort: ConnectionSortI) => void;
    onStatusFilterChange: (statusFilter: ConnectionStatusFilterType) => void;
    searchInputRef: Ref<HTMLInputElement>;
    searchText: string;
    sort: ConnectionSortI;
    statusFilter: ConnectionStatusFilterType;
}

const ConnectionsToolbar = ({
    counts,
    groupByApp,
    onGroupByAppChange,
    onSearchTextChange,
    onSortChange,
    onStatusFilterChange,
    searchInputRef,
    searchText,
    sort,
    statusFilter,
}: ConnectionsToolbarProps) => (
    <ListToolbar
        attentionFilter="attention"
        counts={counts}
        defaultSortDirections={DEFAULT_SORT_DIRECTIONS}
        filterLabels={STATUS_FILTER_LABELS}
        filters={CONNECTION_STATUS_FILTERS}
        groupLabel="Group by app"
        grouped={groupByApp}
        onFilterChange={(filter) => onStatusFilterChange(parseStatusFilter(filter))}
        onGroupedChange={onGroupByAppChange}
        onSearchTextChange={onSearchTextChange}
        onSortChange={onSortChange}
        searchInputRef={searchInputRef}
        searchLabel="Search connections by name"
        searchPlaceholder="Search connections"
        searchText={searchText}
        sort={sort}
        sortDirectionLabel={getSortDirectionLabel}
        sortKeyLabels={SORT_KEY_LABELS}
        sortKeys={CONNECTION_SORT_KEYS}
        statusFilter={statusFilter}
    />
);

export default ConnectionsToolbar;

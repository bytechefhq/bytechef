import ListToolbar from '@/shared/components/list2/ListToolbar';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {Ref} from 'react';

import {
    DEFAULT_SERVER_SORT_DIRECTIONS,
    SERVER_SORT_KEYS,
    SERVER_STATUS_FILTERS,
    SERVER_STATUS_FILTER_LABELS,
    type ServerSortKeyType,
    type ServerStatusFilterType,
    getServerSortDirectionLabel,
    getServerSortKeyLabels,
} from '../utils/serverStatus';

interface ServerListToolbarProps {
    onSearchTextChange: (searchText: string) => void;
    onSortChange: (sort: ListSortI<ServerSortKeyType>) => void;
    onStatusFilterChange: (statusFilter: ServerStatusFilterType) => void;
    searchInputRef: Ref<HTMLInputElement>;
    searchLabel: string;
    searchText: string;
    sort: ListSortI<ServerSortKeyType>;
    statusCounts: Record<ServerStatusFilterType, number>;
    statusFilter: ServerStatusFilterType;
    toolsLabel: string;
}

const ServerListToolbar = ({
    onSearchTextChange,
    onSortChange,
    onStatusFilterChange,
    searchInputRef,
    searchLabel,
    searchText,
    sort,
    statusCounts,
    statusFilter,
    toolsLabel,
}: ServerListToolbarProps) => (
    <ListToolbar<ServerStatusFilterType, ServerSortKeyType>
        attentionFilter="attention"
        counts={statusCounts}
        defaultSortDirections={DEFAULT_SERVER_SORT_DIRECTIONS}
        filterLabels={SERVER_STATUS_FILTER_LABELS}
        filters={SERVER_STATUS_FILTERS}
        onFilterChange={onStatusFilterChange}
        onSearchTextChange={onSearchTextChange}
        onSortChange={onSortChange}
        searchInputRef={searchInputRef}
        searchLabel={searchLabel}
        searchPlaceholder={searchLabel}
        searchText={searchText}
        sort={sort}
        sortDirectionLabel={getServerSortDirectionLabel}
        sortKeyLabels={getServerSortKeyLabels(toolsLabel)}
        sortKeys={SERVER_SORT_KEYS}
        statusFilter={statusFilter}
    />
);

export default ServerListToolbar;

import {type ListSortI, getNextSort, parseListFilter, parseSort} from '@/shared/components/list2/listSort';
import {runListViewTransition} from '@/shared/components/list2/listViewTransition';
import {useListSearchParams} from '@/shared/components/list2/useListSearchParams';
import {useSlashToSearch} from '@/shared/components/list2/useSlashToSearch';
import {useMemo, useRef, useState} from 'react';

import {
    DEFAULT_SERVER_SORT,
    DEFAULT_SERVER_SORT_DIRECTIONS,
    SERVER_SORT_KEYS,
    SERVER_STATUS_FILTERS,
    type ServerListEntryI,
    type ServerSortKeyType,
    type ServerStatusFilterType,
    countServersByStatusFilter,
    matchesServerSearch,
    matchesServerStatusFilter,
    sortServers,
} from '../utils/serverStatus';

const useServerList = <ServerType extends ServerListEntryI>(servers: ServerType[]) => {
    const [listSearchText, setListSearchText] = useState('');
    const [searchText, setSearchText] = useState('');

    const searchInputRef = useRef<HTMLInputElement>(null);

    const {searchParams, updateListSearchParams} = useListSearchParams(servers.length);

    useSlashToSearch(searchInputRef);

    const statusFilter = parseListFilter<ServerStatusFilterType>(
        searchParams.get('status'),
        SERVER_STATUS_FILTERS,
        'all'
    );

    const sortKeyParam = searchParams.get('sort');
    const sortDirectionParam = searchParams.get('dir');

    const sort = useMemo(
        () =>
            parseSort<ServerSortKeyType>(
                sortKeyParam,
                sortDirectionParam,
                SERVER_SORT_KEYS,
                DEFAULT_SERVER_SORT,
                DEFAULT_SERVER_SORT_DIRECTIONS
            ),
        [sortDirectionParam, sortKeyParam]
    );

    const searchedServers = useMemo(
        () => servers.filter((server) => matchesServerSearch(server, listSearchText)),
        [listSearchText, servers]
    );

    const statusCounts = useMemo(() => countServersByStatusFilter(searchedServers), [searchedServers]);

    const visibleServers = useMemo(
        () =>
            sortServers(
                searchedServers.filter((server) => matchesServerStatusFilter(server, statusFilter)),
                sort
            ),
        [searchedServers, sort, statusFilter]
    );

    const handleStatusFilterChange = (nextStatusFilter: ServerStatusFilterType) =>
        updateListSearchParams({status: nextStatusFilter === 'all' ? undefined : nextStatusFilter});

    const handleSortChange = (nextSort: ListSortI<ServerSortKeyType>) =>
        updateListSearchParams({
            dir: nextSort.direction === DEFAULT_SERVER_SORT_DIRECTIONS[nextSort.key] ? undefined : nextSort.direction,
            sort: nextSort.key === DEFAULT_SERVER_SORT.key ? undefined : nextSort.key,
        });

    const handleColumnSortClick = (key: ServerSortKeyType) =>
        handleSortChange(getNextSort(sort, key, DEFAULT_SERVER_SORT_DIRECTIONS));

    const handleSearchTextChange = (nextSearchText: string) => {
        setSearchText(nextSearchText);

        runListViewTransition(() => setListSearchText(nextSearchText), servers.length);
    };

    const handleClearListFilters = () => {
        setSearchText('');
        setListSearchText('');

        handleStatusFilterChange('all');
    };

    return {
        handleClearListFilters,
        handleColumnSortClick,
        handleSearchTextChange,
        handleSortChange,
        handleStatusFilterChange,
        listSearchText,
        searchInputRef,
        searchText,
        sort,
        statusCounts,
        statusFilter,
        visibleServers,
    };
};

export default useServerList;

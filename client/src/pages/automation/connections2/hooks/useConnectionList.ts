import {Connection, Tag} from '@/shared/middleware/automation/configuration';
import {ComponentDefinitionBasic} from '@/shared/middleware/platform/configuration';
import {useCallback, useEffect, useMemo, useRef, useState} from 'react';
import {useSearchParams} from 'react-router-dom';

import {type ConnectionListBodyProps} from '../components/ConnectionListBody';
import {buildConnectionGroups, getLatestComponentDisplays} from '../utils/connectionGroups';
import {
    type ConnectionSortI,
    type ConnectionSortKeyType,
    type ConnectionStatusFilterType,
    DEFAULT_SORT,
    DEFAULT_SORT_DIRECTIONS,
    countByStatusFilter,
    getConnectionHealth,
    getNextSort,
    matchesSearch,
    matchesStatusFilter,
    parseSort,
    parseStatusFilter,
    sortConnections,
} from '../utils/connectionStatus';
import {runListViewTransition, shouldAnimateList} from '../utils/listViewTransition';

const isTypingTarget = (target: EventTarget | null) =>
    target instanceof HTMLElement &&
    (target.isContentEditable || ['INPUT', 'SELECT', 'TEXTAREA'].includes(target.tagName));

// A dialog, menu or popover owns its keys (a menu's typeahead, for one), and the search box sits behind it.
const OVERLAY_SELECTOR = '[role="alertdialog"], [role="dialog"], [role="listbox"], [role="menu"]';

const isInsideOverlay = (target: EventTarget | null) =>
    (target instanceof Element && !!target.closest(OVERLAY_SELECTOR)) || !!document.querySelector(OVERLAY_SELECTOR);

interface UseConnectionListPropsI<ConnectionType extends Connection> {
    componentDefinitions?: ComponentDefinitionBasic[];
    connections?: ConnectionType[];
    tags?: Tag[];
}

export const useConnectionList = <ConnectionType extends Connection>({
    componentDefinitions,
    connections,
    tags,
}: UseConnectionListPropsI<ConnectionType>) => {
    // The search box shows what is typed at once; the list follows inside a view transition, so the rows can move.
    const [listSearchText, setListSearchText] = useState('');
    const [reconnectedConnectionIds, setReconnectedConnectionIds] = useState<number[]>([]);
    const [searchText, setSearchText] = useState('');

    const invalidConnectionIdsRef = useRef<Set<number> | undefined>(undefined);
    // The rows the user opened or closed, by connection id. A ref, not state: a row keeps its own open state, and this
    // only lets a row that a search hid come back the way the user left it, without re-rendering the page on a toggle.
    const openChoiceByConnectionIdRef = useRef(new Map<number, boolean>());
    const searchInputRef = useRef<HTMLInputElement>(null);

    const [searchParams, setSearchParams] = useSearchParams();

    const statusFilter = parseStatusFilter(searchParams.get('status'));
    const sortKeyParam = searchParams.get('sort');
    const sortDirectionParam = searchParams.get('dir');
    const groupByApp = searchParams.get('group') === 'app';

    // No search or status filter can show more rows than the sidebar's list holds, so it bounds every list change.
    const maxRowCount = connections?.length ?? 0;

    // From the raw parameters, so typing in the search box does not hand the list a new sort and re-sort it.
    const sort = useMemo(() => parseSort(sortKeyParam, sortDirectionParam), [sortDirectionParam, sortKeyParam]);

    const searchedConnections = useMemo(
        () => (connections ?? []).filter((connection) => matchesSearch(connection, listSearchText)),
        [connections, listSearchText]
    );

    const statusCounts = useMemo(() => countByStatusFilter(searchedConnections), [searchedConnections]);

    // Title and icon per component, from its latest version, for the app group headers.
    const componentDisplays = useMemo(
        () => getLatestComponentDisplays(componentDefinitions ?? []),
        [componentDefinitions]
    );

    // Under "Needs attention" a connection reconnected this visit stays in view, so the fix resolves where the user
    // was looking and names what runs again, instead of the row silently dropping out of the filter.
    const visibleConnections = useMemo(
        () =>
            sortConnections(
                searchedConnections.filter(
                    (connection) =>
                        matchesStatusFilter(connection, statusFilter) ||
                        (statusFilter === 'attention' &&
                            connection.id !== undefined &&
                            reconnectedConnectionIds.includes(connection.id))
                ),
                sort
            ),
        [reconnectedConnectionIds, searchedConnections, sort, statusFilter]
    );

    const connectionGroups = useMemo(
        () => buildConnectionGroups(visibleConnections, reconnectedConnectionIds),
        [reconnectedConnectionIds, visibleConnections]
    );

    const attentionCountByComponent = useMemo(() => {
        const counts = new Map<string, number>();

        visibleConnections
            .filter((connection) => getConnectionHealth(connection).credentialsInvalid)
            .forEach((connection) =>
                counts.set(connection.componentName, (counts.get(connection.componentName) ?? 0) + 1)
            );

        return counts;
    }, [visibleConnections]);

    // One stable array per connection, so the memoized rows do not re-render on every page render.
    const remainingTagsByConnectionId = useMemo(() => {
        const remainingTags = new Map<number, Tag[] | undefined>();

        (connections ?? []).forEach((connection) => {
            if (connection.id === undefined) {
                return;
            }

            const connectionTagIds = connection.tags?.map((tag) => tag.id);

            remainingTags.set(
                connection.id,
                tags?.filter((tag) => !connectionTagIds?.includes(tag.id))
            );
        });

        return remainingTags;
    }, [connections, tags]);

    // Stable, so the memoized rows never re-render because of them.
    const getConnectionOpenChoice = useCallback(
        (connectionId: number) => openChoiceByConnectionIdRef.current.get(connectionId),
        []
    );

    const handleConnectionOpenChange = useCallback((connectionId: number, open: boolean) => {
        openChoiceByConnectionIdRef.current.set(connectionId, open);
    }, []);

    // The sidebar builds its own links, so it is told which list settings to carry over when the user switches filter.
    const preservedSearchParams = useMemo(() => {
        const params: Record<string, string> = {};

        if (statusFilter !== 'all') {
            params.status = statusFilter;
        }

        if (sort.key !== DEFAULT_SORT.key) {
            params.sort = sort.key;
        }

        if (sort.direction !== DEFAULT_SORT_DIRECTIONS[sort.key]) {
            params.dir = sort.direction;
        }

        if (groupByApp) {
            params.group = 'app';
        }

        return params;
    }, [groupByApp, sort, statusFilter]);

    /** Writes list settings to the URL; a value of `undefined` removes the parameter, so defaults keep the URL clean. */
    const updateListSearchParams = (updates: Record<string, string | undefined>) => {
        setSearchParams(
            (previousSearchParams) => {
                const nextSearchParams = new URLSearchParams(previousSearchParams);

                Object.entries(updates).forEach(([key, value]) => {
                    if (value === undefined) {
                        nextSearchParams.delete(key);
                    } else {
                        nextSearchParams.set(key, value);
                    }
                });

                return nextSearchParams;
            },
            {replace: true, viewTransition: shouldAnimateList(maxRowCount)}
        );
    };

    const handleStatusFilterChange = (nextStatusFilter: ConnectionStatusFilterType) =>
        updateListSearchParams({status: nextStatusFilter === 'all' ? undefined : nextStatusFilter});

    const handleSortChange = (nextSort: ConnectionSortI) =>
        updateListSearchParams({
            dir: nextSort.direction === DEFAULT_SORT_DIRECTIONS[nextSort.key] ? undefined : nextSort.direction,
            sort: nextSort.key === DEFAULT_SORT.key ? undefined : nextSort.key,
        });

    const handleColumnSortClick = (key: ConnectionSortKeyType) => handleSortChange(getNextSort(sort, key));

    const handleGroupByAppChange = (nextGroupByApp: boolean) =>
        updateListSearchParams({group: nextGroupByApp ? 'app' : undefined});

    const handleSearchTextChange = (nextSearchText: string) => {
        setSearchText(nextSearchText);

        runListViewTransition(() => setListSearchText(nextSearchText), maxRowCount);
    };

    const handleClearListFilters = () => {
        setSearchText('');
        setListSearchText('');

        handleStatusFilterChange('all');
    };

    // Remembers which connections were broken on the last load, so one that comes back valid (after Reconnect, or a
    // fix made elsewhere) can be shown as reconnected instead of silently changing places.
    useEffect(() => {
        if (!connections) {
            return;
        }

        const invalidConnectionIds = new Set(
            connections
                .filter((connection) => connection.id !== undefined && connection.credentialStatus === 'INVALID')
                .map((connection) => connection.id!)
        );

        const previousInvalidConnectionIds = invalidConnectionIdsRef.current;

        invalidConnectionIdsRef.current = invalidConnectionIds;

        if (!previousInvalidConnectionIds) {
            return;
        }

        const fixedConnectionIds = connections
            .filter(
                (connection) =>
                    connection.id !== undefined &&
                    previousInvalidConnectionIds.has(connection.id) &&
                    !invalidConnectionIds.has(connection.id)
            )
            .map((connection) => connection.id!);

        setReconnectedConnectionIds((currentIds) => {
            const stillValidIds = currentIds.filter((id) => !invalidConnectionIds.has(id));
            const nextIds = [...new Set([...stillValidIds, ...fixedConnectionIds])];

            return nextIds.length === currentIds.length && nextIds.every((id) => currentIds.includes(id))
                ? currentIds
                : nextIds;
        });
    }, [connections]);

    useEffect(() => {
        const handleKeyDown = (event: KeyboardEvent) => {
            const searchInput = searchInputRef.current;

            if (
                event.key !== '/' ||
                event.metaKey ||
                event.ctrlKey ||
                event.defaultPrevented ||
                !searchInput ||
                isTypingTarget(event.target) ||
                isInsideOverlay(event.target)
            ) {
                return;
            }

            event.preventDefault();

            searchInput.focus();
        };

        document.addEventListener('keydown', handleKeyDown);

        return () => document.removeEventListener('keydown', handleKeyDown);
    }, []);

    const listBodyProps: Omit<ConnectionListBodyProps<ConnectionType>, 'renderConnectionRow'> = {
        attentionCountByComponent,
        componentDisplays,
        connectionGroups,
        groupByApp,
        listSearchText,
        onClearListFilters: handleClearListFilters,
        onColumnSortClick: handleColumnSortClick,
        sort,
        statusFilter,
        visibleConnections,
    };

    return {
        attentionCountByComponent,
        componentDisplays,
        connectionGroups,
        getConnectionOpenChoice,
        groupByApp,
        handleClearListFilters,
        handleColumnSortClick,
        handleConnectionOpenChange,
        handleGroupByAppChange,
        handleSearchTextChange,
        handleSortChange,
        handleStatusFilterChange,
        listBodyProps,
        listSearchText,
        preservedSearchParams,
        reconnectedConnectionIds,
        remainingTagsByConnectionId,
        searchInputRef,
        searchText,
        sort,
        statusCounts,
        statusFilter,
        visibleConnections,
    };
};

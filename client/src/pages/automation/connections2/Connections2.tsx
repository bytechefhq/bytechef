import Button from '@/components/Button/Button';
import EmptyFilterResult from '@/components/EmptyFilterResult';
import EmptyState from '@/components/EmptyState/EmptyState';
import LazyLoadSVG from '@/components/LazyLoadSVG/LazyLoadSVG';
import PageLoader from '@/components/PageLoader';
import {Skeleton} from '@/components/ui/skeleton';
import {CONNECTIONS_DOCUMENTATION_URL} from '@/pages/automation/journey/automationJourneySteps';
import useOpenInProject from '@/pages/automation/project-deployments/hooks/useOpenInProject';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import ConnectionsLeftSidebarNav from '@/shared/components/connection/ConnectionsLeftSidebarNav';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import {useAnalytics} from '@/shared/hooks/useAnalytics';
import {useEnvironmentScopeNote} from '@/shared/hooks/useEnvironmentScopeNote';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {Connection} from '@/shared/middleware/automation/configuration';
import {useCreateConnectionMutation} from '@/shared/mutations/automation/connections.mutations';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {
    ConnectionKeys,
    useGetConnectionTagsQuery,
    useGetWorkspaceConnectionsQuery,
} from '@/shared/queries/automation/connections.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {
    ArrowDownIcon,
    ArrowUpDownIcon,
    ArrowUpIcon,
    CheckIcon,
    CircleCheckIcon,
    ComponentIcon,
    Link2Icon,
    PlusIcon,
} from 'lucide-react';
import {type ReactNode, useCallback, useEffect, useMemo, useRef, useState} from 'react';
import {useSearchParams} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

import ConnectionRow from './components/ConnectionRow';
import ConnectionsToolbar, {SORT_KEY_LABELS, getSortDirectionLabel} from './components/ConnectionsToolbar';
import LazyConnectionDialog, {preloadConnectionDialog} from './components/LazyConnectionDialog';
import {
    CONNECTION_LIST_CONTAINER_CLASS_NAME,
    CONNECTION_ROW_AREA_CLASS_NAMES,
    CONNECTION_ROW_GRID_CLASS_NAME,
} from './components/connectionRowGrid';
import {useOpenByDefaultConnections} from './hooks/useOpenByDefaultConnections';
import {buildConnectionGroups, getLatestComponentDisplays, isGroupedByApp} from './utils/connectionGroups';
import {
    type ConnectionSortI,
    type ConnectionSortKeyType,
    type ConnectionStatusFilterType,
    DEFAULT_SORT,
    DEFAULT_SORT_DIRECTIONS,
    countByStatusFilter,
    getConnectionHealth,
    getNextSort,
    groupByComponent,
    matchesSearch,
    matchesStatusFilter,
    parseSort,
    parseStatusFilter,
    sortConnections,
} from './utils/connectionStatus';
import {LIST_VIEW_TRANSITION_CSS, runListViewTransition, shouldAnimateList} from './utils/listViewTransition';

const SKELETON_ROW_COUNT = 8;

/** Why a status filter shows nothing, in terms of the connections themselves rather than "no results". */
const EMPTY_STATUS_FILTER_MESSAGES: Record<ConnectionStatusFilterType, string> = {
    all: 'No connections to show.',
    attention: 'Nothing needs attention.',
    inUse: 'No workflow uses any of these connections yet.',
    unused: 'Workflows use every one of these connections.',
};

const isTypingTarget = (target: EventTarget | null) =>
    target instanceof HTMLElement &&
    (target.isContentEditable || ['INPUT', 'SELECT', 'TEXTAREA'].includes(target.tagName));

// A dialog, menu or popover owns its keys (a menu's typeahead, for one), and the search box sits behind it.
const OVERLAY_SELECTOR = '[role="alertdialog"], [role="dialog"], [role="listbox"], [role="menu"]';

const isInsideOverlay = (target: EventTarget | null) =>
    (target instanceof Element && !!target.closest(OVERLAY_SELECTOR)) || !!document.querySelector(OVERLAY_SELECTOR);

export const Connections2 = () => {
    // The search box shows what is typed at once; the list follows inside a view transition, so the rows can move.
    const [listSearchText, setListSearchText] = useState('');
    const [newConnectionDialogOpen, setNewConnectionDialogOpen] = useState(false);
    const [reconnectedConnectionIds, setReconnectedConnectionIds] = useState<number[]>([]);
    const [searchText, setSearchText] = useState('');

    const invalidConnectionIdsRef = useRef<Set<number> | undefined>(undefined);
    // The button that opened the new connection dialog. The dialog has no trigger of its own here (it loads on first
    // use), so nothing would return focus to the button when it closes.
    const newConnectionOpenerRef = useRef<HTMLElement | null>(null);
    // The rows the user opened or closed, by connection id. A ref, not state: a row keeps its own open state, and this
    // only lets a row that a search hid come back the way the user left it, without re-rendering the page on a toggle.
    const openChoiceByConnectionIdRef = useRef(new Map<number, boolean>());
    const searchInputRef = useRef<HTMLInputElement>(null);

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const [searchParams, setSearchParams] = useSearchParams();

    const {captureEmptyStateAction} = useAnalytics();

    const environmentScopeNote = useEnvironmentScopeNote();

    // Called once here and handed to the rows: inside a row it would re-render every row on every URL change.
    const {openProjectWorkflow} = useOpenInProject();

    const componentName = searchParams.get('componentName');
    const tagId = searchParams.get('tagId');
    const statusFilter = parseStatusFilter(searchParams.get('status'));
    const sortKeyParam = searchParams.get('sort');
    const sortDirectionParam = searchParams.get('dir');
    const groupByApp = searchParams.get('group') === 'app';

    const hasSidebarFilter = !!componentName || !!tagId;

    const {data: componentDefinitions, isLoading: componentsLoading} = useGetComponentDefinitionsQuery({
        connectionDefinitions: true,
    });

    const {
        data: connections,
        error: connectionsError,
        isLoading: connectionsIsLoading,
    } = useGetWorkspaceConnectionsQuery({
        componentName: componentName ? componentName : undefined,
        environmentId: currentEnvironmentId,
        id: currentWorkspaceId!,
        tagId: tagId ? parseInt(tagId) : undefined,
    });

    const {
        data: unfilteredConnections,
        error: unfilteredConnectionsError,
        isLoading: unfilteredConnectionsIsLoading,
    } = useGetWorkspaceConnectionsQuery(
        {
            environmentId: currentEnvironmentId,
            id: currentWorkspaceId!,
        },
        hasSidebarFilter
    );

    const {data: tags, error: tagsError, isLoading: tagsIsLoading} = useGetConnectionTagsQuery();

    const listIsLoading = componentsLoading || connectionsIsLoading || tagsIsLoading;

    const componentRowsAreLoading = componentsLoading || connectionsIsLoading || unfilteredConnectionsIsLoading;

    const {firstListReady, openByDefaultConnectionIds} = useOpenByDefaultConnections({
        componentDefinitions,
        connections,
        groupByApp,
        listIsLoading,
        sort: parseSort(sortKeyParam, sortDirectionParam),
        statusFilter,
    });

    const isFirstRun = !hasSidebarFilter && connections?.length === 0;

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
        const remainingTags = new Map<number, typeof tags>();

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

    const pageTitle = useMemo(() => {
        if (componentName) {
            return (
                componentDefinitions?.find((componentDefinition) => componentDefinition.name === componentName)
                    ?.title || componentName
            );
        }

        if (tagId) {
            const tagName = tags?.find((tag) => tag.id === parseInt(tagId))?.name;

            return tagName ? `Tagged “${tagName}”` : 'Tagged';
        }

        return 'All connections';
    }, [componentDefinitions, componentName, tagId, tags]);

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

    const openNewConnectionDialog = (opener: HTMLElement) => {
        newConnectionOpenerRef.current = opener;

        setNewConnectionDialogOpen(true);
    };

    const handleNewConnectionDialogClose = () => {
        setNewConnectionDialogOpen(false);

        const opener = newConnectionOpenerRef.current;

        const focusedElement = document.activeElement;

        // The dialog reports its close 300ms after it starts closing. By then the user may have moved on (pressed "/"
        // to search, say), so focus returns to the opener only if it was left nowhere or is still in the closing
        // dialog. The opener is gone when creating the first connection swapped the empty state for the list.
        const focusWasLeftBehind =
            !focusedElement || focusedElement === document.body || !!focusedElement.closest('[role="dialog"]');

        if (opener?.isConnected && focusWasLeftBehind) {
            opener.focus();
        }
    };

    const renderConnectionRow = (connection: Connection, nested = false) => (
        <ConnectionRow
            componentDefinitions={componentDefinitions!}
            connection={connection}
            getOpenChoice={getConnectionOpenChoice}
            key={connection.id}
            nested={nested}
            onOpenChange={handleConnectionOpenChange}
            onOpenWorkflow={openProjectWorkflow}
            openByDefault={connection.id !== undefined && openByDefaultConnectionIds.has(connection.id)}
            reconnected={connection.id !== undefined && reconnectedConnectionIds.includes(connection.id)}
            remainingTags={connection.id !== undefined ? remainingTagsByConnectionId.get(connection.id) : undefined}
        />
    );

    const showList = !isFirstRun && !(hasSidebarFilter && connections?.length === 0);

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

    return (
        <LayoutContainer
            header={
                listIsLoading || !firstListReady ? (
                    <ListHeaderSkeleton />
                ) : (
                    !isFirstRun && (
                        <Header
                            centerTitle={true}
                            position="main"
                            right={
                                <div className="flex items-center gap-2">
                                    {showList && componentDefinitions && (
                                        <ConnectionsToolbar
                                            counts={statusCounts}
                                            groupByApp={groupByApp}
                                            onGroupByAppChange={handleGroupByAppChange}
                                            onSearchTextChange={handleSearchTextChange}
                                            onSortChange={handleSortChange}
                                            onStatusFilterChange={handleStatusFilterChange}
                                            searchInputRef={searchInputRef}
                                            searchText={searchText}
                                            sort={sort}
                                            statusFilter={statusFilter}
                                        />
                                    )}

                                    {componentDefinitions && (
                                        <Button
                                            aria-label="New Connection"
                                            onClick={(event) => openNewConnectionDialog(event.currentTarget)}
                                            onFocus={preloadConnectionDialog}
                                            onPointerEnter={preloadConnectionDialog}
                                        >
                                            <PlusIcon className="sm:hidden" />

                                            <span className="hidden sm:inline">New Connection</span>
                                        </Button>
                                    )}
                                </div>
                            }
                            title={
                                <h1 className="flex items-baseline gap-2">
                                    <span className="truncate font-semibold">{pageTitle}</span>

                                    {connections && (
                                        <span
                                            aria-label={`${connections.length} ${connections.length === 1 ? 'connection' : 'connections'}`}
                                            className="text-base font-medium text-content-neutral-secondary tabular-nums"
                                        >
                                            {connections.length}
                                        </span>
                                    )}
                                </h1>
                            }
                        />
                    )
                )
            }
            leftSidebarBody={
                <ConnectionsLeftSidebarNav
                    componentDefinitions={componentDefinitions}
                    connections={hasSidebarFilter ? unfilteredConnections : connections}
                    connectionsAreLoading={componentRowsAreLoading}
                    currentComponentName={componentName ?? undefined}
                    currentTagId={tagId ? parseInt(tagId) : undefined}
                    preservedSearchParams={preservedSearchParams}
                    tags={tags}
                    tagsIsLoading={tagsIsLoading}
                />
            }
            leftSidebarHeader={<Header position="sidebar" title="Connections" />}
            leftSidebarHidden={isFirstRun}
            leftSidebarWidth="64"
        >
            {newConnectionDialogOpen && componentDefinitions && (
                <LazyConnectionDialog
                    componentDefinitions={componentDefinitions}
                    connection={{environmentId: currentEnvironmentId} as Connection}
                    connectionTagsQueryKey={ConnectionKeys.connectionTags}
                    connectionsQueryKey={ConnectionKeys.connections}
                    onClose={handleNewConnectionDialogClose}
                    useCreateConnectionMutation={useCreateConnectionMutation}
                    useGetConnectionTagsQuery={useGetConnectionTagsQuery}
                />
            )}

            <PageLoader errors={[connectionsError, tagsError, unfilteredConnectionsError]} loading={false}>
                {listIsLoading || !firstListReady ? (
                    <ConnectionListSkeleton />
                ) : showList && componentDefinitions ? (
                    <div
                        className={twMerge(
                            CONNECTION_LIST_CONTAINER_CLASS_NAME,
                            'flex w-full flex-col gap-3 self-start px-4 pt-1 pb-6 3xl:mx-auto 3xl:w-4/5'
                        )}
                    >
                        <style>{LIST_VIEW_TRANSITION_CSS}</style>

                        <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
                            {visibleConnections.length > 0 && (
                                <ConnectionListColumnHeader onColumnSortClick={handleColumnSortClick} sort={sort} />
                            )}

                            {visibleConnections.length > 0 ? (
                                connectionGroups.map((connectionGroup) => (
                                    // The main body keeps one key whether it stands alone or under the pinned group,
                                    // so its rows are not remounted when the pinned group appears or empties, or when a
                                    // list of nothing but broken connections turns into "All fixed".
                                    <section
                                        aria-label={connectionGroup.label || 'Connections'}
                                        className="border-b border-stroke-neutral-secondary last:border-b-0"
                                        key={
                                            connectionGroups.length > 1 && connectionGroup.kind !== 'rest'
                                                ? 'pinned'
                                                : 'main'
                                        }
                                    >
                                        {connectionGroup.label && (
                                            <h2
                                                className={twMerge(
                                                    'flex items-center gap-2 border-b border-stroke-neutral-secondary bg-surface-neutral-secondary/50 px-3 py-1 text-sm font-semibold',
                                                    connectionGroup.kind === 'attention' &&
                                                        'text-content-destructive-primary',
                                                    connectionGroup.kind === 'fixed' && 'text-content-success-primary',
                                                    connectionGroup.kind === 'rest' && 'text-content-neutral-secondary'
                                                )}
                                                style={{
                                                    viewTransitionName: `connection-group-${connectionGroup.kind === 'rest' ? 'rest' : 'pinned'}`,
                                                }}
                                            >
                                                {connectionGroup.kind === 'fixed' && (
                                                    <CheckIcon
                                                        aria-hidden="true"
                                                        className="size-3.5 motion-safe:animate-in motion-safe:duration-300 motion-safe:zoom-in-50"
                                                    />
                                                )}

                                                {connectionGroup.label}

                                                <span className="font-medium tabular-nums">
                                                    {connectionGroup.countLabel}
                                                </span>
                                            </h2>
                                        )}

                                        <ul role="list">
                                            {isGroupedByApp(connectionGroup.kind, groupByApp)
                                                ? groupByComponent(
                                                      connectionGroup.connections,
                                                      (groupComponentName) =>
                                                          componentDisplays.get(groupComponentName)?.title ||
                                                          groupComponentName
                                                  ).map((appGroup) => (
                                                      <ConnectionAppGroup
                                                          attentionCount={
                                                              connectionGroup.kind === 'rest'
                                                                  ? (attentionCountByComponent.get(
                                                                        appGroup.componentName
                                                                    ) ?? 0)
                                                                  : 0
                                                          }
                                                          componentIcon={
                                                              componentDisplays.get(appGroup.componentName)?.icon
                                                          }
                                                          componentName={appGroup.componentName}
                                                          componentTitle={appGroup.componentTitle}
                                                          connections={appGroup.connections}
                                                          key={appGroup.componentName}
                                                      >
                                                          {appGroup.connections.map((connection) =>
                                                              renderConnectionRow(connection, true)
                                                          )}
                                                      </ConnectionAppGroup>
                                                  ))
                                                : connectionGroup.connections.map((connection) =>
                                                      renderConnectionRow(connection)
                                                  )}
                                        </ul>
                                    </section>
                                ))
                            ) : (
                                <div className="flex flex-col items-center gap-3 px-4 py-12 text-center">
                                    {!listSearchText && statusFilter === 'attention' ? (
                                        <p className="flex flex-col items-center gap-1 text-sm text-content-neutral-secondary">
                                            <span className="flex items-center gap-2 font-medium text-content-success-primary">
                                                <CircleCheckIcon aria-hidden="true" className="size-4 flex-none" />
                                                Nothing needs attention.
                                            </span>

                                            <span>No saved credentials have been rejected.</span>
                                        </p>
                                    ) : (
                                        <p className="text-sm text-content-neutral-secondary">
                                            {listSearchText
                                                ? `No connections match “${listSearchText.trim()}”.`
                                                : EMPTY_STATUS_FILTER_MESSAGES[statusFilter]}
                                        </p>
                                    )}

                                    <Button
                                        label={
                                            listSearchText && statusFilter !== 'all'
                                                ? 'Clear search and status'
                                                : listSearchText
                                                  ? 'Clear search'
                                                  : 'Show all'
                                        }
                                        onClick={handleClearListFilters}
                                        size="sm"
                                        variant="outline"
                                    />
                                </div>
                            )}
                        </div>
                    </div>
                ) : hasSidebarFilter ? (
                    <EmptyFilterResult entityName="connections" entityTitle="Connections" />
                ) : (
                    <EmptyState
                        actions={
                            componentDefinitions && (
                                <Button
                                    label="Create Connection"
                                    onClick={(event) => {
                                        captureEmptyStateAction('connections', 'create_connection');

                                        openNewConnectionDialog(event.currentTarget);
                                    }}
                                    onFocus={preloadConnectionDialog}
                                    onPointerEnter={preloadConnectionDialog}
                                />
                            )
                        }
                        description="A connection stores the credentials an app needs, like an API key or an OAuth sign-in, so workflow steps can act for you. You can also create one from a step while building a workflow."
                        docsLink={{href: CONNECTIONS_DOCUMENTATION_URL, label: 'How connections work'}}
                        icon={<Link2Icon />}
                        note={environmentScopeNote}
                        title="Connect your first app"
                    />
                )}
            </PageLoader>
        </LayoutContainer>
    );
};

interface ConnectionAppGroupProps {
    attentionCount: number;
    children: ReactNode;
    componentIcon?: string;
    componentName: string;
    componentTitle: string;
    connections: Connection[];
}

/**
 * One app and its connections. The header carries the app's icon and name, and the rows under it leave their icon
 * slot empty, so the eye reads app, then connection. Every app gets a header, even with one connection, so the
 * hierarchy never changes partway down the list. The usage split says which duplicates are safe to delete.
 */
const ConnectionAppGroup = ({
    attentionCount,
    children,
    componentIcon,
    componentName,
    componentTitle,
    connections,
}: ConnectionAppGroupProps) => {
    const inUseCount = connections.filter((connection) => getConnectionHealth(connection).inUse).length;
    const unusedCount = connections.length - inUseCount;

    const usageSummary = [
        `${connections.length} ${connections.length === 1 ? 'connection' : 'connections'}`,
        [inUseCount > 0 && `${inUseCount} in use`, unusedCount > 0 && `${unusedCount} unused`]
            .filter(Boolean)
            .join(', '),
        attentionCount > 0 && `${attentionCount} more under Needs attention`,
    ]
        .filter(Boolean)
        .join(' · ');

    return (
        <li className="border-b border-stroke-neutral-secondary last:border-b-0">
            <div
                className={twMerge(
                    CONNECTION_ROW_GRID_CLASS_NAME,
                    'min-h-10 border-b border-stroke-neutral-secondary bg-surface-neutral-secondary/60 py-1.5'
                )}
                style={{viewTransitionName: `connection-app-${componentName}`}}
            >
                <h3 className="col-[2/-1] flex min-w-0 flex-wrap items-center gap-x-2 gap-y-0.5">
                    <span className="flex min-w-0 items-center gap-2">
                        {componentIcon ? (
                            <LazyLoadSVG
                                className="size-5 flex-none"
                                preloader={<ComponentIcon className="size-5" />}
                                src={componentIcon}
                            />
                        ) : (
                            <ComponentIcon aria-hidden="true" className="size-5 flex-none" />
                        )}

                        <span className="truncate text-sm font-semibold text-content-neutral-primary">
                            {componentTitle}
                        </span>
                    </span>

                    <span className="text-xs text-content-neutral-secondary tabular-nums">{usageSummary}</span>
                </h3>
            </div>

            <ul aria-label={componentTitle} role="list">
                {children}
            </ul>
        </li>
    );
};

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
const ConnectionListColumnHeader = ({onColumnSortClick, sort}: ConnectionListColumnHeaderProps) => {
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
        className={twMerge(
            CONNECTION_LIST_CONTAINER_CLASS_NAME,
            'flex w-full flex-col gap-3 self-start px-4 3xl:mx-auto 3xl:w-4/5'
        )}
    >
        <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
            <ConnectionListColumnHeader />

            {Array.from({length: SKELETON_ROW_COUNT}, (_, index) => (
                <div
                    className={twMerge(
                        CONNECTION_ROW_GRID_CLASS_NAME,
                        'min-h-12 border-b border-stroke-neutral-secondary py-2 last:border-b-0 @4xl/connections:py-0'
                    )}
                    key={index}
                >
                    <Skeleton className={twMerge(CONNECTION_ROW_AREA_CLASS_NAMES.expand, 'size-5')} />

                    <Skeleton className={twMerge(CONNECTION_ROW_AREA_CLASS_NAMES.name, 'h-4 w-40')} />

                    <Skeleton className={twMerge(CONNECTION_ROW_AREA_CLASS_NAMES.tags, 'h-5 w-12 rounded-full')} />

                    <Skeleton className={twMerge(CONNECTION_ROW_AREA_CLASS_NAMES.status, 'h-4 w-16')} />

                    <Skeleton className={twMerge(CONNECTION_ROW_AREA_CLASS_NAMES.date, 'h-4 w-20')} />

                    <span className={CONNECTION_ROW_AREA_CLASS_NAMES.menu} />
                </div>
            ))}
        </div>
    </div>
);

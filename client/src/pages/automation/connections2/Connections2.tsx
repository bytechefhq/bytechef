import Button from '@/components/Button/Button';
import EmptyFilterResult from '@/components/EmptyFilterResult';
import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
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
import {Link2Icon, PlusIcon} from 'lucide-react';
import {useMemo, useRef, useState} from 'react';
import {useSearchParams} from 'react-router-dom';

import ConnectionListBody from './components/ConnectionListBody';
import ConnectionListSkeleton from './components/ConnectionListSkeleton';
import ConnectionRow from './components/ConnectionRow';
import ConnectionsToolbar from './components/ConnectionsToolbar';
import LazyConnectionDialog, {preloadConnectionDialog} from './components/LazyConnectionDialog';
import {useConnectionList} from './hooks/useConnectionList';
import {useOpenByDefaultConnections} from './hooks/useOpenByDefaultConnections';

export const Connections2 = () => {
    const [newConnectionDialogOpen, setNewConnectionDialogOpen] = useState(false);

    // The button that opened the new connection dialog. The dialog has no trigger of its own here (it loads on first
    // use), so nothing would return focus to the button when it closes.
    const newConnectionOpenerRef = useRef<HTMLElement | null>(null);

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const [searchParams] = useSearchParams();

    const {captureEmptyStateAction} = useAnalytics();

    const environmentScopeNote = useEnvironmentScopeNote();

    // Called once here and handed to the rows: inside a row it would re-render every row on every URL change.
    const {openProjectWorkflow} = useOpenInProject();

    const componentName = searchParams.get('componentName');
    const tagId = searchParams.get('tagId');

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

    const {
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
    } = useConnectionList({componentDefinitions, connections, tags});

    const listIsLoading = componentsLoading || connectionsIsLoading || tagsIsLoading;

    const componentRowsAreLoading = componentsLoading || connectionsIsLoading || unfilteredConnectionsIsLoading;

    const {firstListReady, openByDefaultConnectionIds} = useOpenByDefaultConnections({
        componentDefinitions,
        connections,
        groupByApp,
        listIsLoading,
        sort,
        statusFilter,
    });

    const isFirstRun = !hasSidebarFilter && connections?.length === 0;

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
                    <ConnectionListBody
                        attentionCountByComponent={attentionCountByComponent}
                        componentDisplays={componentDisplays}
                        connectionGroups={connectionGroups}
                        groupByApp={groupByApp}
                        listSearchText={listSearchText}
                        onClearListFilters={handleClearListFilters}
                        onColumnSortClick={handleColumnSortClick}
                        renderConnectionRow={renderConnectionRow}
                        sort={sort}
                        statusFilter={statusFilter}
                        visibleConnections={visibleConnections}
                    />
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

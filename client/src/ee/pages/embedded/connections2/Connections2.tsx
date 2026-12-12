import Button from '@/components/Button/Button';
import EmptyFilterResult from '@/components/EmptyFilterResult';
import EmptyState from '@/components/EmptyState/EmptyState';
import JourneySteps from '@/components/JourneySteps/JourneySteps';
import PageLoader from '@/components/PageLoader';
import {CONNECTION_STEPS} from '@/ee/pages/embedded/connections/Connections';
import ConnectedUserFilterNav, {
    getConnectedUserLabel,
} from '@/ee/pages/embedded/connections/components/ConnectedUserFilterNav';
import {EMBEDDED_CONNECTIONS_DOCUMENTATION_URL} from '@/ee/pages/embedded/embeddedDocumentationUrls';
import useOpenInEmbeddedEditor from '@/ee/pages/embedded/shared/useOpenInEmbeddedEditor';
import {Connection, Tag} from '@/ee/shared/middleware/embedded/configuration';
import {useCreateConnectionMutation} from '@/ee/shared/mutations/embedded/connections.mutations';
import {useGetComponentDefinitionsQuery} from '@/ee/shared/queries/embedded/componentDefinitions.queries';
import {useGetConnectedUserQuery} from '@/ee/shared/queries/embedded/connectedUsers.queries';
import {
    ConnectionKeys,
    useGetAllConnectedUserConnectionsQuery,
    useGetConnectionTagsQuery,
    useGetConnectionsQuery,
} from '@/ee/shared/queries/embedded/connections.queries';
import ConnectionListBody from '@/pages/automation/connections2/components/ConnectionListBody';
import ConnectionListSkeleton from '@/pages/automation/connections2/components/ConnectionListSkeleton';
import ConnectionsToolbar from '@/pages/automation/connections2/components/ConnectionsToolbar';
import LazyConnectionDialog, {
    preloadConnectionDialog,
} from '@/pages/automation/connections2/components/LazyConnectionDialog';
import {useConnectionList} from '@/pages/automation/connections2/hooks/useConnectionList';
import ConnectionsLeftSidebarNav from '@/shared/components/connection/ConnectionsLeftSidebarNav';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import {useEnvironmentScopeNote} from '@/shared/hooks/useEnvironmentScopeNote';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {Link2Icon, PlusIcon} from 'lucide-react';
import {useEffect, useMemo, useRef, useState} from 'react';
import {useSearchParams} from 'react-router-dom';

import ConnectionRow from './components/ConnectionRow';

export const Connections2 = () => {
    const [newConnectionDialogOpen, setNewConnectionDialogOpen] = useState(false);

    const newConnectionOpenerRef = useRef<HTMLElement | null>(null);

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const [searchParams, setSearchParams] = useSearchParams();

    const environmentScopeNote = useEnvironmentScopeNote();

    const {openIntegrationWorkflow} = useOpenInEmbeddedEditor();

    const componentName = searchParams.get('componentName');
    const tagId = searchParams.get('tagId');
    const connectedUserIdParam = searchParams.get('connectedUserId');

    const parsedConnectedUserId = connectedUserIdParam !== null ? Number(connectedUserIdParam) : undefined;

    const connectedUserIdInvalid =
        parsedConnectedUserId !== undefined && !(Number.isInteger(parsedConnectedUserId) && parsedConnectedUserId > 0);

    const connectedUserId = connectedUserIdInvalid ? undefined : parsedConnectedUserId;

    const connectedUserView = connectedUserId !== undefined;

    const hasComponentOrTagFilter = !!componentName || !!tagId;

    const hasSidebarFilter = hasComponentOrTagFilter || connectedUserView;

    const {data: componentDefinitions, isLoading: componentsLoading} = useGetComponentDefinitionsQuery({
        connectionDefinitions: true,
    });

    const {
        data: connections,
        error: connectionsError,
        isLoading: connectionsIsLoading,
    } = useGetConnectionsQuery(
        {
            componentName: componentName ? componentName : undefined,
            environmentId: currentEnvironmentId,
            tagId: tagId ? Number.parseInt(tagId) : undefined,
        },
        !connectedUserView
    );

    const {
        data: unfilteredConnections,
        error: unfilteredConnectionsError,
        isLoading: unfilteredConnectionsIsLoading,
    } = useGetConnectionsQuery({environmentId: currentEnvironmentId}, hasComponentOrTagFilter && !connectedUserView);

    const {
        data: connectedUser,
        error: connectedUserError,
        isLoading: connectedUserIsLoading,
    } = useGetConnectedUserQuery(connectedUserId ?? 0, connectedUserView);

    const {
        data: connectedUserConnections,
        error: connectedUserConnectionsError,
        isLoading: connectedUserConnectionsIsLoading,
    } = useGetAllConnectedUserConnectionsQuery(connectedUserId ?? 0, connectedUserView);

    const {data: tags, error: tagsError, isLoading: tagsIsLoading} = useGetConnectionTagsQuery();

    const connectedUserInOtherEnvironment =
        connectedUser !== undefined && connectedUser.environmentId !== currentEnvironmentId;

    const dropConnectedUserParam = connectedUserIdInvalid || (connectedUserView && connectedUserInOtherEnvironment);

    const connectedUserReady = connectedUser !== undefined && !connectedUserInOtherEnvironment;

    const filteredConnectedUserConnections = useMemo(
        () =>
            connectedUserConnections?.filter(
                (connection) =>
                    (!componentName || connection.componentName === componentName) &&
                    (!tagId || !!connection.tags?.some((tag) => tag.id === Number.parseInt(tagId)))
            ),
        [componentName, connectedUserConnections, tagId]
    );

    const connectedUserTags = useMemo(() => {
        const tagsById = new Map<number, Tag>();

        connectedUserConnections?.forEach((connection) =>
            connection.tags?.forEach((tag) => {
                if (tag.id != null) {
                    tagsById.set(tag.id, tag);
                }
            })
        );

        return [...tagsById.values()];
    }, [connectedUserConnections]);

    const listConnections = useMemo(
        () => (connectedUserView ? (connectedUserReady ? filteredConnectedUserConnections : undefined) : connections),
        [connectedUserReady, connectedUserView, connections, filteredConnectedUserConnections]
    );

    const sidebarConnections = connectedUserView
        ? connectedUserReady
            ? connectedUserConnections
            : []
        : hasComponentOrTagFilter
          ? unfilteredConnections
          : connections;

    const sidebarTags = connectedUserView ? connectedUserTags : tags;

    const provisionedIntegrationInstancesByConnectionId = useMemo(
        () =>
            new Map(
                (connectedUser?.integrationInstances ?? [])
                    .filter((integrationInstance) => integrationInstance.provisioned)
                    .map((integrationInstance) => [integrationInstance.connectionId, integrationInstance])
            ),
        [connectedUser]
    );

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
    } = useConnectionList({componentDefinitions, connections: listConnections, tags});

    const listIsLoading =
        componentsLoading ||
        connectionsIsLoading ||
        tagsIsLoading ||
        connectedUserIsLoading ||
        connectedUserConnectionsIsLoading;

    const componentRowsAreLoading =
        componentsLoading ||
        connectedUserIsLoading ||
        connectionsIsLoading ||
        unfilteredConnectionsIsLoading ||
        connectedUserConnectionsIsLoading;

    const isFirstRun = !hasSidebarFilter && connections?.length === 0;

    const showList = !isFirstRun && (listConnections?.length ?? 0) > 0;

    const pageTitle = useMemo(() => {
        if (connectedUserView) {
            return connectedUser && connectedUserReady ? getConnectedUserLabel(connectedUser) : 'Connected user';
        }

        if (componentName) {
            return (
                componentDefinitions?.find((componentDefinition) => componentDefinition.name === componentName)
                    ?.title || componentName
            );
        }

        if (tagId) {
            const tagName = tags?.find((tag) => tag.id === Number.parseInt(tagId))?.name;

            return tagName ? `Tagged “${tagName}”` : 'Tagged';
        }

        return 'All connections';
    }, [componentDefinitions, componentName, connectedUser, connectedUserReady, connectedUserView, tagId, tags]);

    const sidebarPreservedSearchParams = useMemo(
        () =>
            connectedUserView
                ? {...preservedSearchParams, connectedUserId: String(connectedUserId)}
                : preservedSearchParams,
        [connectedUserId, connectedUserView, preservedSearchParams]
    );

    const handleConnectedUserSelect = (selectedConnectedUserId?: number) =>
        setSearchParams(
            selectedConnectedUserId !== undefined ? {connectedUserId: String(selectedConnectedUserId)} : {}
        );

    const openNewConnectionDialog = (opener: HTMLElement) => {
        newConnectionOpenerRef.current = opener;

        setNewConnectionDialogOpen(true);
    };

    const handleNewConnectionDialogClose = () => {
        setNewConnectionDialogOpen(false);

        const opener = newConnectionOpenerRef.current;

        const focusedElement = document.activeElement;

        const focusWasLeftBehind =
            !focusedElement || focusedElement === document.body || !!focusedElement.closest('[role="dialog"]');

        if (opener?.isConnected && focusWasLeftBehind) {
            opener.focus();
        }
    };

    const renderConnectionRow = (connection: Connection, nested = false) => (
        <ConnectionRow
            componentDefinitions={componentDefinitions!}
            connectedUserId={connectedUserId}
            connection={connection}
            getOpenChoice={getConnectionOpenChoice}
            key={connection.id}
            nested={nested}
            onOpenChange={handleConnectionOpenChange}
            onOpenWorkflow={openIntegrationWorkflow}
            provisionedIntegrationInstance={
                connection.id !== undefined
                    ? provisionedIntegrationInstancesByConnectionId.get(connection.id)
                    : undefined
            }
            reconnected={connection.id !== undefined && reconnectedConnectionIds.includes(connection.id)}
            remainingTags={connection.id !== undefined ? remainingTagsByConnectionId.get(connection.id) : undefined}
        />
    );

    useEffect(() => {
        if (!dropConnectedUserParam) {
            return;
        }

        const nextSearchParams = new URLSearchParams(searchParams);

        nextSearchParams.delete('connectedUserId');

        setSearchParams(nextSearchParams, {replace: true});
    }, [dropConnectedUserParam, searchParams, setSearchParams]);

    return (
        <LayoutContainer
            header={
                listIsLoading ? (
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

                                    {!connectedUserView && componentDefinitions && (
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

                                    {listConnections && (
                                        <span
                                            aria-label={`${listConnections.length} ${listConnections.length === 1 ? 'connection' : 'connections'}`}
                                            className="text-base font-medium text-content-neutral-secondary tabular-nums"
                                        >
                                            {listConnections.length}
                                        </span>
                                    )}
                                </h1>
                            }
                        />
                    )
                )
            }
            leftSidebarBody={
                <>
                    <ConnectedUserFilterNav
                        environmentId={currentEnvironmentId}
                        onSelect={handleConnectedUserSelect}
                        selectedConnectedUserId={connectedUserId}
                    />

                    <ConnectionsLeftSidebarNav
                        componentDefinitions={componentDefinitions}
                        connections={sidebarConnections}
                        connectionsAreLoading={componentRowsAreLoading}
                        currentComponentName={componentName ?? undefined}
                        currentTagId={tagId ? Number.parseInt(tagId) : undefined}
                        preservedSearchParams={sidebarPreservedSearchParams}
                        tags={sidebarTags}
                        tagsIsLoading={tagsIsLoading}
                    />
                </>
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
                    showSharedOption
                    useCreateConnectionMutation={useCreateConnectionMutation}
                    useGetConnectionTagsQuery={useGetConnectionTagsQuery}
                />
            )}

            <PageLoader
                errors={[
                    connectionsError,
                    tagsError,
                    unfilteredConnectionsError,
                    connectedUserError,
                    connectedUserConnectionsError,
                ]}
                loading={false}
            >
                {listIsLoading ? (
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
                                    onClick={(event) => openNewConnectionDialog(event.currentTarget)}
                                    onFocus={preloadConnectionDialog}
                                    onPointerEnter={preloadConnectionDialog}
                                />
                            )
                        }
                        description="A connection stores the credentials an app needs, like an API key or an OAuth sign-in, so integration workflows can act in that app. Mark a connection as shared and every connected user in the environment can use it."
                        docsLink={{href: EMBEDDED_CONNECTIONS_DOCUMENTATION_URL, label: 'How connections work'}}
                        icon={<Link2Icon />}
                        note={environmentScopeNote}
                        title="Create your first connection"
                    >
                        <JourneySteps aria-label="Getting started" steps={CONNECTION_STEPS} />
                    </EmptyState>
                )}
            </PageLoader>
        </LayoutContainer>
    );
};

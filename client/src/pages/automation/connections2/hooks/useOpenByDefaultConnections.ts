import {useInitialLoadComplete} from '@/shared/hooks/useInitialLoadComplete';
import {Connection} from '@/shared/middleware/automation/configuration';
import {
    ConnectionWorkflowsDocument,
    type ConnectionWorkflowsQuery,
    type ConnectionWorkflowsQueryVariables,
} from '@/shared/middleware/graphql';
import {fetcher} from '@/shared/middleware/graphqlFetcher';
import {ComponentDefinitionBasic} from '@/shared/middleware/platform/configuration';
import {useQueries} from '@tanstack/react-query';
import {useEffect, useState} from 'react';

import {
    buildConnectionGroups,
    getLatestComponentDisplays,
    getRenderedConnectionOrder,
    pickOpenByDefaultConnectionIds,
} from '../utils/connectionGroups';
import {
    type ConnectionSortI,
    type ConnectionStatusFilterType,
    matchesStatusFilter,
    sortConnections,
} from '../utils/connectionStatus';

/**
 * How many broken connections that workflows use start open. Each open row loads its workflows, so a workspace where
 * many broke at once (an expired shared key) would otherwise open a wall of cards and send a request per row. The
 * rest still show their fix line, with Reconnect, and open on a click.
 */
const MAX_OPEN_BY_DEFAULT_COUNT = 3;

/**
 * How long the first list waits for the open rows' workflows. Past it the list shows anyway, and a row whose workflows
 * are still on their way grows when they arrive: a shift is better than a list held back by a slow secondary request.
 */
const MAX_OPEN_ROW_WORKFLOWS_WAIT_MS = 1500;

const NO_CONNECTION_IDS: ReadonlySet<number> = new Set();

// The key and fetcher `useConnectionWorkflowsQuery` uses, so what the page loads here is what an opened row reads.
// No retries: a failing request should end the wait at once, and the opened row's own query retries as usual.
const getConnectionWorkflowsQueryOptions = (connectionId: number) => {
    const variables: ConnectionWorkflowsQueryVariables = {connectionId: String(connectionId)};

    return {
        queryFn: fetcher<ConnectionWorkflowsQuery, ConnectionWorkflowsQueryVariables>(
            ConnectionWorkflowsDocument,
            variables
        ),
        queryKey: ['ConnectionWorkflows', variables],
        retry: false,
        staleTime: 30_000,
    };
};

interface UseOpenByDefaultConnectionsOptionsI {
    componentDefinitions?: ComponentDefinitionBasic[];
    connections?: Connection[];
    groupByApp: boolean;
    listIsLoading: boolean;
    sort: ConnectionSortI;
    statusFilter: ConnectionStatusFilterType;
}

interface UseOpenByDefaultConnectionsResultI {
    /** False until the list and the open rows' workflows have loaded once, or the wait for the workflows ran out. */
    firstListReady: boolean;
    openByDefaultConnectionIds: ReadonlySet<number>;
}

/**
 * Picks the rows that start open: the first few broken connections that workflows use, top to bottom as the first list
 * shows them. The page waits for their workflows before it shows the list, since otherwise each open row grows when its
 * workflows arrive and pushes everything below it down.
 *
 * The choice is made once, when the first list shows. A row reads `openByDefault` only when it mounts, so choosing
 * again on a search, sort or reconnect would change no row, yet would fetch and keep watching workflows that no open
 * row shows.
 */
export const useOpenByDefaultConnections = ({
    componentDefinitions,
    connections,
    groupByApp,
    listIsLoading,
    sort,
    statusFilter,
}: UseOpenByDefaultConnectionsOptionsI): UseOpenByDefaultConnectionsResultI => {
    const [lockedConnectionIds, setLockedConnectionIds] = useState<ReadonlySet<number>>();
    const [workflowsWaitExpired, setWorkflowsWaitExpired] = useState(false);

    // Worked out only until the choice is locked; nothing is searched before the first list shows, so no search here.
    const getCandidateConnectionIds = (): ReadonlySet<number> => {
        if (listIsLoading || !connections) {
            return NO_CONNECTION_IDS;
        }

        const componentDisplays = getLatestComponentDisplays(componentDefinitions ?? []);

        const visibleConnections = sortConnections(
            connections.filter((connection) => matchesStatusFilter(connection, statusFilter)),
            sort
        );

        const renderedConnections = getRenderedConnectionOrder(
            buildConnectionGroups(visibleConnections, []),
            groupByApp,
            (componentName) => componentDisplays.get(componentName)?.title || componentName
        );

        return pickOpenByDefaultConnectionIds(renderedConnections, MAX_OPEN_BY_DEFAULT_COUNT);
    };

    const openByDefaultConnectionIds = lockedConnectionIds ?? getCandidateConnectionIds();

    const openRowWorkflowsQueries = useQueries({
        queries: lockedConnectionIds ? [] : [...openByDefaultConnectionIds].map(getConnectionWorkflowsQueryOptions),
    });

    const openRowWorkflowsLoading =
        !workflowsWaitExpired &&
        openRowWorkflowsQueries.some((openRowWorkflowsQuery) => openRowWorkflowsQuery.isLoading);

    const firstListReady = useInitialLoadComplete(listIsLoading || openRowWorkflowsLoading);

    useEffect(() => {
        if (listIsLoading || firstListReady) {
            return;
        }

        const timeoutId = setTimeout(() => setWorkflowsWaitExpired(true), MAX_OPEN_ROW_WORKFLOWS_WAIT_MS);

        return () => clearTimeout(timeoutId);
    }, [firstListReady, listIsLoading]);

    useEffect(() => {
        if (firstListReady && !lockedConnectionIds) {
            setLockedConnectionIds(openByDefaultConnectionIds);
        }
    }, [firstListReady, lockedConnectionIds, openByDefaultConnectionIds]);

    return {firstListReady, openByDefaultConnectionIds};
};

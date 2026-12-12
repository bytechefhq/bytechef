import {
    type ListSortI,
    type SortDirectionType,
    compareOptionalDates,
    nameCollator,
} from '@/shared/components/list2/listSort';

export interface ServerListEntryI {
    enabled: boolean;
    id: string;
    lastModifiedDate?: Date | string | null;
    name: string;
    toolCount?: number;
}

export type ServerStatusFilterType = 'all' | 'attention' | 'enabled' | 'disabled';

export const SERVER_STATUS_FILTERS: ServerStatusFilterType[] = ['all', 'attention', 'enabled', 'disabled'];

export const SERVER_STATUS_FILTER_LABELS: Record<ServerStatusFilterType, string> = {
    all: 'All',
    attention: 'Needs attention',
    disabled: 'Disabled',
    enabled: 'Enabled',
};

export type ServerSortKeyType = 'modified' | 'name' | 'tools';

export const SERVER_SORT_KEYS: ServerSortKeyType[] = ['name', 'tools', 'modified'];

export const DEFAULT_SERVER_SORT_DIRECTIONS: Record<ServerSortKeyType, SortDirectionType> = {
    modified: 'desc',
    name: 'asc',
    tools: 'desc',
};

export const DEFAULT_SERVER_SORT: ListSortI<ServerSortKeyType> = {direction: 'asc', key: 'name'};

export const getServerSortKeyLabels = (toolsLabel: string): Record<ServerSortKeyType, string> => ({
    modified: 'Modified',
    name: 'Name',
    tools: toolsLabel,
});

export const getServerSortDirectionLabel = (key: ServerSortKeyType, direction: SortDirectionType) => {
    if (key === 'tools') {
        return direction === 'desc' ? 'Most first' : 'Fewest first';
    }

    if (key === 'modified') {
        return direction === 'desc' ? 'Newest first' : 'Oldest first';
    }

    return direction === 'asc' ? 'A to Z' : 'Z to A';
};

export const needsAttention = (server: ServerListEntryI) => server.enabled && server.toolCount === 0;

export const matchesServerStatusFilter = (server: ServerListEntryI, statusFilter: ServerStatusFilterType) => {
    if (statusFilter === 'attention') {
        return needsAttention(server);
    }

    if (statusFilter === 'enabled') {
        return server.enabled;
    }

    if (statusFilter === 'disabled') {
        return !server.enabled;
    }

    return true;
};

export const countServersByStatusFilter = (servers: ServerListEntryI[]): Record<ServerStatusFilterType, number> =>
    Object.fromEntries(
        SERVER_STATUS_FILTERS.map((statusFilter) => [
            statusFilter,
            servers.filter((server) => matchesServerStatusFilter(server, statusFilter)).length,
        ])
    ) as Record<ServerStatusFilterType, number>;

export const matchesServerSearch = (server: ServerListEntryI, searchText: string) => {
    const normalizedSearchText = searchText.trim().toLowerCase();

    return !normalizedSearchText || server.name.toLowerCase().includes(normalizedSearchText);
};

const toDate = (date?: Date | string | null) => (date ? new Date(date) : undefined);

const compareToolCounts = (
    firstCount: number | undefined,
    secondCount: number | undefined,
    direction: SortDirectionType
) => {
    if (firstCount === undefined || secondCount === undefined) {
        return Number(firstCount === undefined) - Number(secondCount === undefined);
    }

    return (direction === 'asc' ? 1 : -1) * (firstCount - secondCount);
};

export const sortServers = <ServerType extends ServerListEntryI>(
    servers: ServerType[],
    sort: ListSortI<ServerSortKeyType>
): ServerType[] =>
    [...servers].sort((firstServer, secondServer) => {
        const nameOrder = nameCollator.compare(firstServer.name, secondServer.name);

        if (sort.key === 'name') {
            return sort.direction === 'asc' ? nameOrder : -nameOrder;
        }

        const keyOrder =
            sort.key === 'tools'
                ? compareToolCounts(firstServer.toolCount, secondServer.toolCount, sort.direction)
                : compareOptionalDates(
                      toDate(firstServer.lastModifiedDate),
                      toDate(secondServer.lastModifiedDate),
                      sort.direction
                  );

        return keyOrder || nameOrder;
    });

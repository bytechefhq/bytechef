import {Connection} from '@/shared/middleware/automation/configuration';

export type ConnectionStatusFilterType = 'all' | 'attention' | 'inUse' | 'unused';

export type ConnectionSortKeyType = 'created' | 'name' | 'status' | 'tags';

export type SortDirectionType = 'asc' | 'desc';

export interface ConnectionSortI {
    direction: SortDirectionType;
    key: ConnectionSortKeyType;
}

export const CONNECTION_STATUS_FILTERS: ConnectionStatusFilterType[] = ['all', 'attention', 'inUse', 'unused'];

export const CONNECTION_SORT_KEYS: ConnectionSortKeyType[] = ['name', 'tags', 'status', 'created'];

/** The direction a column sorts in on its first click: dates newest first, everything else A to Z. */
export const DEFAULT_SORT_DIRECTIONS: Record<ConnectionSortKeyType, SortDirectionType> = {
    created: 'desc',
    name: 'asc',
    status: 'asc',
    tags: 'asc',
};

export const DEFAULT_SORT: ConnectionSortI = {direction: 'asc', key: 'name'};

type ConnectionStatusSourceType = Pick<Connection, 'active' | 'credentialStatus'>;

export interface ConnectionHealthI {
    /** The saved credentials were rejected the last time they were used. */
    credentialsInvalid: boolean;
    /** A deployed or tested workflow uses the connection. */
    inUse: boolean;
}

/**
 * Credentials and usage are two separate facts. A broken connection that a workflow uses needs reconnecting; a broken
 * connection nothing uses is usually better deleted, so both facts are kept instead of folding them into one label.
 */
export function getConnectionHealth(connection: ConnectionStatusSourceType): ConnectionHealthI {
    return {
        credentialsInvalid: connection.credentialStatus === 'INVALID',
        inUse: !!connection.active,
    };
}

/** The filters overlap on purpose: a broken connection also counts as "In use" or "Unused". */
export function matchesStatusFilter(
    connection: ConnectionStatusSourceType,
    statusFilter: ConnectionStatusFilterType
): boolean {
    const {credentialsInvalid, inUse} = getConnectionHealth(connection);

    switch (statusFilter) {
        case 'attention':
            return credentialsInvalid;
        case 'inUse':
            return inUse;
        case 'unused':
            return !inUse;
        default:
            return true;
    }
}

export function countByStatusFilter(
    connections: ConnectionStatusSourceType[]
): Record<ConnectionStatusFilterType, number> {
    return {
        all: connections.length,
        attention: connections.filter((connection) => matchesStatusFilter(connection, 'attention')).length,
        inUse: connections.filter((connection) => matchesStatusFilter(connection, 'inUse')).length,
        unused: connections.filter((connection) => matchesStatusFilter(connection, 'unused')).length,
    };
}

export function matchesSearch(connection: Pick<Connection, 'name'>, searchText: string): boolean {
    const normalizedSearchText = searchText.trim().toLowerCase();

    if (!normalizedSearchText) {
        return true;
    }

    return connection.name.toLowerCase().includes(normalizedSearchText);
}

const nameCollator = new Intl.Collator(undefined, {numeric: true, sensitivity: 'base'});

type SortableConnectionType = Pick<
    Connection,
    'active' | 'componentName' | 'createdDate' | 'credentialStatus' | 'name' | 'tags'
>;

const getFirstTagName = (connection: Pick<Connection, 'tags'>) =>
    (connection.tags ?? []).map((tag) => tag.name).sort((first, second) => nameCollator.compare(first, second))[0];

/**
 * Returns a sorted copy. Only the primary key follows the direction; ties always fall back to the name A to Z, and
 * connections without a date or a tag stay last either way, so reversing a sort never floods the top with blanks.
 */
export function sortConnections<ConnectionType extends SortableConnectionType>(
    connections: ConnectionType[],
    sort: ConnectionSortI
): ConnectionType[] {
    const directionFactor = sort.direction === 'asc' ? 1 : -1;

    const compareNames = (first: ConnectionType, second: ConnectionType) =>
        nameCollator.compare(first.name, second.name);

    const compare = (first: ConnectionType, second: ConnectionType): number => {
        switch (sort.key) {
            case 'created': {
                if (!first.createdDate || !second.createdDate) {
                    return Number(!first.createdDate) - Number(!second.createdDate) || compareNames(first, second);
                }

                return (
                    directionFactor * (first.createdDate.getTime() - second.createdDate.getTime()) ||
                    compareNames(first, second)
                );
            }
            case 'status': {
                const statusRank = (connection: ConnectionType) => (getConnectionHealth(connection).inUse ? 0 : 1);

                return directionFactor * (statusRank(first) - statusRank(second)) || compareNames(first, second);
            }
            case 'tags': {
                const firstTagName = getFirstTagName(first);
                const secondTagName = getFirstTagName(second);

                if (!firstTagName || !secondTagName) {
                    return Number(!firstTagName) - Number(!secondTagName) || compareNames(first, second);
                }

                return (
                    directionFactor * nameCollator.compare(firstTagName, secondTagName) || compareNames(first, second)
                );
            }
            default:
                return directionFactor * compareNames(first, second);
        }
    };

    return [...connections].sort(compare);
}

/** Clicking the sorted column reverses it; clicking another column starts that column in its natural direction. */
export function getNextSort(currentSort: ConnectionSortI, key: ConnectionSortKeyType): ConnectionSortI {
    if (currentSort.key === key) {
        return {direction: currentSort.direction === 'asc' ? 'desc' : 'asc', key};
    }

    return {direction: DEFAULT_SORT_DIRECTIONS[key], key};
}

export interface ConnectionAppGroupI<ConnectionType> {
    componentName: string;
    componentTitle: string;
    connections: ConnectionType[];
}

/**
 * Groups connections by app, apps A to Z by title. Each group keeps the incoming order, so the column sort still
 * applies inside every app.
 */
export function groupByComponent<ConnectionType extends Pick<Connection, 'componentName'>>(
    connections: ConnectionType[],
    getComponentTitle: (componentName: string) => string
): ConnectionAppGroupI<ConnectionType>[] {
    const groups = new Map<string, ConnectionAppGroupI<ConnectionType>>();

    for (const connection of connections) {
        const group = groups.get(connection.componentName);

        if (group) {
            group.connections.push(connection);
        } else {
            groups.set(connection.componentName, {
                componentName: connection.componentName,
                componentTitle: getComponentTitle(connection.componentName),
                connections: [connection],
            });
        }
    }

    return [...groups.values()].sort(
        (first, second) =>
            nameCollator.compare(first.componentTitle, second.componentTitle) ||
            first.componentName.localeCompare(second.componentName)
    );
}

export function parseStatusFilter(value: string | null): ConnectionStatusFilterType {
    return CONNECTION_STATUS_FILTERS.includes(value as ConnectionStatusFilterType)
        ? (value as ConnectionStatusFilterType)
        : 'all';
}

/**
 * The URL leaves out a default key, so a missing or unknown key means the default key, and the direction still counts:
 * `?dir=desc` alone is Name, Z to A.
 */
export function parseSort(key: string | null, direction: string | null): ConnectionSortI {
    const sortKey = CONNECTION_SORT_KEYS.includes(key as ConnectionSortKeyType)
        ? (key as ConnectionSortKeyType)
        : DEFAULT_SORT.key;

    return {
        direction: direction === 'asc' || direction === 'desc' ? direction : DEFAULT_SORT_DIRECTIONS[sortKey],
        key: sortKey,
    };
}

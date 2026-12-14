import {
    type ListSortI,
    type SortDirectionType,
    compareOptionalDates,
    nameCollator,
} from '@/shared/components/list2/listSort';
import {RegisteredClientsQuery} from '@/shared/middleware/graphql';

export type RegisteredClientType = NonNullable<NonNullable<RegisteredClientsQuery['registeredClients']>[number]>;

export type RegisteredClientSortKeyType = 'grants' | 'issued' | 'name';

export type RegisteredClientColumnIdType = 'clientId' | 'expand' | 'grants' | 'issued' | 'menu' | 'name' | 'scopes';

export interface RegisteredClientListItemI {
    clientId: string;
    grantCount: number;
    id: string;
    issuedDate?: Date;
    name: string;
    registeredClient: RegisteredClientType;
    scopes: string[];
}

export const REGISTERED_CLIENT_SORT_KEYS: RegisteredClientSortKeyType[] = ['name', 'issued', 'grants'];

export const DEFAULT_REGISTERED_CLIENT_SORT: ListSortI<RegisteredClientSortKeyType> = {direction: 'asc', key: 'name'};

export const DEFAULT_REGISTERED_CLIENT_SORT_DIRECTIONS: Record<RegisteredClientSortKeyType, SortDirectionType> = {
    grants: 'desc',
    issued: 'desc',
    name: 'asc',
};

export const REGISTERED_CLIENT_SORT_KEY_LABELS: Record<RegisteredClientSortKeyType, string> = {
    grants: 'Users',
    issued: 'Issued',
    name: 'Name',
};

export const getRegisteredClientSortDirectionLabel = (
    key: RegisteredClientSortKeyType,
    direction: SortDirectionType
) => {
    if (key === 'grants') {
        return direction === 'desc' ? 'Most first' : 'Fewest first';
    }

    if (key === 'issued') {
        return direction === 'desc' ? 'Newest first' : 'Oldest first';
    }

    return direction === 'asc' ? 'A to Z' : 'Z to A';
};

export const formatUserCount = (userCount: number) => `${userCount} ${userCount === 1 ? 'user' : 'users'}`;

export const matchesRegisteredClientSearch = (item: RegisteredClientListItemI, normalizedSearchText: string) =>
    [item.name, item.clientId, ...item.scopes].some((value) => value.toLowerCase().includes(normalizedSearchText));

export const compareRegisteredClients = (
    firstItem: RegisteredClientListItemI,
    secondItem: RegisteredClientListItemI,
    sort: ListSortI<RegisteredClientSortKeyType>
) => {
    const nameOrder = nameCollator.compare(firstItem.name, secondItem.name);

    if (sort.key === 'name') {
        return sort.direction === 'asc' ? nameOrder : -nameOrder;
    }

    const keyOrder =
        sort.key === 'grants'
            ? (sort.direction === 'asc' ? 1 : -1) * (firstItem.grantCount - secondItem.grantCount)
            : compareOptionalDates(firstItem.issuedDate, secondItem.issuedDate, sort.direction);

    return keyOrder || nameOrder;
};

export const REGISTERED_CLIENT_ROW_GRID_CLASS_NAME = [
    'grid grid-cols-[1.5rem_minmax(0,1fr)_auto_2.25rem] items-center gap-x-3 gap-y-1 px-3',
    '[grid-template-areas:"expand_name_name_menu"_"._clientId_issued_."_"._scopes_grants_."]',
    '@4xl/list2:grid-cols-[1.5rem_minmax(0,1fr)_12rem_10rem_7rem_6rem_2.25rem] @4xl/list2:[grid-template-areas:"expand_name_clientId_scopes_issued_grants_menu"]',
].join(' ');

export const REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES: Record<RegisteredClientColumnIdType, string> = {
    clientId: '[grid-area:clientId] min-w-0',
    expand: '[grid-area:expand]',
    grants: '[grid-area:grants] flex items-center justify-self-end @4xl/list2:justify-self-start',
    issued: '[grid-area:issued] flex items-center justify-self-end @4xl/list2:justify-self-start',
    menu: '[grid-area:menu]',
    name: '[grid-area:name] flex min-w-0 items-center',
    scopes: '[grid-area:scopes] min-w-0',
};

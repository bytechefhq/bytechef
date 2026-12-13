import {toOptionalDate} from '@/shared/components/api-keys2/utils/keyList';
import {
    type ListSortI,
    type SortDirectionType,
    compareOptionalDates,
    nameCollator,
} from '@/shared/components/list2/listSort';
import {IdentityProviderType} from '@/shared/middleware/graphql';

export type IdentityProviderSortKeyType = 'modified' | 'name' | 'type';

export type IdentityProviderProtocolFilterType = 'all' | 'oidc' | 'saml';

export const IDENTITY_PROVIDER_SORT_KEYS: IdentityProviderSortKeyType[] = ['name', 'type', 'modified'];

export const IDENTITY_PROVIDER_SORT_KEY_LABELS: Record<IdentityProviderSortKeyType, string> = {
    modified: 'Modified',
    name: 'Name',
    type: 'Type',
};

export const DEFAULT_IDENTITY_PROVIDER_SORT_DIRECTIONS: Record<IdentityProviderSortKeyType, SortDirectionType> = {
    modified: 'desc',
    name: 'asc',
    type: 'asc',
};

export const DEFAULT_IDENTITY_PROVIDER_SORT: ListSortI<IdentityProviderSortKeyType> = {direction: 'asc', key: 'name'};

export const IDENTITY_PROVIDER_PROTOCOL_FILTERS: IdentityProviderProtocolFilterType[] = ['all', 'oidc', 'saml'];

export const IDENTITY_PROVIDER_PROTOCOL_FILTER_LABELS: Record<IdentityProviderProtocolFilterType, string> = {
    all: 'All types',
    oidc: 'OIDC',
    saml: 'SAML',
};

export const getIdentityProviderSortDirectionLabel = (
    key: IdentityProviderSortKeyType,
    direction: SortDirectionType
) => {
    if (key === 'modified') {
        return direction === 'desc' ? 'Newest first' : 'Oldest first';
    }

    return direction === 'asc' ? 'A to Z' : 'Z to A';
};

export const getIdentityProviderUri = (identityProvider: IdentityProviderType) =>
    (identityProvider.type === 'SAML' ? identityProvider.metadataUri : identityProvider.issuerUri) ?? '';

export const matchesIdentityProviderProtocolFilter = (
    identityProvider: IdentityProviderType,
    protocolFilter: IdentityProviderProtocolFilterType
) => protocolFilter === 'all' || identityProvider.type.toLowerCase() === protocolFilter;

export const matchesIdentityProviderSearch = (identityProvider: IdentityProviderType, normalizedSearchText: string) =>
    [
        identityProvider.name,
        identityProvider.type,
        getIdentityProviderUri(identityProvider),
        ...identityProvider.domains,
    ].some((value) => value.toLowerCase().includes(normalizedSearchText));

export const compareIdentityProviders = (
    firstIdentityProvider: IdentityProviderType,
    secondIdentityProvider: IdentityProviderType,
    sort: ListSortI<IdentityProviderSortKeyType>
) => {
    const nameOrder = nameCollator.compare(firstIdentityProvider.name, secondIdentityProvider.name);

    if (sort.key === 'modified') {
        return (
            compareOptionalDates(
                toOptionalDate(firstIdentityProvider.lastModifiedDate),
                toOptionalDate(secondIdentityProvider.lastModifiedDate),
                sort.direction
            ) || nameOrder
        );
    }

    const keyOrder =
        sort.key === 'type'
            ? nameCollator.compare(firstIdentityProvider.type, secondIdentityProvider.type) || nameOrder
            : nameOrder;

    return sort.direction === 'asc' ? keyOrder : -keyOrder;
};

export const IDENTITY_PROVIDER_ROW_GRID_CLASS_NAME = [
    'grid grid-cols-[minmax(0,1fr)_auto_2.25rem] items-center gap-x-3 gap-y-1 px-3',
    '[grid-template-areas:"name_status_menu"_"uri_modified_."_"domains_type_."]',
    '@4xl/list2:grid-cols-[minmax(0,1fr)_4.5rem_minmax(0,1fr)_minmax(0,12rem)_9rem_7rem_2.25rem] @4xl/list2:[grid-template-areas:"name_type_uri_domains_status_modified_menu"]',
].join(' ');

export const IDENTITY_PROVIDER_ROW_AREA_CLASS_NAMES = {
    domains: '[grid-area:domains] flex min-w-0 flex-wrap gap-1',
    menu: '[grid-area:menu]',
    modified: '[grid-area:modified] flex items-center justify-self-end @4xl/list2:justify-self-start',
    name: '[grid-area:name] flex min-w-0 items-center',
    status: '[grid-area:status] flex items-center gap-1 justify-self-end @4xl/list2:justify-self-start',
    type: '[grid-area:type] flex items-center justify-self-end @4xl/list2:justify-self-start',
    uri: '[grid-area:uri] min-w-0',
};

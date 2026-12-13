import {toOptionalDate} from '@/shared/components/api-keys2/utils/keyList';
import {
    type ListSortI,
    type SortDirectionType,
    compareOptionalDates,
    nameCollator,
} from '@/shared/components/list2/listSort';
import {ApiConnector} from '@/shared/middleware/graphql';

export type ApiConnectorSortKeyType = 'endpoints' | 'modified' | 'name';

export type ApiConnectorEnabledFilterType = 'all' | 'disabled' | 'enabled';

export const API_CONNECTOR_SORT_KEYS: ApiConnectorSortKeyType[] = ['name', 'endpoints', 'modified'];

export const API_CONNECTOR_SORT_KEY_LABELS: Record<ApiConnectorSortKeyType, string> = {
    endpoints: 'Endpoints',
    modified: 'Modified',
    name: 'Name',
};

export const DEFAULT_API_CONNECTOR_SORT_DIRECTIONS: Record<ApiConnectorSortKeyType, SortDirectionType> = {
    endpoints: 'desc',
    modified: 'desc',
    name: 'asc',
};

export const DEFAULT_API_CONNECTOR_SORT: ListSortI<ApiConnectorSortKeyType> = {direction: 'asc', key: 'name'};

export const API_CONNECTOR_ENABLED_FILTERS: ApiConnectorEnabledFilterType[] = ['all', 'enabled', 'disabled'];

export const API_CONNECTOR_ENABLED_FILTER_LABELS: Record<ApiConnectorEnabledFilterType, string> = {
    all: 'All',
    disabled: 'Disabled',
    enabled: 'Enabled',
};

export const getApiConnectorSortDirectionLabel = (key: ApiConnectorSortKeyType, direction: SortDirectionType) => {
    switch (key) {
        case 'endpoints':
            return direction === 'desc' ? 'Most first' : 'Fewest first';
        case 'modified':
            return direction === 'desc' ? 'Newest first' : 'Oldest first';
        default:
            return direction === 'asc' ? 'A to Z' : 'Z to A';
    }
};

export const getApiConnectorTitle = (apiConnector: ApiConnector) => apiConnector.title || apiConnector.name;

export const getApiConnectorEndpointCount = (apiConnector: ApiConnector) => apiConnector.endpoints?.length ?? 0;

export const formatEndpointCount = (endpointCount: number) =>
    `${endpointCount} ${endpointCount === 1 ? 'endpoint' : 'endpoints'}`;

export const matchesApiConnectorEnabledFilter = (
    apiConnector: ApiConnector,
    enabledFilter: ApiConnectorEnabledFilterType
) => enabledFilter === 'all' || (enabledFilter === 'enabled') === !!apiConnector.enabled;

export const matchesApiConnectorSearch = (apiConnector: ApiConnector, normalizedSearchText: string) =>
    [
        apiConnector.title,
        apiConnector.name,
        apiConnector.description,
        ...(apiConnector.endpoints ?? []).map((endpoint) => endpoint.path),
    ].some((value) => value?.toLowerCase().includes(normalizedSearchText));

export const compareApiConnectors = (
    firstApiConnector: ApiConnector,
    secondApiConnector: ApiConnector,
    sort: ListSortI<ApiConnectorSortKeyType>
) => {
    const titleOrder = nameCollator.compare(
        getApiConnectorTitle(firstApiConnector),
        getApiConnectorTitle(secondApiConnector)
    );

    if (sort.key === 'name') {
        return sort.direction === 'asc' ? titleOrder : -titleOrder;
    }

    if (sort.key === 'endpoints') {
        const endpointOrder =
            getApiConnectorEndpointCount(firstApiConnector) - getApiConnectorEndpointCount(secondApiConnector);

        return (sort.direction === 'asc' ? endpointOrder : -endpointOrder) || titleOrder;
    }

    return (
        compareOptionalDates(
            toOptionalDate(firstApiConnector.lastModifiedDate),
            toOptionalDate(secondApiConnector.lastModifiedDate),
            sort.direction
        ) || titleOrder
    );
};

export const API_CONNECTOR_ROW_GRID_CLASS_NAME = [
    'grid grid-cols-[1.5rem_minmax(0,1fr)_auto_2.25rem] items-center gap-x-3 gap-y-1 px-3',
    '[grid-template-areas:"expand_name_enabled_menu"_"._endpoints_modified_."]',
    '@4xl/list2:grid-cols-[1.5rem_minmax(0,1fr)_8rem_4.5rem_7rem_2.25rem] @4xl/list2:[grid-template-areas:"expand_name_endpoints_enabled_modified_menu"]',
].join(' ');

export const API_CONNECTOR_ROW_AREA_CLASS_NAMES = {
    enabled: '[grid-area:enabled] flex items-center justify-self-end @4xl/list2:justify-self-start',
    endpoints: '[grid-area:endpoints] flex min-w-0 items-center',
    expand: '[grid-area:expand]',
    menu: '[grid-area:menu]',
    modified: '[grid-area:modified] flex items-center justify-self-end @4xl/list2:justify-self-start',
    name: '[grid-area:name] flex min-w-0 flex-col items-start',
};

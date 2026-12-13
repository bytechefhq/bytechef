import {
    type ListSortI,
    type SortDirectionType,
    compareOptionalDates,
    nameCollator,
} from '@/shared/components/list2/listSort';
import {CustomComponent} from '@/shared/middleware/graphql';

export const CUSTOM_COMPONENT_ROW_GRID_CLASS_NAME = [
    'grid grid-cols-[1.5rem_auto_minmax(0,1fr)_auto_2.25rem] items-center gap-x-3 gap-y-1 px-3',
    '[grid-template-areas:"expand_name_name_enabled_menu"_"._language_status_date_."]',
    '@4xl/list2:grid-cols-[1.5rem_minmax(0,1fr)_7rem_10rem_4.5rem_7rem_2.25rem] @4xl/list2:[grid-template-areas:"expand_name_language_status_enabled_date_menu"]',
].join(' ');

export const CUSTOM_COMPONENT_ROW_AREA_CLASS_NAMES = {
    date: '[grid-area:date] flex items-center justify-self-end @4xl/list2:justify-self-start',
    enabled: '[grid-area:enabled] flex items-center justify-self-end @4xl/list2:justify-self-start',
    expand: '[grid-area:expand]',
    language: '[grid-area:language] flex items-center',
    menu: '[grid-area:menu]',
    name: '[grid-area:name] min-w-0',
    status: '[grid-area:status] flex min-w-0 items-center',
};

export type CustomComponentSortKeyType = 'modified' | 'name';

export type CustomComponentStatusFilterType = 'all' | 'disabled' | 'enabled';

export const CUSTOM_COMPONENT_SORT_KEYS: CustomComponentSortKeyType[] = ['name', 'modified'];

export const CUSTOM_COMPONENT_SORT_KEY_LABELS: Record<CustomComponentSortKeyType, string> = {
    modified: 'Modified',
    name: 'Name',
};

export const DEFAULT_CUSTOM_COMPONENT_SORT_DIRECTIONS: Record<CustomComponentSortKeyType, SortDirectionType> = {
    modified: 'desc',
    name: 'asc',
};

export const DEFAULT_CUSTOM_COMPONENT_SORT: ListSortI<CustomComponentSortKeyType> = {direction: 'asc', key: 'name'};

export const CUSTOM_COMPONENT_STATUS_FILTERS: CustomComponentStatusFilterType[] = ['all', 'enabled', 'disabled'];

export const CUSTOM_COMPONENT_STATUS_FILTER_LABELS: Record<CustomComponentStatusFilterType, string> = {
    all: 'All',
    disabled: 'Disabled',
    enabled: 'Enabled',
};

export const getCustomComponentSortDirectionLabel = (key: CustomComponentSortKeyType, direction: SortDirectionType) => {
    if (key === 'modified') {
        return direction === 'desc' ? 'Newest first' : 'Oldest first';
    }

    return direction === 'asc' ? 'A to Z' : 'Z to A';
};

export const getCustomComponentTitle = (customComponent: CustomComponent) =>
    customComponent.title || customComponent.name;

export const matchesCustomComponentStatusFilter = (
    customComponent: CustomComponent,
    statusFilter: CustomComponentStatusFilterType
) => {
    if (statusFilter === 'enabled') {
        return !!customComponent.enabled;
    }

    if (statusFilter === 'disabled') {
        return !customComponent.enabled;
    }

    return true;
};

export const matchesCustomComponentSearch = (customComponent: CustomComponent, normalizedSearchText: string) =>
    [customComponent.title, customComponent.name, customComponent.description].some((value) =>
        value?.toLowerCase().includes(normalizedSearchText)
    );

const toOptionalDate = (date?: string | Date | null) => (date ? new Date(date) : undefined);

export const compareCustomComponents = (
    firstCustomComponent: CustomComponent,
    secondCustomComponent: CustomComponent,
    sort: ListSortI<CustomComponentSortKeyType>
) => {
    const nameOrder = nameCollator.compare(
        getCustomComponentTitle(firstCustomComponent),
        getCustomComponentTitle(secondCustomComponent)
    );

    if (sort.key === 'name') {
        return sort.direction === 'asc' ? nameOrder : -nameOrder;
    }

    return (
        compareOptionalDates(
            toOptionalDate(firstCustomComponent.lastModifiedDate),
            toOptionalDate(secondCustomComponent.lastModifiedDate),
            sort.direction
        ) || nameOrder
    );
};

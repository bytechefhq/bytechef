import {
    type ListSortI,
    type SortDirectionType,
    compareOptionalDates,
    nameCollator,
} from '@/shared/components/list2/listSort';

export type KeySortKeyType = 'created' | 'lastUsed' | 'name';

export interface KeyListItemI {
    createdBy?: string;
    createdDate?: Date;
    id: string;
    keyValue: string;
    lastUsedDate?: Date;
    name: string;
}

export const KEY_SORT_KEYS: KeySortKeyType[] = ['name', 'created', 'lastUsed'];

export const isKeySortKey = (value: string): value is KeySortKeyType =>
    KEY_SORT_KEYS.some((sortKey) => sortKey === value);

export const DEFAULT_KEY_SORT: ListSortI<KeySortKeyType> = {direction: 'asc', key: 'name'};

export const DEFAULT_KEY_SORT_DIRECTIONS: Record<KeySortKeyType, SortDirectionType> = {
    created: 'desc',
    lastUsed: 'desc',
    name: 'asc',
};

export const KEY_SORT_KEY_LABELS: Record<KeySortKeyType, string> = {
    created: 'Created',
    lastUsed: 'Last used',
    name: 'Name',
};

export const getKeySortDirectionLabel = (key: KeySortKeyType, direction: SortDirectionType) => {
    if (key === 'name') {
        return direction === 'asc' ? 'A to Z' : 'Z to A';
    }

    return direction === 'desc' ? 'Newest first' : 'Oldest first';
};

export const matchesKeySearch = (item: KeyListItemI, normalizedSearchText: string) =>
    [item.name, item.keyValue, item.createdBy].some((value) => value?.toLowerCase().includes(normalizedSearchText));

export const compareKeyItems = (firstItem: KeyListItemI, secondItem: KeyListItemI, sort: ListSortI<KeySortKeyType>) => {
    const nameOrder = nameCollator.compare(firstItem.name, secondItem.name);

    if (sort.key === 'name') {
        return sort.direction === 'asc' ? nameOrder : -nameOrder;
    }

    const dateOrder =
        sort.key === 'created'
            ? compareOptionalDates(firstItem.createdDate, secondItem.createdDate, sort.direction)
            : compareOptionalDates(firstItem.lastUsedDate, secondItem.lastUsedDate, sort.direction);

    return dateOrder || nameOrder;
};

export const toOptionalDate = (value: unknown): Date | undefined => {
    if (value == null || value === '') {
        return undefined;
    }

    const date = value instanceof Date ? value : new Date(value as number | string);

    return Number.isNaN(date.getTime()) || date.getTime() <= 0 ? undefined : date;
};

export const KEY_ROW_GRID_CLASS_NAME = [
    'grid grid-cols-[minmax(0,1fr)_auto_2.25rem] items-center gap-x-3 gap-y-1 px-3',
    '[grid-template-areas:"name_name_menu"_"key_lastUsed_."_"createdBy_created_."]',
    '@4xl/list2:grid-cols-[minmax(0,1fr)_10rem_7rem_7rem_minmax(0,12rem)_2.25rem] @4xl/list2:[grid-template-areas:"name_key_created_lastUsed_createdBy_menu"]',
].join(' ');

export const KEY_ROW_AREA_CLASS_NAMES = {
    created: '[grid-area:created] flex items-center justify-self-end @4xl/list2:justify-self-start',
    createdBy: '[grid-area:createdBy] min-w-0',
    key: '[grid-area:key] flex min-w-0 items-center',
    lastUsed: '[grid-area:lastUsed] flex items-center justify-self-end @4xl/list2:justify-self-start',
    menu: '[grid-area:menu]',
    name: '[grid-area:name] flex min-w-0 items-center',
};

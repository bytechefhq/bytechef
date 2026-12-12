export type SortDirectionType = 'asc' | 'desc';

export interface ListSortI<KeyType extends string> {
    direction: SortDirectionType;
    key: KeyType;
}

export const nameCollator = new Intl.Collator(undefined, {numeric: true, sensitivity: 'base'});

/** Clicking the sorted column reverses it; clicking another column starts that column in its natural direction. */
export function getNextSort<KeyType extends string>(
    currentSort: ListSortI<KeyType>,
    key: KeyType,
    defaultDirections: Record<KeyType, SortDirectionType>
): ListSortI<KeyType> {
    if (currentSort.key === key) {
        return {direction: currentSort.direction === 'asc' ? 'desc' : 'asc', key};
    }

    return {direction: defaultDirections[key], key};
}

/**
 * The URL leaves out a default key, so a missing or unknown key means the default key, and the direction still counts:
 * `?dir=desc` alone is the default key, reversed.
 */
export function parseSort<KeyType extends string>(
    key: string | null,
    direction: string | null,
    keys: KeyType[],
    defaultSort: ListSortI<KeyType>,
    defaultDirections: Record<KeyType, SortDirectionType>
): ListSortI<KeyType> {
    const sortKey = keys.includes(key as KeyType) ? (key as KeyType) : defaultSort.key;

    return {
        direction: direction === 'asc' || direction === 'desc' ? direction : defaultDirections[sortKey],
        key: sortKey,
    };
}

export function parseListFilter<FilterType extends string>(
    value: string | null,
    filters: FilterType[],
    fallback: FilterType
): FilterType {
    return filters.includes(value as FilterType) ? (value as FilterType) : fallback;
}

/** Compares two optional dates so that a missing date stays last in either direction; ties return 0. */
export function compareOptionalDates(
    firstDate: Date | undefined,
    secondDate: Date | undefined,
    direction: SortDirectionType
): number {
    if (!firstDate || !secondDate) {
        return Number(!firstDate) - Number(!secondDate);
    }

    return (direction === 'asc' ? 1 : -1) * (firstDate.getTime() - secondDate.getTime());
}

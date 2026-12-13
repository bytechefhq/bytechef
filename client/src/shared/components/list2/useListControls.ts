import {useMemo, useRef, useState} from 'react';

import {type ListSortI, type SortDirectionType, getNextSort, parseSort} from './listSort';
import {runListViewTransition} from './listViewTransition';
import {useListSearchParams} from './useListSearchParams';
import {useSlashToSearch} from './useSlashToSearch';

export interface ListControlsOptionsI<ItemType, SortKeyType extends string> {
    compareItems: (firstItem: ItemType, secondItem: ItemType, sort: ListSortI<SortKeyType>) => number;
    defaultSort: ListSortI<SortKeyType>;
    defaultSortDirections: Record<SortKeyType, SortDirectionType>;
    items: ItemType[];
    matchesSearch: (item: ItemType, normalizedSearchText: string) => boolean;
    sortKeys: SortKeyType[];
}

export const useListControls = <ItemType, SortKeyType extends string>({
    compareItems,
    defaultSort,
    defaultSortDirections,
    items,
    matchesSearch,
    sortKeys,
}: ListControlsOptionsI<ItemType, SortKeyType>) => {
    const [listSearchText, setListSearchText] = useState('');
    const [searchText, setSearchText] = useState('');

    const searchInputRef = useRef<HTMLInputElement>(null);

    const {searchParams, updateListSearchParams} = useListSearchParams(items.length);

    const sortKeyParam = searchParams.get('sort');
    const sortDirectionParam = searchParams.get('dir');

    const sort = useMemo(
        () => parseSort<SortKeyType>(sortKeyParam, sortDirectionParam, sortKeys, defaultSort, defaultSortDirections),
        [defaultSort, defaultSortDirections, sortDirectionParam, sortKeyParam, sortKeys]
    );

    const visibleItems = useMemo(() => {
        const normalizedSearchText = listSearchText.trim().toLowerCase();

        const searchedItems = normalizedSearchText
            ? items.filter((item) => matchesSearch(item, normalizedSearchText))
            : [...items];

        return searchedItems.sort((firstItem, secondItem) => compareItems(firstItem, secondItem, sort));
    }, [compareItems, items, listSearchText, matchesSearch, sort]);

    const handleSortChange = (nextSort: ListSortI<SortKeyType>) =>
        updateListSearchParams({
            dir: nextSort.direction === defaultSortDirections[nextSort.key] ? undefined : nextSort.direction,
            sort: nextSort.key === defaultSort.key ? undefined : nextSort.key,
        });

    const handleColumnSortClick = (key: SortKeyType) => handleSortChange(getNextSort(sort, key, defaultSortDirections));

    const handleSearchTextChange = (nextSearchText: string) => {
        setSearchText(nextSearchText);

        runListViewTransition(() => setListSearchText(nextSearchText), items.length);
    };

    useSlashToSearch(searchInputRef);

    return {
        handleColumnSortClick,
        handleSearchTextChange,
        handleSortChange,
        listSearchText,
        searchInputRef,
        searchText,
        sort,
        visibleItems,
    };
};

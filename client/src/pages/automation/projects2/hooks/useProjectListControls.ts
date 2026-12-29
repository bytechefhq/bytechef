import {type ListToolbarProps} from '@/shared/components/list2/ListToolbar';
import {type ListSortI, getNextSort, parseListFilter, parseSort} from '@/shared/components/list2/listSort';
import {runListViewTransition} from '@/shared/components/list2/listViewTransition';
import {useListSearchParams} from '@/shared/components/list2/useListSearchParams';
import {useSlashToSearch} from '@/shared/components/list2/useSlashToSearch';
import {useMemo, useRef, useState} from 'react';
import {useSearchParams} from 'react-router-dom';

import {
    DEFAULT_PROJECT_SORT,
    DEFAULT_PROJECT_SORT_DIRECTIONS,
    PROJECT_SORT_KEYS,
    PROJECT_SORT_KEY_LABELS,
    type ProjectSortKeyType,
    getProjectSortDirectionLabel,
} from '../utils/projectStatus';

interface UseProjectListControlsPropsI<StatusFilterType extends string> {
    allStatusFilter: StatusFilterType;
    maxRowCount: number;
    statusFilters: StatusFilterType[];
}

type ProjectListToolbarPropsType<StatusFilterType extends string> = Omit<
    ListToolbarProps<StatusFilterType, ProjectSortKeyType>,
    'attentionFilter' | 'counts' | 'filterLabels' | 'filters' | 'searchLabel' | 'searchPlaceholder'
>;

export function useProjectListControls<StatusFilterType extends string>({
    allStatusFilter,
    maxRowCount,
    statusFilters,
}: UseProjectListControlsPropsI<StatusFilterType>) {
    const [listSearchText, setListSearchText] = useState('');
    const [searchText, setSearchText] = useState('');

    const searchInputRef = useRef<HTMLInputElement>(null);

    const [searchParams] = useSearchParams();

    const {updateListSearchParams} = useListSearchParams(maxRowCount);

    useSlashToSearch(searchInputRef);

    const statusFilter = parseListFilter<StatusFilterType>(searchParams.get('status'), statusFilters, allStatusFilter);
    const sortKeyParam = searchParams.get('sort');
    const sortDirectionParam = searchParams.get('dir');
    const groupByCategory = searchParams.get('group') === 'category';

    const sort = useMemo(
        () =>
            parseSort<ProjectSortKeyType>(
                sortKeyParam,
                sortDirectionParam,
                PROJECT_SORT_KEYS,
                DEFAULT_PROJECT_SORT,
                DEFAULT_PROJECT_SORT_DIRECTIONS
            ),
        [sortDirectionParam, sortKeyParam]
    );

    const handleStatusFilterChange = (nextStatusFilter: StatusFilterType) =>
        updateListSearchParams({status: nextStatusFilter === allStatusFilter ? undefined : nextStatusFilter});

    const handleSortChange = (nextSort: ListSortI<ProjectSortKeyType>) =>
        updateListSearchParams({
            dir: nextSort.direction === DEFAULT_PROJECT_SORT_DIRECTIONS[nextSort.key] ? undefined : nextSort.direction,
            sort: nextSort.key === DEFAULT_PROJECT_SORT.key ? undefined : nextSort.key,
        });

    const handleColumnSortClick = (key: ProjectSortKeyType) =>
        handleSortChange(getNextSort(sort, key, DEFAULT_PROJECT_SORT_DIRECTIONS));

    const handleGroupByCategoryChange = (nextGroupByCategory: boolean) =>
        updateListSearchParams({group: nextGroupByCategory ? 'category' : undefined});

    const handleSearchTextChange = (nextSearchText: string) => {
        setSearchText(nextSearchText);

        runListViewTransition(() => setListSearchText(nextSearchText), maxRowCount);
    };

    const handleClearSearch = () => {
        setSearchText('');
        setListSearchText('');
    };

    const handleClearListFilters = () => {
        handleClearSearch();

        handleStatusFilterChange(allStatusFilter);
    };

    const toolbarProps: ProjectListToolbarPropsType<StatusFilterType> = {
        defaultSortDirections: DEFAULT_PROJECT_SORT_DIRECTIONS,
        groupLabel: 'Group by category',
        grouped: groupByCategory,
        onFilterChange: handleStatusFilterChange,
        onGroupedChange: handleGroupByCategoryChange,
        onSearchTextChange: handleSearchTextChange,
        onSortChange: handleSortChange,
        searchInputRef,
        searchText,
        sort,
        sortDirectionLabel: getProjectSortDirectionLabel,
        sortKeyLabels: PROJECT_SORT_KEY_LABELS,
        sortKeys: PROJECT_SORT_KEYS,
        statusFilter,
    };

    return {
        groupByCategory,
        handleClearListFilters,
        handleClearSearch,
        handleColumnSortClick,
        listSearchText,
        sort,
        statusFilter,
        toolbarProps,
        updateListSearchParams,
    };
}

import ListToolbar from '@/shared/components/list2/ListToolbar';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {type Ref} from 'react';

import {
    DEFAULT_KEY_SORT_DIRECTIONS,
    KEY_SORT_KEYS,
    KEY_SORT_KEY_LABELS,
    type KeySortKeyType,
    getKeySortDirectionLabel,
} from '../utils/keyList';

interface KeyListToolbarProps {
    itemCount: number;
    onSearchTextChange: (searchText: string) => void;
    onSortChange: (sort: ListSortI<KeySortKeyType>) => void;
    searchInputRef: Ref<HTMLInputElement>;
    searchLabel: string;
    searchText: string;
    sort: ListSortI<KeySortKeyType>;
}

const KeyListToolbar = ({
    itemCount,
    onSearchTextChange,
    onSortChange,
    searchInputRef,
    searchLabel,
    searchText,
    sort,
}: KeyListToolbarProps) => (
    <ListToolbar
        counts={{all: itemCount}}
        defaultSortDirections={DEFAULT_KEY_SORT_DIRECTIONS}
        filterLabels={{all: 'All'}}
        filters={['all']}
        onFilterChange={() => undefined}
        onSearchTextChange={onSearchTextChange}
        onSortChange={onSortChange}
        searchInputRef={searchInputRef}
        searchLabel={searchLabel}
        searchPlaceholder={searchLabel}
        searchText={searchText}
        sort={sort}
        sortDirectionLabel={getKeySortDirectionLabel}
        sortKeyLabels={KEY_SORT_KEY_LABELS}
        sortKeys={KEY_SORT_KEYS}
        statusFilter="all"
    />
);

export default KeyListToolbar;

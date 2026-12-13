import {useListControls} from '@/shared/components/list2/useListControls';

import {
    DEFAULT_KEY_SORT,
    DEFAULT_KEY_SORT_DIRECTIONS,
    KEY_SORT_KEYS,
    type KeyListItemI,
    type KeySortKeyType,
    compareKeyItems,
    matchesKeySearch,
} from '../utils/keyList';

const useKeyListControls = <ItemType extends KeyListItemI>(items: ItemType[]) =>
    useListControls<ItemType, KeySortKeyType>({
        compareItems: compareKeyItems,
        defaultSort: DEFAULT_KEY_SORT,
        defaultSortDirections: DEFAULT_KEY_SORT_DIRECTIONS,
        items,
        matchesSearch: matchesKeySearch,
        sortKeys: KEY_SORT_KEYS,
    });

export default useKeyListControls;

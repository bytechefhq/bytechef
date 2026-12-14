import ListTable from '@/shared/components/list2/ListTable';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {type ReactNode, useMemo} from 'react';

import useKeyListTable from '../hooks/useKeyListTable';
import {type KeyListItemI, type KeySortKeyType} from '../utils/keyList';
import KeyListColumnHeader from './KeyListColumnHeader';
import KeyListRows from './KeyListRows';
import {type KeyListRowI} from './keyListColumns';

interface KeyListProps<ItemType extends KeyListItemI> {
    copyKeyLabel?: string;
    footer?: ReactNode;
    items: ItemType[];
    keyColumnLabel: string;
    label: string;
    listSearchText: string;
    onClearSearch: () => void;
    onColumnSortClick: (key: KeySortKeyType) => void;
    pluralLabel: string;
    renderMenuItems?: (item: ItemType) => ReactNode;
    sort: ListSortI<KeySortKeyType>;
    viewTransitionPrefix: string;
}

const KeyList = <ItemType extends KeyListItemI>({
    copyKeyLabel,
    footer,
    items,
    keyColumnLabel,
    label,
    listSearchText,
    onClearSearch,
    onColumnSortClick,
    pluralLabel,
    renderMenuItems,
    sort,
    viewTransitionPrefix,
}: KeyListProps<ItemType>) => {
    const keyListRows = useMemo(
        () => items.map((item): KeyListRowI => ({...item, menuItems: renderMenuItems?.(item)})),
        [items, renderMenuItems]
    );

    const keyListTable = useKeyListTable({copyKeyLabel, keyColumnLabel, rows: keyListRows});

    return (
        <ListTable
            columnHeader={
                <KeyListColumnHeader onColumnSortClick={onColumnSortClick} sort={sort} table={keyListTable} />
            }
            footer={footer}
            itemCount={items.length}
            label={label}
            listSearchText={listSearchText}
            onClearSearch={onClearSearch}
            pluralLabel={pluralLabel}
        >
            <KeyListRows table={keyListTable} viewTransitionPrefix={viewTransitionPrefix} />
        </ListTable>
    );
};

export default KeyList;

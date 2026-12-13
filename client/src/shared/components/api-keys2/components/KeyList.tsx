import ListTable from '@/shared/components/list2/ListTable';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {type ReactNode} from 'react';

import {type KeyListItemI, type KeySortKeyType} from '../utils/keyList';
import KeyListRow from './KeyListRow';
import {KeyListColumnHeader} from './KeyListSkeleton';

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
}: KeyListProps<ItemType>) => (
    <ListTable
        columnHeader={
            <KeyListColumnHeader keyColumnLabel={keyColumnLabel} onColumnSortClick={onColumnSortClick} sort={sort} />
        }
        footer={footer}
        itemCount={items.length}
        label={label}
        listSearchText={listSearchText}
        onClearSearch={onClearSearch}
        pluralLabel={pluralLabel}
    >
        {items.map((item) => (
            <KeyListRow
                copyKeyLabel={copyKeyLabel}
                item={item}
                key={item.id}
                menuItems={renderMenuItems?.(item)}
                viewTransitionPrefix={viewTransitionPrefix}
            />
        ))}
    </ListTable>
);

export default KeyList;

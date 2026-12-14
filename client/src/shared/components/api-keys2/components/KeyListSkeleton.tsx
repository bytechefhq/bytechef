import {ListSkeletonText, ListTableSkeleton} from '@/shared/components/list2/ListTable';
import {twMerge} from 'tailwind-merge';

import useKeyListTable from '../hooks/useKeyListTable';
import {KEY_ROW_AREA_CLASS_NAMES, KEY_ROW_GRID_CLASS_NAME} from '../utils/keyList';
import KeyListColumnHeader from './KeyListColumnHeader';
import {type KeyListRowI} from './keyListColumns';

const EMPTY_KEY_LIST_ROWS: KeyListRowI[] = [];

interface KeyListSkeletonProps {
    keyColumnLabel: string;
    label: string;
}

const KeyListSkeleton = ({keyColumnLabel, label}: KeyListSkeletonProps) => {
    const keyListTable = useKeyListTable({keyColumnLabel, rows: EMPTY_KEY_LIST_ROWS});

    return (
        <ListTableSkeleton
            columnHeader={<KeyListColumnHeader table={keyListTable} />}
            label={label}
            renderSkeletonRow={() => (
                <>
                    <ListSkeletonText className={twMerge(KEY_ROW_AREA_CLASS_NAMES.name, 'w-40')} />

                    <ListSkeletonText className={twMerge(KEY_ROW_AREA_CLASS_NAMES.key, 'w-28')} />

                    <ListSkeletonText className={twMerge(KEY_ROW_AREA_CLASS_NAMES.created, 'w-20')} />

                    <ListSkeletonText className={twMerge(KEY_ROW_AREA_CLASS_NAMES.lastUsed, 'w-20')} />

                    <ListSkeletonText className={twMerge(KEY_ROW_AREA_CLASS_NAMES.createdBy, 'w-32')} />

                    <span className={twMerge(KEY_ROW_AREA_CLASS_NAMES.menu, 'size-9')} />
                </>
            )}
            rowGridClassName={KEY_ROW_GRID_CLASS_NAME}
        />
    );
};

export default KeyListSkeleton;

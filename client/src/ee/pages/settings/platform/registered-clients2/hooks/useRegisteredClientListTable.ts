import {useListDataTable} from '@/shared/components/list2/ListDataTable';
import {useCallback, useEffect, useMemo, useRef} from 'react';

import {type RegisteredClientListItemI, type RegisteredClientSortKeyType} from '../utils/registeredClientList';
import {
    type RegisteredClientListColumnOptionsI,
    getRegisteredClientListColumns,
} from '../utils/registeredClientListColumns';

interface UseRegisteredClientListTableProps extends RegisteredClientListColumnOptionsI {
    items: RegisteredClientListItemI[];
}

const getRegisteredClientRowId = (item: RegisteredClientListItemI) => item.id;

const useRegisteredClientListTable = ({
    items,
    onColumnSortClick,
    onDeleteClick,
    onRevokeClick,
    sort,
}: UseRegisteredClientListTableProps) => {
    const columnSortClickRef = useRef(onColumnSortClick);

    const sortable = onColumnSortClick !== undefined;

    const handleColumnSortClick = useCallback(
        (key: RegisteredClientSortKeyType) => columnSortClickRef.current?.(key),
        []
    );

    const columns = useMemo(
        () =>
            getRegisteredClientListColumns({
                onColumnSortClick: sortable ? handleColumnSortClick : undefined,
                onDeleteClick,
                onRevokeClick,
                sort,
            }),
        [handleColumnSortClick, onDeleteClick, onRevokeClick, sort, sortable]
    );

    const registeredClientListTable = useListDataTable({columns, data: items, getRowId: getRegisteredClientRowId});

    useEffect(() => {
        columnSortClickRef.current = onColumnSortClick;
    }, [onColumnSortClick]);

    return registeredClientListTable;
};

export default useRegisteredClientListTable;

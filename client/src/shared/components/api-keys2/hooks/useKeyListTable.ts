import {useListDataTable} from '@/shared/components/list2/ListDataTable';
import {useMemo} from 'react';

import {type KeyListColumnLabelsI, type KeyListRowI, getKeyListColumns} from '../components/keyListColumns';

interface UseKeyListTableProps extends KeyListColumnLabelsI {
    rows: KeyListRowI[];
}

const getKeyListRowId = (row: KeyListRowI) => row.id;

const useKeyListTable = ({copyKeyLabel, keyColumnLabel, rows}: UseKeyListTableProps) => {
    const columns = useMemo(() => getKeyListColumns({copyKeyLabel, keyColumnLabel}), [copyKeyLabel, keyColumnLabel]);

    return useListDataTable({columns, data: rows, getRowId: getKeyListRowId});
};

export default useKeyListTable;

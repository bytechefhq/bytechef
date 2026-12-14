import {useListDataTable} from '@/shared/components/list2/ListDataTable';
import {useMemo} from 'react';

import {
    type ExecutionListColumnLabelsI,
    type ExecutionListItemI,
    getExecutionListColumns,
} from './executionListColumns';

interface UseExecutionListTableProps extends ExecutionListColumnLabelsI {
    items: ExecutionListItemI[];
}

const useExecutionListTable = ({contextLabel, detailLabel, items, nameLabel}: UseExecutionListTableProps) => {
    const columns = useMemo(
        () => getExecutionListColumns({contextLabel, detailLabel, nameLabel}),
        [contextLabel, detailLabel, nameLabel]
    );

    return useListDataTable({
        columns,
        data: items,
        getRowId: (item, _index, parent) => (parent ? `${parent.id}>${item.id}` : item.id),
        getSubRows: (item) => item.subRows,
    });
};

export default useExecutionListTable;

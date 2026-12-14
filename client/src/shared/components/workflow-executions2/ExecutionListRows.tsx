import {ListDataTableRows, type ListDataTableType} from '@/shared/components/list2/ListDataTable';

import {type ExecutionListItemI} from './executionListColumns';
import {EXECUTION_ROW_AREA_CLASS_NAMES, EXECUTION_ROW_GRID_CLASS_NAME} from './executionRowGrid';

interface ExecutionListRowsProps {
    table: ListDataTableType<ExecutionListItemI>;
}

const ExecutionListRows = ({table}: ExecutionListRowsProps) => (
    <ListDataTableRows
        areaClassNames={EXECUTION_ROW_AREA_CLASS_NAMES}
        getSubRowsLabel={(item) => `Subflows of ${item.name}`}
        gridClassName={EXECUTION_ROW_GRID_CLASS_NAME}
        onRowSelect={(item) => item.onSelect()}
        table={table}
    />
);

export default ExecutionListRows;

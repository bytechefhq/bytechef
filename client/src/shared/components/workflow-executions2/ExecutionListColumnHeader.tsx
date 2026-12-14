import {ListDataTableHeader, type ListDataTableType} from '@/shared/components/list2/ListDataTable';

import {type ExecutionListItemI} from './executionListColumns';
import {EXECUTION_ROW_AREA_CLASS_NAMES, EXECUTION_ROW_GRID_CLASS_NAME} from './executionRowGrid';

interface ExecutionListColumnHeaderProps {
    table: ListDataTableType<ExecutionListItemI>;
}

const ExecutionListColumnHeader = ({table}: ExecutionListColumnHeaderProps) => (
    <ListDataTableHeader
        areaClassNames={EXECUTION_ROW_AREA_CLASS_NAMES}
        gridClassName={EXECUTION_ROW_GRID_CLASS_NAME}
        table={table}
    />
);

export default ExecutionListColumnHeader;

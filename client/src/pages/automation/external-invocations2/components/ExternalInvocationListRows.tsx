import {ListDataTableRows, type ListDataTableType} from '@/shared/components/list2/ListDataTable';

import {type ExternalInvocationListItemI} from './externalInvocationListColumns';
import {
    EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES,
    getExternalInvocationRowGridClassName,
} from './externalInvocationRowGrid';

interface ExternalInvocationListRowsProps {
    showConnectedUser: boolean;
    table: ListDataTableType<ExternalInvocationListItemI>;
}

const ExternalInvocationListRows = ({showConnectedUser, table}: ExternalInvocationListRowsProps) => (
    <ListDataTableRows
        areaClassNames={EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES}
        gridClassName={getExternalInvocationRowGridClassName(showConnectedUser)}
        onRowSelect={(item) => item.onSelect()}
        table={table}
    />
);

export default ExternalInvocationListRows;

import {ListDataTableHeader, type ListDataTableType} from '@/shared/components/list2/ListDataTable';

import {type ExternalInvocationListItemI} from './externalInvocationListColumns';
import {
    EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES,
    getExternalInvocationRowGridClassName,
} from './externalInvocationRowGrid';

interface ExternalInvocationListColumnHeaderProps {
    showConnectedUser: boolean;
    table: ListDataTableType<ExternalInvocationListItemI>;
}

const ExternalInvocationListColumnHeader = ({showConnectedUser, table}: ExternalInvocationListColumnHeaderProps) => (
    <ListDataTableHeader
        areaClassNames={EXTERNAL_INVOCATION_ROW_AREA_CLASS_NAMES}
        gridClassName={getExternalInvocationRowGridClassName(showConnectedUser)}
        table={table}
    />
);

export default ExternalInvocationListColumnHeader;

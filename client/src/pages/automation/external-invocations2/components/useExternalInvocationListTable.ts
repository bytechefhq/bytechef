import {useListDataTable} from '@/shared/components/list2/ListDataTable';
import {useMemo} from 'react';

import {type ExternalInvocationListItemI, getExternalInvocationListColumns} from './externalInvocationListColumns';

interface UseExternalInvocationListTableProps {
    items: ExternalInvocationListItemI[];
    showConnectedUser: boolean;
}

const getRowId = (item: ExternalInvocationListItemI) => item.id;

const useExternalInvocationListTable = ({items, showConnectedUser}: UseExternalInvocationListTableProps) => {
    const columns = useMemo(() => getExternalInvocationListColumns(showConnectedUser), [showConnectedUser]);

    return useListDataTable({columns, data: items, getRowId});
};

export default useExternalInvocationListTable;

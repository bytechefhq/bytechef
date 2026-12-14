import {useListDataTable} from '@/shared/components/list2/ListDataTable';

import {CONNECTED_USER_LIST_COLUMNS, type ConnectedUserListItemI} from '../components/connectedUserListColumns';

const getConnectedUserListRowId = (item: ConnectedUserListItemI) => item.id;

const useConnectedUserListTable = (items: ConnectedUserListItemI[]) =>
    useListDataTable({
        columns: CONNECTED_USER_LIST_COLUMNS,
        data: items,
        getRowId: getConnectedUserListRowId,
    });

export default useConnectedUserListTable;

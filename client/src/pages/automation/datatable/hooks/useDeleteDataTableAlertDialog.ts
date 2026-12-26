import {useDeleteDataTableAlertDialogStore} from '@/pages/automation/datatable/stores/useDeleteDataTableAlertDialogStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useDataTablesQuery, useDropDataTableMutation} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useQueryClient} from '@tanstack/react-query';
import {useLocation, useNavigate} from 'react-router-dom';

import useDataTablesListPath from './useDataTablesListPath';

interface UseDeleteDataTableAlertDialogI {
    handleClose: () => void;
    handleDelete: () => void;
    handleOpen: (tableId: string, tableName: string) => void;
    handleOpenChange: (open: boolean) => void;
    isPending: boolean;
    open: boolean;
    tableName: string | null;
}

export default function useDeleteDataTableAlertDialog(): UseDeleteDataTableAlertDialogI {
    const {clearTableToDelete, setTableToDelete, tableIdToDelete, tableNameToDelete} =
        useDeleteDataTableAlertDialogStore();
    const environmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const workspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const queryClient = useQueryClient();
    const location = useLocation();
    const navigate = useNavigate();
    const listPath = useDataTablesListPath();

    const isOnListPage = location.pathname === '/automation/datatables' || location.pathname === listPath;

    const {data: tablesData} = useDataTablesQuery({
        environmentId: String(environmentId),
        workspaceId: String(workspaceId),
    });

    const dropMutation = useDropDataTableMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['dataTables']});
            void queryClient.invalidateQueries({queryKey: ['dataTableTagsByTable']});
            void queryClient.invalidateQueries({queryKey: ['DataTableStorageUsage']});
            void queryClient.invalidateQueries({queryKey: ['DataTableFileStorageUsage']});

            clearTableToDelete();

            if (isOnListPage) {
                void navigate(location.pathname);
            } else {
                const collator = new Intl.Collator(undefined, {numeric: true, sensitivity: 'base'});
                const sorted = [...(tablesData?.dataTables ?? [])].sort((sortedTableA, sortedTableB) =>
                    collator.compare(sortedTableA.baseName.trim(), sortedTableB.baseName.trim())
                );
                const currentIndex = sorted.findIndex((sortedTable) => sortedTable.id === tableIdToDelete);
                const nextTable = currentIndex >= 0 ? sorted[currentIndex + 1] : undefined;

                if (nextTable?.id) {
                    void navigate(`/automation/datatables/${nextTable.id}`);
                } else {
                    void navigate(listPath);
                }
            }
        },
    });

    const handleClose = () => {
        clearTableToDelete();
    };

    const handleOpen = (tableId: string, tableName: string) => {
        setTableToDelete(tableId, tableName);
    };

    const handleDelete = () => {
        if (tableIdToDelete) {
            dropMutation.mutate({input: {environmentId: String(environmentId), tableId: tableIdToDelete}});
        }
    };

    const handleOpenChange = (open: boolean) => {
        if (!open) {
            handleClose();
        }
    };

    return {
        handleClose,
        handleDelete,
        handleOpen,
        handleOpenChange,
        isPending: dropMutation.isPending,
        open: tableIdToDelete !== null,
        tableName: tableNameToDelete,
    };
}

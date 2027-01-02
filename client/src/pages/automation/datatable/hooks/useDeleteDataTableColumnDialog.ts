import {ColumnType, useRemoveDataTableColumnMutation} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useQueryClient} from '@tanstack/react-query';

import {useCurrentDataTableStore} from '../stores/useCurrentDataTableStore';
import {useDeleteDataTableColumnDialogStore} from '../stores/useDeleteDataTableColumnDialogStore';

interface UseDeleteDataTableColumnDialogI {
    columnName: string | null;
    handleClose: () => void;
    handleDelete: () => void;
    handleOpen: (columnId: string, columnName: string) => void;
    handleOpenChange: (open: boolean) => void;
    isFileColumn: boolean;
    isPending: boolean;
    open: boolean;
}

export default function useDeleteDataTableColumnDialog(): UseDeleteDataTableColumnDialogI {
    const {clearDialog, columnId, columnName, setColumnToDelete} = useDeleteDataTableColumnDialogStore();
    const {dataTable} = useCurrentDataTableStore();
    const environmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const queryClient = useQueryClient();

    const removeColumnMutation = useRemoveDataTableColumnMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['dataTables']});
            clearDialog();
        },
    });

    const isFileColumn = (dataTable?.columns ?? []).some(({id, type}) => id === columnId && type === ColumnType.File);

    const handleClose = () => {
        clearDialog();
    };

    const handleOpen = (colId: string, colName: string) => {
        setColumnToDelete(colId, colName);
    };

    const handleDelete = () => {
        if (!dataTable?.id || !columnId) return;

        removeColumnMutation.mutate({
            input: {columnId, environmentId: String(environmentId), tableId: dataTable.id},
        });
    };

    const handleOpenChange = (open: boolean) => {
        if (!open) {
            handleClose();
        }
    };

    return {
        columnName,
        handleClose,
        handleDelete,
        handleOpen,
        handleOpenChange,
        isFileColumn,
        isPending: removeColumnMutation.isPending,
        open: columnId !== null,
    };
}

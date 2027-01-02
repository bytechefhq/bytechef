import {useDuplicateDataTableDialogStore} from '@/pages/automation/datatables/stores/useDuplicateDataTableDialogStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {ColumnType, useDataTablesQuery, useDuplicateDataTableMutation} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useQueryClient} from '@tanstack/react-query';
import {useMemo} from 'react';

interface UseDuplicateDataTableDialogI {
    canDuplicate: boolean;
    duplicateValue: string;
    handleClose: () => void;
    handleDuplicateSubmit: () => void;
    handleDuplicateValueChange: (value: string) => void;
    handleOpen: (tableId: string, baseName: string) => void;
    handleOpenChange: (open: boolean) => void;
    hasFileColumn: boolean;
    open: boolean;
}

export default function useDuplicateDataTableDialog(): UseDuplicateDataTableDialogI {
    const {clearTableToDuplicate, duplicateValue, setDuplicateValue, setTableToDuplicate, tableIdToDuplicate} =
        useDuplicateDataTableDialogStore();

    const environmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const workspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const queryClient = useQueryClient();

    const {data: tablesData} = useDataTablesQuery({
        environmentId: String(environmentId),
        workspaceId: String(workspaceId),
    });

    const duplicateMutation = useDuplicateDataTableMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['dataTables']});
            void queryClient.invalidateQueries({queryKey: ['DataTableStorageUsage']});
            clearTableToDuplicate();
        },
    });

    const canDuplicate = useMemo(() => duplicateValue.trim().length > 0, [duplicateValue]);

    const hasFileColumn = useMemo(() => {
        const tableToDuplicate = tablesData?.dataTables.find((table) => table.id === tableIdToDuplicate);

        return (tableToDuplicate?.columns ?? []).some((column) => column.type === ColumnType.File);
    }, [tableIdToDuplicate, tablesData?.dataTables]);

    const handleClose = () => {
        clearTableToDuplicate();
    };

    const handleOpen = (tableId: string, baseName: string) => {
        setTableToDuplicate(tableId, baseName);
    };

    const handleDuplicateValueChange = (value: string) => {
        setDuplicateValue(value);
    };

    const handleDuplicateSubmit = () => {
        if (tableIdToDuplicate) {
            duplicateMutation.mutate({
                input: {
                    environmentId: String(environmentId),
                    newBaseName: duplicateValue.trim(),
                    tableId: tableIdToDuplicate,
                },
            });
        }
    };

    const handleOpenChange = (open: boolean) => {
        if (!open) {
            handleClose();
        }
    };

    return {
        canDuplicate,
        duplicateValue,
        handleClose,
        handleDuplicateSubmit,
        handleDuplicateValueChange,
        handleOpen,
        handleOpenChange,
        hasFileColumn,
        open: tableIdToDuplicate !== null,
    };
}

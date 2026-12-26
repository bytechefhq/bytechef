import AlertDialog from '@/components/AlertDialog';

import useDeleteDataTableColumnDialog from '../hooks/useDeleteDataTableColumnDialog';

const DeleteDataTableColumnDialog = () => {
    const {columnName, handleClose, handleDelete, isFileColumn, isPending, open} = useDeleteDataTableColumnDialog();

    return (
        <AlertDialog
            description={`Are you sure you want to delete column "${columnName}"? This action cannot be undone and will remove all data in this column.${isFileColumn ? ' Its files are deleted too.' : ''}`}
            isPending={isPending}
            onCancel={handleClose}
            onConfirm={handleDelete}
            open={open}
            title="Delete column"
        />
    );
};

export default DeleteDataTableColumnDialog;

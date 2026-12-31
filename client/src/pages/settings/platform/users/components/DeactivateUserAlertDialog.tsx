import AlertDialog from '@/components/AlertDialog';

import useDeactivateUserAlertDialog from './hooks/useDeactivateUserAlertDialog';

const DeactivateUserAlertDialog = () => {
    const {handleClose, handleDeactivate, isPending, open} = useDeactivateUserAlertDialog();

    return (
        <AlertDialog
            confirmLabel="Deactivate"
            description="The user is signed out and can no longer sign in. Their API keys stop working. The account keeps its role, and you can activate it again."
            isPending={isPending}
            onCancel={handleClose}
            onConfirm={handleDeactivate}
            open={open}
            title="Deactivate user?"
        />
    );
};

export default DeactivateUserAlertDialog;

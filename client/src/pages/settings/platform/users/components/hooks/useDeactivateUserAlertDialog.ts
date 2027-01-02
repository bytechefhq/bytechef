import {useDeactivateUserDialogStore} from '@/pages/settings/platform/users/stores/useDeactivateUserDialogStore';
import {useDeactivateUserMutation} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';

interface UseDeactivateUserAlertDialogI {
    handleClose: () => void;
    handleDeactivate: () => void;
    handleOpen: (login: string | null) => void;
    handleOpenChange: (open: boolean) => void;
    isPending: boolean;
    open: boolean;
}

export default function useDeactivateUserAlertDialog(): UseDeactivateUserAlertDialogI {
    const {clearLoginToDeactivate, loginToDeactivate, setLoginToDeactivate} = useDeactivateUserDialogStore();

    const queryClient = useQueryClient();

    const deactivateUserMutation = useDeactivateUserMutation({
        onSettled: () => {
            void queryClient.invalidateQueries({queryKey: ['users']});
        },
        onSuccess: () => {
            clearLoginToDeactivate();
        },
    });

    const handleClose = () => {
        clearLoginToDeactivate();
    };

    const handleOpen = (login: string | null) => {
        setLoginToDeactivate(login);
    };

    const handleDeactivate = () => {
        if (loginToDeactivate) {
            deactivateUserMutation.mutate({login: loginToDeactivate});
        }
    };

    const handleOpenChange = (open: boolean) => {
        if (!open) {
            handleClose();
        }
    };

    return {
        handleClose,
        handleDeactivate,
        handleOpen,
        handleOpenChange,
        isPending: deactivateUserMutation.isPending,
        open: loginToDeactivate !== null,
    };
}

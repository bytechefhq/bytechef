import AlertDialog from '@/components/AlertDialog';
import {useDeleteApiClientMutation} from '@/ee/shared/mutations/platform/apiClients.mutations';
import {ApiClientKeys} from '@/ee/shared/queries/platform/apiClients.queries';
import {useQueryClient} from '@tanstack/react-query';

interface ApiClientDeleteDialogProps {
    apiClientId: number;
    onClose: () => void;
}

const ApiClientDeleteDialog = ({apiClientId, onClose}: ApiClientDeleteDialogProps) => {
    const queryClient = useQueryClient();

    const deleteApiClientMutation = useDeleteApiClientMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({
                queryKey: ApiClientKeys.apiClients,
            });

            onClose();
        },
    });

    const handleClick = () => {
        deleteApiClientMutation.mutate(apiClientId);
    };

    return (
        <AlertDialog
            description="This action cannot be undone. This will permanently delete API key."
            isPending={deleteApiClientMutation.isPending}
            onCancel={onClose}
            onConfirm={handleClick}
            open
        />
    );
};

export default ApiClientDeleteDialog;

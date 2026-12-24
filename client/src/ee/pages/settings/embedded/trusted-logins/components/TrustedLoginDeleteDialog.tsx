import AlertDialog from '@/components/AlertDialog';
import {useDeleteTrustedLoginMutation} from '@/ee/shared/mutations/embedded/trustedLogins.mutations';
import {TrustedLoginKeys} from '@/ee/shared/queries/embedded/trustedLogins.queries';
import {useQueryClient} from '@tanstack/react-query';

interface TrustedLoginDeleteDialogProps {
    onClose: () => void;
    trustedLoginId: number;
}

const TrustedLoginDeleteDialog = ({onClose, trustedLoginId}: TrustedLoginDeleteDialogProps) => {
    const queryClient = useQueryClient();

    const deleteTrustedLoginMutation = useDeleteTrustedLoginMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({
                queryKey: TrustedLoginKeys.trustedLogins,
            });

            onClose();
        },
    });

    return (
        <AlertDialog
            description="Agents that signed in through this login lose access to your MCP servers at once. This action cannot be undone."
            isPending={deleteTrustedLoginMutation.isPending}
            onCancel={onClose}
            onConfirm={() => deleteTrustedLoginMutation.mutate(trustedLoginId)}
            open
        />
    );
};

export default TrustedLoginDeleteDialog;

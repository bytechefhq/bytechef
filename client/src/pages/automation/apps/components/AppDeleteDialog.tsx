import AlertDialog from '@/components/AlertDialog';
import {App, useDeleteAppMutation} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';

interface AppDeleteDialogProps {
    app: Pick<App, 'id' | 'instances' | 'name'>;
    onClose: () => void;
    onDeleted?: () => void;
    open: boolean;
}

const AppDeleteDialog = ({app, onClose, onDeleted, open}: AppDeleteDialogProps) => {
    const queryClient = useQueryClient();

    const deleteAppMutation = useDeleteAppMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['apps']});
            void queryClient.invalidateQueries({queryKey: ['projectApps']});
            void queryClient.invalidateQueries({queryKey: ['workspaceApps']});

            onClose();
            onDeleted?.();
        },
    });

    const instanceNames = app.instances.map((appInstance) => `"${appInstance.name}"`);

    const instancesDescription =
        instanceNames.length > 0
            ? ` Without a version, its instances are deleted with it and their keys stop working: ${instanceNames.join(', ')}. With one, they keep running.`
            : '';

    return (
        <AlertDialog
            description={`Delete "${app.name}"?${instancesDescription} This cannot be undone.`}
            isPending={deleteAppMutation.isPending}
            onCancel={onClose}
            onConfirm={() => deleteAppMutation.mutate({id: app.id})}
            open={open}
            title="Delete app?"
        />
    );
};

export default AppDeleteDialog;

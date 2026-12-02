import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import ConnectedUserDeleteDialog from '@/ee/pages/embedded/connected-users/components/ConnectedUserDeleteDialog';
import {ConnectedUser} from '@/ee/shared/middleware/embedded/connected-user';
import {useEnableConnectedUserMutation} from '@/ee/shared/mutations/embedded/connectedUsers.mutations';
import {ConnectedUserKeys} from '@/ee/shared/queries/embedded/connectedUsers.queries';
import {useHasEmbeddedScope} from '@/shared/hooks/useHasEmbeddedScope';
import {useQueryClient} from '@tanstack/react-query';
import {EllipsisVerticalIcon, EyeIcon, PowerIcon, PowerOffIcon, Trash2Icon} from 'lucide-react';
import {useState} from 'react';

export const useConnectedUserRowActions = (connectedUser: ConnectedUser, displayName: string, onOpen: () => void) => {
    const [showDeleteDialog, setShowDeleteDialog] = useState(false);

    const canDeleteConnectedUser = useHasEmbeddedScope('CONNECTED_USER_DELETE');
    const canManageConnectedUser = useHasEmbeddedScope('CONNECTED_USER_MANAGE');

    const queryClient = useQueryClient();

    const enableConnectedUserMutation = useEnableConnectedUserMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ConnectedUserKeys.connectedUsers});
        },
    });

    const menu = (
        <DropdownMenu>
            <DropdownMenuTrigger asChild>
                <Button
                    aria-label={`Actions for ${displayName}`}
                    icon={<EllipsisVerticalIcon />}
                    size="icon"
                    variant="ghost"
                />
            </DropdownMenuTrigger>

            <DropdownMenuContent align="end">
                <DropdownMenuItem icon={<EyeIcon />} label="Details" onClick={onOpen} />

                {canManageConnectedUser && (
                    <DropdownMenuItem
                        icon={connectedUser.enabled ? <PowerOffIcon /> : <PowerIcon />}
                        label={connectedUser.enabled ? 'Disable' : 'Enable'}
                        onClick={() =>
                            enableConnectedUserMutation.mutate({enable: !connectedUser.enabled, id: connectedUser.id!})
                        }
                    />
                )}

                {canDeleteConnectedUser && <DropdownMenuSeparator />}

                {canDeleteConnectedUser && (
                    <DropdownMenuItem
                        icon={<Trash2Icon />}
                        label="Delete"
                        onClick={() => setShowDeleteDialog(true)}
                        variant="destructive"
                    />
                )}
            </DropdownMenuContent>
        </DropdownMenu>
    );

    const dialogs = showDeleteDialog && (
        <ConnectedUserDeleteDialog connectedUserId={connectedUser.id!} onClose={() => setShowDeleteDialog(false)} />
    );

    return {dialogs, menu};
};

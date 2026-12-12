import AlertDialog from '@/components/AlertDialog';
import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import {
    ConnectedUserTriggerSubscriptionsQuery,
    TriggerSubscriptionStatus,
    useDeleteTriggerSubscriptionMutation,
    useEnableTriggerSubscriptionMutation,
} from '@/shared/middleware/graphql';
import {QueryClient, useQueryClient} from '@tanstack/react-query';
import {EllipsisVerticalIcon, PauseIcon, PlayIcon, Trash2Icon} from 'lucide-react';
import {useState} from 'react';

export type TriggerSubscriptionType =
    ConnectedUserTriggerSubscriptionsQuery['connectedUserTriggerSubscriptions'][number];

const invalidateTriggerSubscriptionQueries = (queryClient: QueryClient) => {
    void queryClient.invalidateQueries({queryKey: ['connectedUserTriggerSubscriptions']});
    void queryClient.invalidateQueries({queryKey: ['triggerSubscriptions']});
    void queryClient.invalidateQueries({queryKey: ['triggerSubscriptionComponentNames']});
};

export const useTriggerSubscriptionActions = (
    triggerSubscription: TriggerSubscriptionType,
    menuButtonLabel = 'More actions'
) => {
    const [showDeleteDialog, setShowDeleteDialog] = useState(false);

    const queryClient = useQueryClient();

    const deleteTriggerSubscriptionMutation = useDeleteTriggerSubscriptionMutation({
        onSuccess: () => {
            invalidateTriggerSubscriptionQueries(queryClient);

            setShowDeleteDialog(false);
        },
    });

    const enableTriggerSubscriptionMutation = useEnableTriggerSubscriptionMutation({
        onSuccess: () => {
            invalidateTriggerSubscriptionQueries(queryClient);
        },
    });

    const enabled = triggerSubscription.status === TriggerSubscriptionStatus.Enabled;

    const menu = (
        <DropdownMenu>
            <DropdownMenuTrigger asChild>
                <Button
                    aria-label={menuButtonLabel}
                    icon={<EllipsisVerticalIcon className="size-4 hover:cursor-pointer" />}
                    size="icon"
                    variant="ghost"
                />
            </DropdownMenuTrigger>

            <DropdownMenuContent align="end">
                <DropdownMenuItem
                    disabled={enableTriggerSubscriptionMutation.isPending}
                    icon={enabled ? <PauseIcon /> : <PlayIcon />}
                    label={enabled ? 'Disable' : 'Enable'}
                    onClick={() =>
                        enableTriggerSubscriptionMutation.mutate({
                            enable: !enabled,
                            id: triggerSubscription.id,
                        })
                    }
                />

                <DropdownMenuItem
                    icon={<Trash2Icon />}
                    label="Delete"
                    onClick={() => setShowDeleteDialog(true)}
                    variant="destructive"
                />
            </DropdownMenuContent>
        </DropdownMenu>
    );

    const dialogs = (
        <AlertDialog
            isPending={deleteTriggerSubscriptionMutation.isPending}
            onCancel={() => setShowDeleteDialog(false)}
            onConfirm={() => deleteTriggerSubscriptionMutation.mutate({id: triggerSubscription.id})}
            open={showDeleteDialog}
        />
    );

    return {dialogs, menu};
};

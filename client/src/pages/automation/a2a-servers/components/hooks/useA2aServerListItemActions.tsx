import '@/shared/styles/dropdownMenu.css';
import AlertDialog from '@/components/AlertDialog';
import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu';
import BetaBadge from '@/shared/components/BetaBadge';
import EEVersion from '@/shared/edition/EEVersion';
import {
    A2aServer,
    PromotionResourceType,
    useDeleteA2aServerMutation,
    useEnvironmentsQuery,
    useUpdateA2aServerMutation,
    useUpdateA2aServerTagsMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {EditIcon, EllipsisVerticalIcon, RocketIcon, Trash2Icon} from 'lucide-react';
import {Suspense, lazy, useState} from 'react';

import A2aServerDialog from '../A2aServerDialog';

const EnvironmentPromotionDialog = lazy(
    () => import('@/ee/shared/components/environment-promotion/EnvironmentPromotionDialog')
);

const useA2aServerListItemActions = (a2aServer: A2aServer, targetListPath: string) => {
    const [deleteDialogOpen, setDeleteDialogOpen] = useState(false);
    const [editDialogOpen, setEditDialogOpen] = useState(false);
    const [showPromotionDialog, setShowPromotionDialog] = useState(false);

    const queryClient = useQueryClient();

    const deleteA2aServerMutation = useDeleteA2aServerMutation();
    const environmentsQuery = useEnvironmentsQuery();
    const updateA2aServerMutation = useUpdateA2aServerMutation();
    const updateA2aServerTagsMutation = useUpdateA2aServerTagsMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['a2aServers']});
            void queryClient.invalidateQueries({queryKey: ['a2aServerTags']});
        },
    });

    const a2aServerTagIds = a2aServer.tags?.map((tag) => tag?.id);

    const showPromoteToEnvironment = (environmentsQuery.data?.environments?.length ?? 0) >= 2;

    const handleDelete = () => {
        deleteA2aServerMutation.mutate(
            {id: a2aServer.id},
            {
                onSuccess: () => {
                    void queryClient.invalidateQueries({queryKey: ['a2aServers']});

                    setDeleteDialogOpen(false);
                },
            }
        );
    };

    const handleEnabledChange = (enabled: boolean) => {
        updateA2aServerMutation.mutate(
            {id: a2aServer.id, input: {enabled}},
            {
                onSuccess: () => {
                    void queryClient.invalidateQueries({queryKey: ['a2aServers']});
                },
            }
        );
    };

    const menu = (
        <DropdownMenu>
            <DropdownMenuTrigger asChild>
                <Button aria-label="Server actions" icon={<EllipsisVerticalIcon />} size="icon" variant="ghost" />
            </DropdownMenuTrigger>

            <DropdownMenuContent align="end">
                <DropdownMenuItem className="dropdown-menu-item" onClick={() => setEditDialogOpen(true)}>
                    <EditIcon /> Edit
                </DropdownMenuItem>

                {showPromoteToEnvironment && (
                    <EEVersion hidden={true}>
                        <DropdownMenuItem className="dropdown-menu-item" onClick={() => setShowPromotionDialog(true)}>
                            <RocketIcon />

                            <span>Promote to environment…</span>

                            <BetaBadge className="ml-auto" />
                        </DropdownMenuItem>
                    </EEVersion>
                )}

                <DropdownMenuSeparator />

                <DropdownMenuItem
                    className="dropdown-menu-item-destructive"
                    onClick={() => setDeleteDialogOpen(true)}
                    variant="destructive"
                >
                    <Trash2Icon /> Delete
                </DropdownMenuItem>
            </DropdownMenuContent>
        </DropdownMenu>
    );

    const dialogs = (
        <>
            <A2aServerDialog
                a2aServer={a2aServer}
                onOpenChange={setEditDialogOpen}
                open={editDialogOpen}
                triggerNode={<span className="hidden" />}
            />

            <AlertDialog
                isPending={deleteA2aServerMutation.isPending}
                onCancel={() => setDeleteDialogOpen(false)}
                onConfirm={handleDelete}
                open={deleteDialogOpen}
            />

            {showPromotionDialog && (
                <EEVersion hidden={true}>
                    <Suspense fallback={null}>
                        <EnvironmentPromotionDialog
                            onClose={() => setShowPromotionDialog(false)}
                            onPromoted={() => {
                                void queryClient.invalidateQueries({queryKey: ['a2aServers']});
                            }}
                            resourceType={PromotionResourceType.A2AServer}
                            sourceEnvironmentId={+a2aServer.environmentId}
                            sourceId={a2aServer.id}
                            sourceName={a2aServer.name}
                            targetListPath={targetListPath}
                        />
                    </Suspense>
                </EEVersion>
            )}
        </>
    );

    return {
        a2aServerTagIds,
        dialogs,
        handleEnabledChange,
        isEnablePending: updateA2aServerMutation.isPending,
        menu,
        updateA2aServerTagsMutation,
    };
};

export default useA2aServerListItemActions;

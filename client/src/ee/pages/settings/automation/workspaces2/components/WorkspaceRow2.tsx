import AlertDialog from '@/components/AlertDialog';
import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import WorkspaceDialog from '@/ee/pages/settings/automation/workspaces/components/WorkspaceDialog';
import {useDeleteWorkspaceMutation} from '@/ee/shared/mutations/automation/workspaces.mutations';
import {
    LIST_ROW_CLASS_NAME,
    LIST_ROW_CONTENT_CLASS_NAME,
    LIST_ROW_HOVER_CLASS_NAME,
    LIST_ROW_NAME_BUTTON_CLASS_NAME,
    listRowAttributes,
} from '@/shared/components/list2/ListTable';
import isCollapsibleRowClick from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {Workspace} from '@/shared/middleware/automation/configuration';
import {WorkspaceKeys} from '@/shared/queries/automation/workspaces.queries';
import {useAuthenticationStore} from '@/shared/stores/useAuthenticationStore';
import {useQueryClient} from '@tanstack/react-query';
import {format} from 'date-fns';
import {EllipsisVerticalIcon, PencilIcon, Trash2Icon} from 'lucide-react';
import {useState} from 'react';
import {twMerge} from 'tailwind-merge';

import {WORKSPACE_ROW_AREA_CLASS_NAMES, WORKSPACE_ROW_GRID_CLASS_NAME} from './workspaceRowGrid';

interface WorkspaceRow2Props {
    isCurrentWorkspace: boolean;
    onOpen: (workspaceId: number) => void;
    workspace: Workspace;
}

const WorkspaceRow2 = ({isCurrentWorkspace, onOpen, workspace}: WorkspaceRow2Props) => {
    const [showDeleteDialog, setShowDeleteDialog] = useState(false);
    const [showEditDialog, setShowEditDialog] = useState(false);

    const accountId = useAuthenticationStore((state) => state.account?.id);

    const queryClient = useQueryClient();

    const deleteWorkspaceMutation = useDeleteWorkspaceMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: WorkspaceKeys.workspaces});

            if (accountId) {
                void queryClient.refetchQueries({queryKey: WorkspaceKeys.userWorkspaces(accountId)});
            }
        },
    });

    const handleDeleteConfirm = () => {
        if (workspace.id) {
            deleteWorkspaceMutation.mutate(workspace.id);
        }

        setShowDeleteDialog(false);
    };

    const handleOpenClick = () => {
        if (workspace.id) {
            onOpen(workspace.id);
        }
    };

    const nameElement = (
        <button
            aria-current={isCurrentWorkspace || undefined}
            className={LIST_ROW_NAME_BUTTON_CLASS_NAME}
            onClick={handleOpenClick}
            type="button"
        >
            {workspace.name}
        </button>
    );

    return (
        <li className={LIST_ROW_CLASS_NAME} {...listRowAttributes(`workspace-${workspace.id}`)}>
            <div
                className={twMerge(
                    WORKSPACE_ROW_GRID_CLASS_NAME,
                    LIST_ROW_CONTENT_CLASS_NAME,
                    LIST_ROW_HOVER_CLASS_NAME
                )}
                onClick={(event) => {
                    if (isCollapsibleRowClick(event)) {
                        handleOpenClick();
                    }
                }}
                role="presentation"
            >
                <div className={WORKSPACE_ROW_AREA_CLASS_NAMES.name}>
                    <div className="flex min-w-0 items-center gap-2">
                        {workspace.description ? (
                            <Tooltip>
                                <TooltipTrigger asChild>{nameElement}</TooltipTrigger>

                                <TooltipContent>{workspace.description}</TooltipContent>
                            </Tooltip>
                        ) : (
                            nameElement
                        )}

                        {isCurrentWorkspace && (
                            <Badge
                                className="border-transparent"
                                label="Current"
                                styleType="primary-outline"
                                weight="semibold"
                            />
                        )}
                    </div>
                </div>

                <div className={WORKSPACE_ROW_AREA_CLASS_NAMES.date}>
                    {workspace.createdDate ? (
                        <Tooltip>
                            <TooltipTrigger asChild>
                                <span
                                    className="cursor-default text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums"
                                    data-interactive
                                >
                                    <span className="sr-only">Created </span>

                                    {format(workspace.createdDate, 'MMM d, yyyy')}
                                </span>
                            </TooltipTrigger>

                            <TooltipContent>{`Created ${format(workspace.createdDate, "MMM d, yyyy 'at' h:mm a")}`}</TooltipContent>
                        </Tooltip>
                    ) : (
                        <span className="text-sm text-content-neutral-secondary">-</span>
                    )}
                </div>

                <div className={WORKSPACE_ROW_AREA_CLASS_NAMES.menu} data-interactive>
                    <DropdownMenu>
                        <DropdownMenuTrigger asChild>
                            <Button
                                aria-label={`More actions for ${workspace.name}`}
                                icon={<EllipsisVerticalIcon />}
                                size="icon"
                                variant="ghost"
                            />
                        </DropdownMenuTrigger>

                        <DropdownMenuContent align="end">
                            <DropdownMenuItem
                                icon={<PencilIcon />}
                                label="Edit"
                                onClick={() => setShowEditDialog(true)}
                            />

                            <DropdownMenuSeparator />

                            <DropdownMenuItem
                                icon={<Trash2Icon />}
                                label="Delete"
                                onClick={() => setShowDeleteDialog(true)}
                                variant="destructive"
                            />
                        </DropdownMenuContent>
                    </DropdownMenu>
                </div>
            </div>

            <AlertDialog
                description="This action cannot be undone. This will permanently delete the workspace."
                isPending={deleteWorkspaceMutation.isPending}
                onCancel={() => setShowDeleteDialog(false)}
                onConfirm={handleDeleteConfirm}
                open={showDeleteDialog}
            />

            {showEditDialog && <WorkspaceDialog onClose={() => setShowEditDialog(false)} workspace={workspace} />}
        </li>
    );
};

export default WorkspaceRow2;

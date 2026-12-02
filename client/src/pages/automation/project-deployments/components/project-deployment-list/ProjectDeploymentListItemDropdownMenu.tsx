import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import BetaBadge from '@/shared/components/BetaBadge';
import EEVersion from '@/shared/edition/EEVersion';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {EditIcon, EllipsisVerticalIcon, RefreshCcwIcon, RocketIcon, Trash2Icon} from 'lucide-react';

interface ProjectDeploymentListItemDropdownMenuProps {
    onChangeProjectVersionClick: () => void;
    onDeleteClick: () => void;
    onEditClick: () => void;
    onPromoteClick?: () => void;
    showPromoteToEnvironment?: boolean;
}

const ProjectDeploymentListItemDropdownMenu = ({
    onChangeProjectVersionClick,
    onDeleteClick,
    onEditClick,
    onPromoteClick,
    showPromoteToEnvironment = false,
}: ProjectDeploymentListItemDropdownMenuProps) => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    // Delete is ADMIN-tier on the server (ProjectDeploymentFacadeImpl.deleteProjectDeployment), so offering it to a member without DEPLOYMENT_DELETE means a confirm dialog
    // that ends in a 403.
    const canDelete = useHasWorkspaceScope(currentWorkspaceId, 'DEPLOYMENT_DELETE');
    const canUpdate = useHasWorkspaceScope(currentWorkspaceId, 'DEPLOYMENT_CREATE');

    if (!canUpdate && !canDelete) {
        return null;
    }

    return (
        <DropdownMenu>
            <DropdownMenuTrigger asChild>
                <Button
                    aria-label="More Deployment Actions"
                    icon={<EllipsisVerticalIcon />}
                    size="icon"
                    variant="ghost"
                />
            </DropdownMenuTrigger>

            <DropdownMenuContent align="end">
                {canUpdate && <DropdownMenuItem icon={<EditIcon />} label="Edit" onClick={onEditClick} />}

                {canUpdate && (
                    <DropdownMenuItem
                        icon={<RefreshCcwIcon />}
                        label="Change Project Version"
                        onClick={onChangeProjectVersionClick}
                    />
                )}

                {canUpdate && showPromoteToEnvironment && onPromoteClick && (
                    <EEVersion hidden={true}>
                        <DropdownMenuItem onClick={onPromoteClick}>
                            <RocketIcon />

                            <span>Promote to environment…</span>

                            <BetaBadge className="ml-auto" />
                        </DropdownMenuItem>
                    </EEVersion>
                )}

                {canDelete && (
                    <>
                        {canUpdate && <DropdownMenuSeparator />}

                        <DropdownMenuItem
                            icon={<Trash2Icon />}
                            label="Delete"
                            onClick={onDeleteClick}
                            variant="destructive"
                        />
                    </>
                )}
            </DropdownMenuContent>
        </DropdownMenu>
    );
};

export default ProjectDeploymentListItemDropdownMenu;

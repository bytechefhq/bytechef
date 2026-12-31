import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import PromoteToEnvironmentMenuItem from '@/ee/shared/components/environment-promotion/PromoteToEnvironmentMenuItem';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {EditIcon, EllipsisVerticalIcon, RefreshCcwIcon, Trash2Icon} from 'lucide-react';

interface ProjectDeploymentListItemDropdownMenuProps {
    onChangeProjectVersionClick: () => void;
    onDeleteClick: () => void;
    onEditClick: () => void;
    onPromoteClick?: () => void;
}

const ProjectDeploymentListItemDropdownMenu = ({
    onChangeProjectVersionClick,
    onDeleteClick,
    onEditClick,
    onPromoteClick,
}: ProjectDeploymentListItemDropdownMenuProps) => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const canDelete = useHasWorkspaceScope(currentWorkspaceId, 'DEPLOYMENT_DELETE');
    const canPromote = useHasWorkspaceScope(currentWorkspaceId, 'DEPLOYMENT_PUSH');
    const canUpdate = useHasWorkspaceScope(currentWorkspaceId, 'DEPLOYMENT_CREATE');

    if (!canUpdate && !canDelete && !canPromote) {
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

                {canPromote && onPromoteClick && <PromoteToEnvironmentMenuItem onClick={onPromoteClick} />}

                {canDelete && (
                    <>
                        {(canUpdate || canPromote) && <DropdownMenuSeparator />}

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

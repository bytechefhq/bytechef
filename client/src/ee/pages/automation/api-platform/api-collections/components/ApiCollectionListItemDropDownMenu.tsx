import '@/shared/styles/dropdownMenu.css';
import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import BetaBadge from '@/shared/components/BetaBadge';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {
    DownloadIcon,
    EditIcon,
    EllipsisVerticalIcon,
    PlusIcon,
    RefreshCcwIcon,
    RocketIcon,
    Trash2Icon,
} from 'lucide-react';

interface ApiCollectionListItemDropdownMenuProps {
    apiCollectionId: number;
    onDeleteClick: () => void;
    onEditClick: () => void;
    onNewEndpoint: () => void;
    onPromoteClick: () => void;
    onUpdateProjectVersionClick: () => void;
    showPromoteToEnvironment: boolean;
}

const ApiCollectionListItemDropDownMenu = ({
    apiCollectionId,
    onDeleteClick,
    onEditClick,
    onNewEndpoint,
    onPromoteClick,
    onUpdateProjectVersionClick,
    showPromoteToEnvironment,
}:  ApiCollectionListItemDropdownMenuProps) => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const canEdit = useHasWorkspaceScope(currentWorkspaceId, 'API_PLATFORM_EDIT');
    // Delete is ADMIN-tier on the server (ApiCollectionFacadeImpl.deleteApiCollection), so offering it to a member without API_PLATFORM_DELETE means a confirm dialog
    // that ends in a 403.
    const canDelete = useHasWorkspaceScope(currentWorkspaceId, 'API_PLATFORM_DELETE');

    return (
        <DropdownMenu>
            <DropdownMenuTrigger asChild>
                <Button
                    aria-label="API Collection actions"
                    icon={<EllipsisVerticalIcon />}
                    size="icon"
                    variant="ghost"
                />
            </DropdownMenuTrigger>

            <DropdownMenuContent align="end" className="p-0">
                {canEdit && (
                    <DropdownMenuItem className="dropdown-menu-item" onClick={onEditClick}>
                        <EditIcon /> Edit
                    </DropdownMenuItem>
                )}

                {canEdit && (
                    <DropdownMenuItem className="dropdown-menu-item" onClick={onUpdateProjectVersionClick}>
                        <RefreshCcwIcon /> Update Project Version
                    </DropdownMenuItem>
                )}

                {showPromoteToEnvironment && (
                    <DropdownMenuItem className="dropdown-menu-item" onClick={onPromoteClick}>
                        <RocketIcon />

                        <span>Promote to environment…</span>

                        <BetaBadge className="ml-auto" />
                    </DropdownMenuItem>
                )}

                <DropdownMenuItem
                    className="dropdown-menu-item"
                    onClick={() =>
                        (window.location.href = `/api/automation/api-platform/internal/api-collections/${apiCollectionId}/openapi.json`)
                    }
                >
                    <DownloadIcon /> Download OpenAPI Spec
                </DropdownMenuItem>

                {canEdit && (
                    <>
                        <DropdownMenuSeparator className="m-0" />

                        <DropdownMenuItem className="dropdown-menu-item" onClick={onNewEndpoint}>
                            <PlusIcon /> New Endpoint
                        </DropdownMenuItem>
                    </>
                )}

                {canDelete && (
                    <>
                        <DropdownMenuSeparator className="m-0" />

                        <DropdownMenuItem
                            className="dropdown-menu-item-destructive"
                            onClick={onDeleteClick}
                            variant="destructive"
                        >
                            <Trash2Icon /> Delete
                        </DropdownMenuItem>
                    </>
                )}
            </DropdownMenuContent>
        </DropdownMenu>
    );
};

export default ApiCollectionListItemDropDownMenu;

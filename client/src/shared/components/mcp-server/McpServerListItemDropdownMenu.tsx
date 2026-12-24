import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import PromoteToEnvironmentMenuItem from '@/ee/shared/components/environment-promotion/PromoteToEnvironmentMenuItem';
import {McpServer} from '@/shared/middleware/graphql';
import {EditIcon, EllipsisVerticalIcon, Trash2Icon} from 'lucide-react';

interface McpServerListItemDropdownMenuProps {
    canDelete?: boolean;
    canEdit?: boolean;
    canPromote?: boolean;
    mcpServer: McpServer;
    onDeleteClick: () => void;
    onEditClick: () => void;
    onPromoteClick?: () => void;
}

const McpServerListItemDropdownMenu = ({
    canDelete = true,
    canEdit = true,
    canPromote = canEdit,
    onDeleteClick,
    onEditClick,
    onPromoteClick,
}: McpServerListItemDropdownMenuProps) => {
    if (!canEdit && !canDelete && !canPromote) {
        return null;
    }

    return (
        <DropdownMenu>
            <DropdownMenuTrigger asChild>
                <Button aria-label="MCP Server Actions" icon={<EllipsisVerticalIcon />} size="icon" variant="ghost" />
            </DropdownMenuTrigger>

            <DropdownMenuContent align="end">
                {canEdit && <DropdownMenuItem icon={<EditIcon />} label="Edit" onClick={onEditClick} />}

                {canPromote && onPromoteClick && <PromoteToEnvironmentMenuItem onClick={onPromoteClick} />}

                {(canEdit || canPromote) && canDelete && <DropdownMenuSeparator />}

                {canDelete && (
                    <DropdownMenuItem
                        icon={<Trash2Icon />}
                        label="Delete"
                        onClick={onDeleteClick}
                        variant="destructive"
                    />
                )}
            </DropdownMenuContent>
        </DropdownMenu>
    );
};

export default McpServerListItemDropdownMenu;

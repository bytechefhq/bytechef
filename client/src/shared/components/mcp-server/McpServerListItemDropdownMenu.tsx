import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import BetaBadge from '@/shared/components/BetaBadge';
import EEVersion from '@/shared/edition/EEVersion';
import {McpServer} from '@/shared/middleware/graphql';
import {EditIcon, EllipsisVerticalIcon, RocketIcon, Trash2Icon} from 'lucide-react';

interface McpServerListItemDropdownMenuProps {
    canDelete?: boolean;
    canEdit?: boolean;
    mcpServer: McpServer;
    onDeleteClick: () => void;
    onEditClick: () => void;
    onPromoteClick?: () => void;
    showPromoteToEnvironment?: boolean;
}

const McpServerListItemDropdownMenu = ({
    canDelete = true,
    canEdit = true,
    onDeleteClick,
    onEditClick,
    onPromoteClick,
    showPromoteToEnvironment,
}: McpServerListItemDropdownMenuProps) => {
    if (!canEdit && !canDelete && !showPromoteToEnvironment) {
        return null;
    }

    return (
        <DropdownMenu>
            <DropdownMenuTrigger asChild>
                <Button aria-label="MCP Server Actions" icon={<EllipsisVerticalIcon />} size="icon" variant="ghost" />
            </DropdownMenuTrigger>

            <DropdownMenuContent align="end">
                {canEdit && <DropdownMenuItem icon={<EditIcon />} label="Edit" onClick={onEditClick} />}

                {showPromoteToEnvironment && (
                    <EEVersion hidden={true}>
                        <DropdownMenuItem onClick={onPromoteClick}>
                            <RocketIcon />

                            <span>Promote to environment…</span>

                            <BetaBadge className="ml-auto" />
                        </DropdownMenuItem>
                    </EEVersion>
                )}

                {(canEdit || showPromoteToEnvironment) && canDelete && <DropdownMenuSeparator />}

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

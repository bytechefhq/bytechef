import Button from '@/components/Button/Button';
import {Separator} from '@/components/ui/separator';
import {DownloadIcon, EditIcon, HistoryIcon, Trash2Icon} from 'lucide-react';

interface AgentTabButtonsProps {
    isDeletePending: boolean;
    onCloseDropdownMenu: () => void;
    onDeleteClick: () => void;
    onExportClick: () => void;
    onShowEditDialog: () => void;
    onShowVersionHistorySheet: () => void;
}

const AgentTabButtons = ({
    isDeletePending,
    onCloseDropdownMenu,
    onDeleteClick,
    onExportClick,
    onShowEditDialog,
    onShowVersionHistorySheet,
}: AgentTabButtonsProps) => {
    const closeDropdownMenuAfter = (action: () => void) => () => {
        action();

        onCloseDropdownMenu();
    };

    return (
        <div className="flex flex-col">
            <Button
                className="dropdown-menu-item"
                icon={<EditIcon />}
                label="Edit"
                onClick={closeDropdownMenuAfter(onShowEditDialog)}
                variant="ghost"
            />

            <Button
                className="dropdown-menu-item"
                icon={<HistoryIcon />}
                label="Agent History"
                onClick={closeDropdownMenuAfter(onShowVersionHistorySheet)}
                variant="ghost"
            />

            <Button
                className="dropdown-menu-item"
                icon={<DownloadIcon />}
                label="Export"
                onClick={closeDropdownMenuAfter(onExportClick)}
                variant="ghost"
            />

            <Separator />

            <Button
                className="dropdown-menu-item-destructive"
                disabled={isDeletePending}
                icon={<Trash2Icon />}
                label="Delete"
                onClick={closeDropdownMenuAfter(onDeleteClick)}
                variant="ghost"
            />
        </div>
    );
};

export default AgentTabButtons;

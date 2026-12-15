import {DropdownMenuItem, DropdownMenuSeparator} from '@/components/DropdownMenu/DropdownMenu';
import {DownloadIcon, EditIcon, HistoryIcon, Trash2Icon} from 'lucide-react';

interface AgentTabButtonsProps {
    isDeletePending: boolean;
    onDeleteClick: () => void;
    onExportClick: () => void;
    onShowEditDialog: () => void;
    onShowVersionHistorySheet: () => void;
}

const AgentTabButtons = ({
    isDeletePending,
    onDeleteClick,
    onExportClick,
    onShowEditDialog,
    onShowVersionHistorySheet,
}: AgentTabButtonsProps) => (
    <>
        <DropdownMenuItem icon={<EditIcon />} label="Edit" onSelect={onShowEditDialog} />

        <DropdownMenuItem icon={<HistoryIcon />} label="Agent History" onSelect={onShowVersionHistorySheet} />

        <DropdownMenuItem icon={<DownloadIcon />} label="Export" onSelect={onExportClick} />

        <DropdownMenuSeparator />

        <DropdownMenuItem
            disabled={isDeletePending}
            icon={<Trash2Icon />}
            label="Delete"
            onSelect={onDeleteClick}
            variant="destructive"
        />
    </>
);

export default AgentTabButtons;

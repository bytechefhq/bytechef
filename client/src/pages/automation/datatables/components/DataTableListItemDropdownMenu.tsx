import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import EnvironmentPromotionDialogLoader from '@/ee/shared/components/environment-promotion/EnvironmentPromotionDialogLoader';
import PromoteToEnvironmentMenuItem from '@/ee/shared/components/environment-promotion/PromoteToEnvironmentMenuItem';
import useDataTableListItemDropdownMenu from '@/pages/automation/datatables/components/hooks/useDataTableListItemDropdownMenu';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {PromotionResourceType} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useQueryClient} from '@tanstack/react-query';
import {CopyPlusIcon, DownloadIcon, EditIcon, EllipsisVerticalIcon, Trash2Icon} from 'lucide-react';
import {useState} from 'react';

interface DataTableListItemDropdownMenuProps {
    baseName: string;
    dataTableId: string;
    targetListPath?: string;
}

const DataTableListItemDropdownMenu = ({
    baseName,
    dataTableId,
    targetListPath = '/automation/datatables',
}: DataTableListItemDropdownMenuProps) => {
    const [showPromotionDialog, setShowPromotionDialog] = useState(false);

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const canCreateDataTable = useHasWorkspaceScope(currentWorkspaceId, 'DATA_TABLE_CREATE');
    const canDeleteDataTable = useHasWorkspaceScope(currentWorkspaceId, 'DATA_TABLE_DELETE');
    const canEditDataTable = useHasWorkspaceScope(currentWorkspaceId, 'DATA_TABLE_EDIT');

    const {handleDeleteClick, handleDuplicateClick, handleExportCsvClick, handleRenameClick} =
        useDataTableListItemDropdownMenu({
            baseName,
            dataTableId,
        });

    const queryClient = useQueryClient();

    return (
        <>
            <DropdownMenu>
                <DropdownMenuTrigger asChild>
                    <Button aria-label="Table menu" icon={<EllipsisVerticalIcon />} size="icon" variant="ghost" />
                </DropdownMenuTrigger>

                <DropdownMenuContent align="end">
                    {canEditDataTable && (
                        <DropdownMenuItem icon={<EditIcon />} label="Rename" onClick={handleRenameClick} />
                    )}

                    {canCreateDataTable && (
                        <DropdownMenuItem icon={<CopyPlusIcon />} label="Duplicate" onClick={handleDuplicateClick} />
                    )}

                    <DropdownMenuItem icon={<DownloadIcon />} label="Export CSV" onClick={handleExportCsvClick} />

                    {canCreateDataTable && (
                        <PromoteToEnvironmentMenuItem onClick={() => setShowPromotionDialog(true)} />
                    )}

                    {canDeleteDataTable && (
                        <>
                            <DropdownMenuSeparator />

                            <DropdownMenuItem
                                icon={<Trash2Icon />}
                                label="Delete"
                                onClick={handleDeleteClick}
                                variant="destructive"
                            />
                        </>
                    )}
                </DropdownMenuContent>
            </DropdownMenu>

            {showPromotionDialog && (
                <EnvironmentPromotionDialogLoader
                    onClose={() => setShowPromotionDialog(false)}
                    onPromoted={() => {
                        void queryClient.invalidateQueries({queryKey: ['dataTables']});
                        void queryClient.invalidateQueries({queryKey: ['DataTableStorageUsage']});
                    }}
                    resourceType={PromotionResourceType.DataTable}
                    sourceEnvironmentId={Number(currentEnvironmentId)}
                    sourceId={dataTableId}
                    sourceName={baseName}
                    targetListPath={targetListPath}
                />
            )}
        </>
    );
};

export default DataTableListItemDropdownMenu;

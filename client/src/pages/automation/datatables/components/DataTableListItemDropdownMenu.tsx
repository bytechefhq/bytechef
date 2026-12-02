import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import useDataTableListItemDropdownMenu from '@/pages/automation/datatables/components/hooks/useDataTableListItemDropdownMenu';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import BetaBadge from '@/shared/components/BetaBadge';
import EEVersion from '@/shared/edition/EEVersion';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {PromotionResourceType, useEnvironmentsQuery} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useQueryClient} from '@tanstack/react-query';
import {CopyPlusIcon, DownloadIcon, EditIcon, EllipsisVerticalIcon, RocketIcon, Trash2Icon} from 'lucide-react';
import {Suspense, lazy, useState} from 'react';

const EnvironmentPromotionDialog = lazy(
    () => import('@/ee/shared/components/environment-promotion/EnvironmentPromotionDialog')
);

interface DataTableListItemDropdownMenuProps {
    baseName: string;
    dataTableId: string;
}

const DataTableListItemDropdownMenu = ({baseName, dataTableId}: DataTableListItemDropdownMenuProps) => {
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

    const environmentsQuery = useEnvironmentsQuery();

    const showPromoteToEnvironment = canEditDataTable && (environmentsQuery.data?.environments?.length ?? 0) >= 2;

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

                    {showPromoteToEnvironment && (
                        <EEVersion hidden={true}>
                            <DropdownMenuItem onClick={() => setShowPromotionDialog(true)}>
                                <RocketIcon />

                                <span>Promote to environment…</span>

                                <BetaBadge className="ml-auto" />
                            </DropdownMenuItem>
                        </EEVersion>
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
                <EEVersion hidden={true}>
                    <Suspense fallback={null}>
                        <EnvironmentPromotionDialog
                            onClose={() => setShowPromotionDialog(false)}
                            onPromoted={() => {
                                void queryClient.invalidateQueries({queryKey: ['dataTables']});
                                void queryClient.invalidateQueries({queryKey: ['DataTableStorageUsage']});
                            }}
                            resourceType={PromotionResourceType.DataTable}
                            sourceEnvironmentId={Number(currentEnvironmentId)}
                            sourceId={dataTableId}
                            sourceName={baseName}
                            targetListPath="/automation/datatables"
                        />
                    </Suspense>
                </EEVersion>
            )}
        </>
    );
};

export default DataTableListItemDropdownMenu;

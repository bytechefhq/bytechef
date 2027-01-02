import Button from '@/components/Button/Button';
import AiHubViewerLoading from '@/ee/pages/automation/ai-hub/AiHubViewerLoading';
import AiHubViewerMessage from '@/ee/pages/automation/ai-hub/AiHubViewerMessage';
import AddDataTableColumnDialog from '@/pages/automation/datatable/components/AddDataTableColumnDialog';
import DataTableGrid from '@/pages/automation/datatable/components/DataTableGrid';
import DeleteDataTableColumnDialog from '@/pages/automation/datatable/components/DeleteDataTableColumnDialog';
import DeleteDataTableRowsDialog from '@/pages/automation/datatable/components/DeleteDataTableRowsDialog';
import RenameDataTableColumnDialog from '@/pages/automation/datatable/components/RenameDataTableColumnDialog';
import useDataTableHeader from '@/pages/automation/datatable/hooks/useDataTableHeader';
import {formatDataTableFile, isDataTableFile} from '@/pages/automation/datatable/utils/formatDataTableFile';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {useDataTablesQuery} from '@/shared/middleware/graphql';
import {useDataTableRowsInfiniteQuery} from '@/shared/queries/automation/datatables.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {Trash2Icon} from 'lucide-react';
import {useMemo} from 'react';
import {type Column, DataGrid} from 'react-data-grid';

import 'react-data-grid/lib/styles.css';

interface AiHubDataTableViewerProps {
    dataTableId: string;
    environmentId: number;
}

type DataTableViewerRowType = Record<string, unknown> & {id: string};

const PAGE_SIZE = 100;

export function formatDataTableCellValue(value: unknown): string {
    if (value == null) {
        return '';
    }

    if (isDataTableFile(value)) {
        return formatDataTableFile(value);
    }

    if (typeof value === 'object') {
        return JSON.stringify(value);
    }

    return String(value);
}

const AiHubEditableDataTable = ({dataTableId}: {dataTableId: string}) => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const canEditDataTable = useHasWorkspaceScope(currentWorkspaceId, 'DATA_TABLE_EDIT');
    const {handleOpenDeleteRowsDialog, selectedRowsCount} = useDataTableHeader();

    return (
        <div className="flex size-full flex-col">
            {selectedRowsCount > 0 && canEditDataTable && (
                <div className="flex justify-end px-2 pt-2">
                    <Button
                        icon={<Trash2Icon />}
                        label={`Delete (${selectedRowsCount})`}
                        onClick={handleOpenDeleteRowsDialog}
                        size="sm"
                        variant="destructive"
                    />
                </div>
            )}

            <DataTableGrid className="grid min-h-0 flex-1 p-2" tableId={dataTableId} />

            <AddDataTableColumnDialog />

            <RenameDataTableColumnDialog />

            <DeleteDataTableColumnDialog />

            <DeleteDataTableRowsDialog />
        </div>
    );
};

const AiHubReadOnlyDataTable = ({dataTableId, environmentId}: AiHubDataTableViewerProps) => {
    const workspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {
        data: tablesData,
        error: tablesError,
        isLoading: tablesLoading,
    } = useDataTablesQuery(
        {environmentId: String(environmentId), workspaceId: String(workspaceId)},
        {enabled: workspaceId != null}
    );

    const dataTable = useMemo(
        () => tablesData?.dataTables?.find((tableItem) => tableItem.id === dataTableId),
        [dataTableId, tablesData]
    );

    const {
        data: pagesData,
        error: rowsError,
        fetchNextPage,
        hasNextPage,
        isFetchingNextPage,
        isLoading: rowsLoading,
    } = useDataTableRowsInfiniteQuery(
        {environmentId: String(environmentId), limit: PAGE_SIZE, tableId: dataTableId},
        {enabled: dataTable != null}
    );

    const columns = useMemo<Column<DataTableViewerRowType>[]>(
        () =>
            (dataTable?.columns ?? []).map((column) => ({
                key: column.name,
                name: column.name,
                renderCell: ({row}) => formatDataTableCellValue(row[column.name]),
                resizable: true,
            })),
        [dataTable?.columns]
    );

    const rows = useMemo<DataTableViewerRowType[]>(() => {
        const fetchedRows = pagesData?.pages.flatMap((page) => page.dataTableRowsPage.items) ?? [];

        return fetchedRows.map((row) => ({...(row.values as Record<string, unknown>), id: row.id}));
    }, [pagesData]);

    if (tablesError || rowsError) {
        return <AiHubViewerMessage message="Failed to load the data table." />;
    }

    if (tablesLoading || workspaceId == null) {
        return <AiHubViewerLoading label="Loading data table..." />;
    }

    if (dataTable == null) {
        return <AiHubViewerMessage message="This data table no longer exists. It may have been deleted." />;
    }

    if (rowsLoading) {
        return <AiHubViewerLoading label="Loading rows..." />;
    }

    if (columns.length === 0) {
        return <AiHubViewerMessage message="This data table has no columns yet." />;
    }

    return (
        <div className="flex size-full flex-col gap-2 p-2">
            <DataGrid
                aria-label={dataTable.baseName}
                className="min-h-0 flex-1"
                columns={columns}
                rowKeyGetter={(row) => row.id}
                rows={rows}
            />

            {hasNextPage && (
                <Button
                    className="self-center"
                    disabled={isFetchingNextPage}
                    label={isFetchingNextPage ? 'Loading...' : 'Load more rows'}
                    onClick={() => void fetchNextPage()}
                    size="sm"
                    variant="outline"
                />
            )}
        </div>
    );
};

const AiHubDataTableViewer = ({dataTableId, environmentId}: AiHubDataTableViewerProps) => {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    if (environmentId === currentEnvironmentId) {
        return <AiHubEditableDataTable dataTableId={dataTableId} />;
    }

    return <AiHubReadOnlyDataTable dataTableId={dataTableId} environmentId={environmentId} />;
};

export default AiHubDataTableViewer;

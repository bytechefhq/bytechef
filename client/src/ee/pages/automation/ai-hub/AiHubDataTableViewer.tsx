import Button from '@/components/Button/Button';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useDataTablesQuery} from '@/shared/middleware/graphql';
import {useDataTableRowsInfiniteQuery} from '@/shared/queries/automation/datatables.queries';
import {useMemo} from 'react';
import {type Column, DataGrid} from 'react-data-grid';

import 'react-data-grid/lib/styles.css';

interface AiHubDataTableViewerProps {
    dataTableId: string;
    environmentId: number;
}

type DataTableViewerRowType = Record<string, unknown> & {id: string};

const PAGE_SIZE = 100;

const ViewerMessage = ({message}: {message: string}) => (
    <div className="flex h-full items-center justify-center text-sm text-muted-foreground">{message}</div>
);

export function formatDataTableCellValue(value: unknown): string {
    if (value == null) {
        return '';
    }

    if (typeof value === 'object') {
        return JSON.stringify(value);
    }

    return String(value);
}

const AiHubDataTableViewer = ({dataTableId, environmentId}: AiHubDataTableViewerProps) => {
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
        return <ViewerMessage message="Failed to load the data table." />;
    }

    if (tablesLoading || workspaceId == null) {
        return <ViewerMessage message="Loading data table..." />;
    }

    if (dataTable == null) {
        return <ViewerMessage message="This data table no longer exists. It may have been deleted." />;
    }

    if (rowsLoading) {
        return <ViewerMessage message="Loading rows..." />;
    }

    if (columns.length === 0) {
        return <ViewerMessage message="This data table has no columns yet." />;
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

export default AiHubDataTableViewer;

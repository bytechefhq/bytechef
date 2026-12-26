import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {fireEvent, render, screen} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AiHubDataTableViewer, {formatDataTableCellValue} from '../AiHubDataTableViewer';

const hoisted = vi.hoisted(() => ({
    canEditDataTable: {value: true},
    handleOpenDeleteRowsDialog: vi.fn(),
    selectedRowsCount: {value: 0},
    useDataTableRowsInfiniteQuery: vi.fn(),
    useDataTablesQuery: vi.fn(),
}));

vi.mock('@/pages/automation/datatable/components/DataTableGrid', () => ({
    default: ({tableId}: {tableId: string}) => <div data-testid="editable-grid">{tableId}</div>,
}));

vi.mock('@/pages/automation/datatable/components/AddDataTableColumnDialog', () => ({
    default: () => <div data-testid="add-column-dialog" />,
}));

vi.mock('@/pages/automation/datatable/components/RenameDataTableColumnDialog', () => ({
    default: () => <div data-testid="rename-column-dialog" />,
}));

vi.mock('@/pages/automation/datatable/components/DeleteDataTableColumnDialog', () => ({
    default: () => <div data-testid="delete-column-dialog" />,
}));

vi.mock('@/pages/automation/datatable/components/DeleteDataTableRowsDialog', () => ({
    default: () => <div data-testid="delete-rows-dialog" />,
}));

vi.mock('@/pages/automation/datatable/hooks/useDataTableHeader', () => ({
    default: () => ({
        handleOpenDeleteRowsDialog: hoisted.handleOpenDeleteRowsDialog,
        selectedRowsCount: hoisted.selectedRowsCount.value,
    }),
}));

vi.mock('@/shared/hooks/useHasWorkspaceScope', () => ({
    useHasWorkspaceScope: () => hoisted.canEditDataTable.value,
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useDataTablesQuery: hoisted.useDataTablesQuery,
}));

vi.mock('@/shared/queries/automation/datatables.queries', () => ({
    useDataTableRowsInfiniteQuery: hoisted.useDataTableRowsInfiniteQuery,
}));

vi.mock('react-data-grid', () => ({
    DataGrid: ({
        columns,
        rows,
    }: {
        columns: {key: string; renderCell: (props: {row: Record<string, unknown>}) => string}[];
        rows: Record<string, unknown>[];
    }) => (
        <table>
            <tbody>
                {rows.map((row) => (
                    <tr key={String(row.id)}>
                        {columns.map((column) => (
                            <td key={column.key}>{column.renderCell({row})}</td>
                        ))}
                    </tr>
                ))}
            </tbody>
        </table>
    ),
}));

const ORDERS_TABLE = {
    baseName: 'orders',
    columns: [
        {id: 'c1', name: 'name', type: 'STRING'},
        {id: 'c2', name: 'total', type: 'NUMBER'},
    ],
    id: '5',
};

const rowsResult = (items: {id: string; values: Record<string, unknown>}[], hasNextPage = false) => ({
    data: {pages: [{dataTableRowsPage: {hasMore: hasNextPage, items, nextOffset: null}}]},
    error: null,
    fetchNextPage: vi.fn(),
    hasNextPage,
    isFetchingNextPage: false,
    isLoading: false,
});

describe('AiHubDataTableViewer', () => {
    beforeEach(() => {
        hoisted.useDataTablesQuery.mockReset();
        hoisted.useDataTableRowsInfiniteQuery.mockReset();

        hoisted.handleOpenDeleteRowsDialog.mockReset();
        hoisted.canEditDataTable.value = true;
        hoisted.selectedRowsCount.value = 0;

        environmentStore.setState({currentEnvironmentId: 9});
        useWorkspaceStore.setState({currentWorkspaceId: 3});

        hoisted.useDataTableRowsInfiniteQuery.mockReturnValue(rowsResult([]));
    });

    it('says the table no longer exists when the workspace has no table with that id', () => {
        hoisted.useDataTablesQuery.mockReturnValue({data: {dataTables: []}, error: null, isLoading: false});

        render(<AiHubDataTableViewer dataTableId="5" environmentId={1} />);

        expect(screen.getByText('This data table no longer exists. It may have been deleted.')).toBeInTheDocument();
        expect(hoisted.useDataTableRowsInfiniteQuery).toHaveBeenCalledWith(
            {environmentId: '1', limit: 100, tableId: '5'},
            {enabled: false}
        );
    });

    it('renders the rows of the table in the environment the tab was opened for', () => {
        hoisted.useDataTablesQuery.mockReturnValue({
            data: {dataTables: [ORDERS_TABLE]},
            error: null,
            isLoading: false,
        });
        hoisted.useDataTableRowsInfiniteQuery.mockReturnValue(
            rowsResult([
                {id: '9', values: {name: 'Ada', total: 12}},
                {id: '10', values: {name: 'Grace', total: null}},
            ])
        );

        render(<AiHubDataTableViewer dataTableId="5" environmentId={2} />);

        expect(hoisted.useDataTablesQuery).toHaveBeenCalledWith(
            {environmentId: '2', workspaceId: '3'},
            {enabled: true}
        );
        expect(screen.getByText('Ada')).toBeInTheDocument();
        expect(screen.getByText('12')).toBeInTheDocument();
        expect(screen.getByText('Grace')).toBeInTheDocument();
    });

    it('offers to load more rows when another page exists', () => {
        hoisted.useDataTablesQuery.mockReturnValue({
            data: {dataTables: [ORDERS_TABLE]},
            error: null,
            isLoading: false,
        });

        const result = rowsResult([{id: '9', values: {name: 'Ada', total: 12}}], true);

        hoisted.useDataTableRowsInfiniteQuery.mockReturnValue(result);

        render(<AiHubDataTableViewer dataTableId="5" environmentId={1} />);

        screen.getByRole('button', {name: 'Load more rows'}).click();

        expect(result.fetchNextPage).toHaveBeenCalledTimes(1);
    });

    it('offers the editable grid with its column and row dialogs in the current environment', () => {
        environmentStore.setState({currentEnvironmentId: 1});

        render(<AiHubDataTableViewer dataTableId="5" environmentId={1} />);

        expect(screen.getByTestId('editable-grid')).toHaveTextContent('5');
        expect(screen.getByTestId('add-column-dialog')).toBeInTheDocument();
        expect(screen.getByTestId('rename-column-dialog')).toBeInTheDocument();
        expect(screen.getByTestId('delete-column-dialog')).toBeInTheDocument();
        expect(screen.getByTestId('delete-rows-dialog')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: /delete/i})).not.toBeInTheDocument();
        expect(hoisted.useDataTablesQuery).not.toHaveBeenCalled();
    });

    it('offers to delete the selected rows in the editable grid', () => {
        environmentStore.setState({currentEnvironmentId: 1});

        hoisted.selectedRowsCount.value = 2;

        render(<AiHubDataTableViewer dataTableId="5" environmentId={1} />);

        fireEvent.click(screen.getByRole('button', {name: 'Delete (2)'}));

        expect(hoisted.handleOpenDeleteRowsDialog).toHaveBeenCalledTimes(1);
    });

    it('does not offer to delete the selected rows without the edit scope', () => {
        environmentStore.setState({currentEnvironmentId: 1});

        hoisted.canEditDataTable.value = false;
        hoisted.selectedRowsCount.value = 2;

        render(<AiHubDataTableViewer dataTableId="5" environmentId={1} />);

        expect(screen.getByTestId('editable-grid')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: /delete/i})).not.toBeInTheDocument();
    });

    it('stays read-only for a table opened in another environment', () => {
        hoisted.useDataTablesQuery.mockReturnValue({data: {dataTables: [ORDERS_TABLE]}, error: null, isLoading: false});

        render(<AiHubDataTableViewer dataTableId="5" environmentId={1} />);

        expect(screen.queryByTestId('editable-grid')).not.toBeInTheDocument();
    });

    it('shows the name and the size of a file', () => {
        hoisted.useDataTablesQuery.mockReturnValue({
            data: {dataTables: [{...ORDERS_TABLE, columns: [{id: 'c1', name: 'photo', type: 'FILE'}]}]},
            error: null,
            isLoading: false,
        });
        hoisted.useDataTableRowsInfiniteQuery.mockReturnValue(
            rowsResult([
                {
                    id: '9',
                    values: {photo: {id: 'f1', isPicture: true, name: 'cat.png', size: 2048, type: 'image/png'}},
                },
                {id: '10', values: {photo: null}},
            ])
        );

        render(<AiHubDataTableViewer dataTableId="5" environmentId={2} />);

        expect(screen.getAllByRole('cell').map((cell) => cell.textContent)).toEqual(['cat.png (2.0 KB)', '']);
    });

    it('formats empty and structured cell values for display', () => {
        expect(formatDataTableCellValue(null)).toBe('');
        expect(formatDataTableCellValue({id: 1})).toBe('{"id":1}');
        expect(formatDataTableCellValue(true)).toBe('true');
    });
});

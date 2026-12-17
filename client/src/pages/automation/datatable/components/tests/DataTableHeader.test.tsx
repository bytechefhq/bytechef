import {render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import DataTableHeader from '../DataTableHeader';

const hoisted = vi.hoisted(() => {
    return {
        mockHandleExportCsv: vi.fn(),
        mockHandleOpenDeleteDialog: vi.fn(),
        mockHandleOpenDeleteRowsDialog: vi.fn(),
        mockHandleOpenImportCsvDialog: vi.fn(),
        mockHandleOpenRenameDialog: vi.fn(),
        storeState: {
            dataTable: {baseName: 'TestTable', id: 'table-123'},
            listPath: '/automation/datatables',
            selectedRowsCount: 0,
        },
    };
});

const hoistedScope = vi.hoisted(() => ({
    grantedScopes: ['DATA_TABLE_CREATE', 'DATA_TABLE_DELETE', 'DATA_TABLE_EDIT'] as string[],
}));

vi.mock('@/shared/hooks/useHasWorkspaceScope', () => ({
    useHasWorkspaceScope: (_workspaceId: number | undefined, scope: string) =>
        hoistedScope.grantedScopes.includes(scope),
}));

vi.mock('../../hooks/useDataTableHeader', () => ({
    default: () => ({
        handleOpenDeleteRowsDialog: hoisted.mockHandleOpenDeleteRowsDialog,
        selectedRowsCount: hoisted.storeState.selectedRowsCount,
    }),
}));

vi.mock('../../hooks/useDataTablesListPath', () => ({
    default: () => hoisted.storeState.listPath,
}));

vi.mock('../../hooks/useDataTableActionsMenu', () => ({
    default: () => ({
        handleExportCsv: hoisted.mockHandleExportCsv,
        handleOpenDeleteDialog: hoisted.mockHandleOpenDeleteDialog,
        handleOpenImportCsvDialog: hoisted.mockHandleOpenImportCsvDialog,
        handleOpenRenameDialog: hoisted.mockHandleOpenRenameDialog,
    }),
}));

vi.mock('../../stores/useCurrentDataTableStore', () => ({
    useCurrentDataTableStore: () => ({
        dataTable: hoisted.storeState.dataTable,
    }),
}));

vi.mock('../DataTableActionsMenu', () => ({
    default: ({
        onDeleteTable,
        onExportCsv,
        onImportCsv,
        onRenameTable,
        tableId,
    }: {
        onDeleteTable: () => void;
        onExportCsv: () => void;
        onImportCsv: () => void;
        onRenameTable: () => void;
        tableId?: string;
    }) => (
        <div data-testid="actions-menu">
            <button data-testid="import-btn" onClick={onImportCsv}>
                Import Table
            </button>

            <button data-testid="export-btn" onClick={onExportCsv}>
                Export Table
            </button>

            <button data-testid="rename-btn" onClick={onRenameTable}>
                Rename Table
            </button>

            <button data-testid="delete-table-btn" onClick={onDeleteTable}>
                Delete Table
            </button>

            <span data-testid="table-id">{tableId}</span>
        </div>
    ),
}));

beforeEach(() => {
    hoistedScope.grantedScopes = ['DATA_TABLE_CREATE', 'DATA_TABLE_DELETE', 'DATA_TABLE_EDIT'];

    windowResizeObserver();
    hoisted.storeState.selectedRowsCount = 0;
    hoisted.storeState.dataTable = {baseName: 'TestTable', id: 'table-123'};
    hoisted.storeState.listPath = '/automation/datatables';
});

afterEach(() => {
    resetAll();
    vi.clearAllMocks();
});

const renderDataTableHeader = () =>
    render(
        <MemoryRouter>
            <DataTableHeader />
        </MemoryRouter>
    );

describe('DataTableHeader', () => {
    describe('rendering', () => {
        it('should render a breadcrumb link to the data tables list page', () => {
            renderDataTableHeader();

            expect(screen.getByRole('link', {name: 'Data Tables'})).toHaveAttribute('href', '/automation/datatables');
        });

        it('should link the breadcrumb to the redesigned list behind the flag', () => {
            hoisted.storeState.listPath = '/automation/datatables2';

            renderDataTableHeader();

            expect(screen.getByRole('link', {name: 'Data Tables'})).toHaveAttribute('href', '/automation/datatables2');
        });

        it('should render the table name', () => {
            renderDataTableHeader();

            expect(screen.getByText('TestTable')).toBeInTheDocument();
        });

        it('should render the actions menu', () => {
            renderDataTableHeader();

            expect(screen.getByTestId('actions-menu')).toBeInTheDocument();
        });

        it('should pass correct tableId to actions menu', () => {
            renderDataTableHeader();

            expect(screen.getByTestId('table-id')).toHaveTextContent('table-123');
        });
    });

    describe('delete rows button', () => {
        it('should not render delete rows button when no rows are selected', () => {
            hoisted.storeState.selectedRowsCount = 0;

            renderDataTableHeader();

            // The delete rows button should not be present when no rows are selected
            // We check that no button with "Delete (" pattern exists (the rows delete button)
            expect(screen.queryByRole('button', {name: /Delete \(/i})).not.toBeInTheDocument();
        });

        it('should render delete rows button when rows are selected', () => {
            hoisted.storeState.selectedRowsCount = 5;

            renderDataTableHeader();

            expect(screen.getByRole('button', {name: /Delete \(5\)/i})).toBeInTheDocument();
        });

        it('should hide delete rows button without DATA_TABLE_EDIT', () => {
            hoistedScope.grantedScopes = [];
            hoisted.storeState.selectedRowsCount = 5;

            renderDataTableHeader();

            expect(screen.queryByRole('button', {name: /Delete \(5\)/i})).not.toBeInTheDocument();
        });

        it('should show correct count in delete button', () => {
            hoisted.storeState.selectedRowsCount = 10;

            renderDataTableHeader();

            expect(screen.getByText(/Delete \(10\)/i)).toBeInTheDocument();
        });

        it('should call handleOpenDeleteRowsDialog when delete button is clicked', async () => {
            const user = userEvent.setup();
            hoisted.storeState.selectedRowsCount = 3;

            renderDataTableHeader();

            const deleteButton = screen.getByRole('button', {name: /Delete \(3\)/i});

            await user.click(deleteButton);

            expect(hoisted.mockHandleOpenDeleteRowsDialog).toHaveBeenCalledTimes(1);
        });
    });

    describe('actions menu handlers', () => {
        it('should call handleOpenImportCsvDialog when import is clicked', async () => {
            const user = userEvent.setup();

            renderDataTableHeader();

            const importBtn = screen.getByTestId('import-btn');

            await user.click(importBtn);

            expect(hoisted.mockHandleOpenImportCsvDialog).toHaveBeenCalledTimes(1);
        });

        it('should call handleExportCsv when export is clicked', async () => {
            const user = userEvent.setup();

            renderDataTableHeader();

            const exportBtn = screen.getByTestId('export-btn');

            await user.click(exportBtn);

            expect(hoisted.mockHandleExportCsv).toHaveBeenCalledTimes(1);
        });

        it('should call handleOpenRenameDialog when rename is clicked', async () => {
            const user = userEvent.setup();

            renderDataTableHeader();

            const renameBtn = screen.getByTestId('rename-btn');

            await user.click(renameBtn);

            expect(hoisted.mockHandleOpenRenameDialog).toHaveBeenCalledTimes(1);
        });

        it('should call handleOpenDeleteDialog when delete table is clicked', async () => {
            const user = userEvent.setup();

            renderDataTableHeader();

            const deleteBtn = screen.getByTestId('delete-table-btn');

            await user.click(deleteBtn);

            expect(hoisted.mockHandleOpenDeleteDialog).toHaveBeenCalledTimes(1);
        });
    });
});

import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {render, screen, userEvent, within} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {ReactNode} from 'react';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import DataTables2 from '../DataTables2';

const TABLES = [
    {
        baseName: 'orders',
        columns: [{id: 'c1'}, {id: 'c2'}, {id: 'c3'}],
        description: 'Every order we shipped',
        id: '1',
        lastModifiedDate: Date.parse('2026-04-01T10:00:00Z'),
    },
    {
        baseName: 'customers',
        columns: [{id: 'c4'}],
        id: '2',
        lastModifiedDate: Date.parse('2026-03-01T10:00:00Z'),
    },
    {
        baseName: 'settings',
        columns: [{id: 'c5'}, {id: 'c6'}],
        id: '3',
        lastModifiedDate: Date.parse('2026-02-01T10:00:00Z'),
    },
];

const hoisted = vi.hoisted(() => ({
    dataTablesState: {} as Record<string, unknown>,
    sidebarState: {} as Record<string, unknown>,
}));

vi.mock('@/pages/automation/datatables/components/hooks/useDataTables', () => ({
    default: () => hoisted.dataTablesState,
}));

vi.mock('@/pages/automation/datatables/components/hooks/useDataTablesLeftSidebarNav', () => ({
    default: () => hoisted.sidebarState,
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<object>()),
    useDataTableStorageUsageQuery: () => ({data: undefined}),
}));

vi.mock('@/pages/automation/datatables/components/CreateDataTableDialog', () => ({
    default: ({claimsCreateIntent, trigger}: {claimsCreateIntent?: boolean; trigger?: ReactNode}) => (
        <span data-claims-create-intent={String(Boolean(claimsCreateIntent))}>{trigger}</span>
    ),
}));

vi.mock('@/pages/automation/datatables/components/DataTableListItemDropdownMenu', () => ({
    default: () => null,
}));

vi.mock('@/pages/automation/datatables/components/DataTableListItemTagList', () => ({
    default: () => null,
}));

vi.mock('@/pages/automation/datatable/components/DeleteDataTableAlertDialog', () => ({default: () => null}));

vi.mock('@/pages/automation/datatables/components/DataTableFileUsage', () => ({
    default: () => <p>Files: 2 KB used</p>,
}));

vi.mock('@/pages/automation/datatables/components/DuplicateDataTableDialog', () => ({default: () => null}));

vi.mock('@/pages/automation/datatables/components/RenameDataTableDialog', () => ({default: () => null}));

vi.mock('@/shared/layout/LayoutContainer', () => ({
    default: ({
        children,
        header,
        leftSidebarBody,
        leftSidebarHidden,
    }: {
        children: ReactNode;
        header: ReactNode;
        leftSidebarBody?: ReactNode;
        leftSidebarHidden?: boolean;
    }) => (
        <div data-left-sidebar-hidden={String(!!leftSidebarHidden)} data-testid="layout-container">
            {header}

            <nav aria-label="Sidebar">{leftSidebarBody}</nav>

            {children}
        </div>
    ),
}));

const renderPage = (initialEntry = '/automation/datatables2') =>
    render(
        <QueryClientProvider client={new QueryClient({defaultOptions: {queries: {retry: false}}})}>
            <TooltipProvider>
                <MemoryRouter initialEntries={[initialEntry]}>
                    <Routes>
                        <Route element={<DataTables2 />} path="/automation/datatables2" />

                        <Route element={<p>Table page</p>} path="/automation/datatables/:id" />
                    </Routes>
                </MemoryRouter>
            </TooltipProvider>
        </QueryClientProvider>
    );

const getRowIds = () =>
    within(screen.getByRole('list', {name: 'Data tables'}))
        .getAllByRole('listitem')
        .map((row) => row.getAttribute('data-table-id'));

describe('DataTables2', () => {
    beforeEach(() => {
        hoisted.dataTablesState = {
            allTags: [{id: '7', name: 'finance'}],
            error: null,
            filteredTables: TABLES,
            isLoading: false,
            tables: TABLES,
            tagId: undefined,
            tagsByTableData: [],
        };
        hoisted.sidebarState = {isLoading: false, tagId: null, tags: [{id: '7', name: 'finance'}]};
    });

    it('lets the header create dialog claim the create data table command', () => {
        renderPage();

        expect(screen.getByRole('button', {name: 'New Table'}).parentElement).toHaveAttribute(
            'data-claims-create-intent',
            'true'
        );
    });

    it('lets the empty state create dialog claim the create data table command', () => {
        hoisted.dataTablesState = {...hoisted.dataTablesState, filteredTables: [], tables: []};

        renderPage();

        expect(screen.getByRole('button', {name: 'Create Table'}).parentElement).toHaveAttribute(
            'data-claims-create-intent',
            'true'
        );
    });

    it('lists the tables by name with their columns counted', () => {
        renderPage();

        expect(screen.getByRole('heading', {name: /All data tables/})).toHaveTextContent('3');
        expect(getRowIds()).toEqual(['2', '1', '3']);
        expect(screen.getByText('3 columns')).toBeInTheDocument();
        expect(screen.getByText('1 column')).toBeInTheDocument();
    });

    it('shows the space used by files once the tables are there', () => {
        hoisted.dataTablesState.isLoading = true;

        const {unmount} = renderPage();

        expect(screen.queryByText('Files: 2 KB used')).not.toBeInTheDocument();

        unmount();

        hoisted.dataTablesState.isLoading = false;

        renderPage();

        expect(screen.getByText('Files: 2 KB used')).toBeInTheDocument();
    });

    it('sorts by the number of columns from the column header', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: /^Columns: sort/}));

        expect(getRowIds()).toEqual(['1', '3', '2']);
    });

    it('links a table name to its page and opens it when the row is clicked', async () => {
        renderPage();

        expect(screen.getByRole('link', {name: 'orders'})).toHaveAttribute('href', '/automation/datatables/1');

        await userEvent.click(screen.getByText('2 columns'));

        expect(screen.getByText('Table page')).toBeInTheDocument();
    });

    it('offers sorting and search, but no status filter, in the header', () => {
        renderPage();

        const header = screen.getByRole('searchbox', {name: 'Search data tables'}).closest('header');

        expect(header).not.toBeNull();
        expect(within(header!).getByRole('button', {name: /^Sort by Name/})).toBeInTheDocument();
        expect(within(header!).getByRole('button', {name: 'New Table'})).toBeInTheDocument();
    });

    it('lets the sidebar go back to every table from a tag', () => {
        renderPage('/automation/datatables2?tagId=7');

        const sidebar = screen.getByRole('navigation', {name: 'Sidebar'});

        expect(within(sidebar).getByRole('link', {name: 'All Tables'})).toHaveAttribute(
            'href',
            '/automation/datatables2'
        );
        expect(within(sidebar).getByRole('link', {name: /finance/})).toHaveAttribute(
            'href',
            '/automation/datatables2?tagId=7'
        );
    });

    it('titles the page with the tag chosen in the sidebar', () => {
        hoisted.dataTablesState.tagId = '7';

        renderPage('/automation/datatables2?tagId=7');

        expect(screen.getByRole('heading', {name: /Tagged “finance”/})).toBeInTheDocument();
    });

    it('shows header and list placeholders instead of loading dots while loading', () => {
        hoisted.dataTablesState.isLoading = true;
        hoisted.dataTablesState.tables = [];
        hoisted.dataTablesState.filteredTables = [];

        renderPage();

        expect(screen.getByTestId('list-header-skeleton')).toBeInTheDocument();
        expect(screen.getByLabelText('Loading data tables')).toHaveAttribute('aria-busy', 'true');
    });

    it('hides the sidebar and offers the first table when there are none', () => {
        hoisted.dataTablesState.tables = [];
        hoisted.dataTablesState.filteredTables = [];

        renderPage();

        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'true');
        expect(screen.getByText('Create your first data table')).toBeInTheDocument();
    });

    it('tells a tag that matched nothing apart from a first run', () => {
        hoisted.dataTablesState.tagId = '7';
        hoisted.dataTablesState.filteredTables = [];

        renderPage('/automation/datatables2?tagId=7');

        expect(screen.getByText('No matching data tables')).toBeInTheDocument();
        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'false');
    });
});

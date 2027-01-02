import {ColumnType} from '@/shared/middleware/graphql';
import {GraphQLHttpError, GraphQLResponseError} from '@/shared/middleware/graphqlFetcher';
import {
    fireEvent,
    mockScrollIntoView,
    render,
    resetAll,
    screen,
    userEvent,
    waitFor,
    windowResizeObserver,
} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import DataTableGrid from '../DataTableGrid';

const PHOTO = {id: 'f1', isPicture: true, name: 'holiday.png', size: 12_700, type: 'image/png'};

const hoisted = vi.hoisted(() => ({
    downloadDataTableFile: vi.fn(),
    grantedScopes: [] as string[],
    rowsQueryResult: {} as Record<string, unknown>,
    tablesQueryResult: {} as Record<string, unknown>,
    toastError: vi.fn(),
    updateRowMutate: vi.fn(),
}));

vi.mock('sonner', () => ({toast: {error: hoisted.toastError}}));

vi.mock('../../utils/downloadDataTableFile', () => ({default: hoisted.downloadDataTableFile}));

vi.mock('@/shared/hooks/useHasWorkspaceScope', () => ({
    useHasWorkspaceScope: (_workspaceId: number | undefined, scope: string) => hoisted.grantedScopes.includes(scope),
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: {currentWorkspaceId: number}) => number) =>
        selector({currentWorkspaceId: 1049}),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: (selector: (state: {currentEnvironmentId: number}) => number) =>
        selector({currentEnvironmentId: 2}),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useDataTablesQuery: () => hoisted.tablesQueryResult,
    useInsertDataTableRowMutation: () => ({mutate: vi.fn()}),
    useUpdateDataTableRowMutation: () => ({mutate: hoisted.updateRowMutate, mutateAsync: hoisted.updateRowMutate}),
}));

vi.mock('@/shared/queries/automation/datatables.queries', () => ({
    useDataTableRowsInfiniteQuery: () => hoisted.rowsQueryResult,
}));

const createRowsQueryResult = (photo: unknown) => ({
    data: {
        pages: [
            {
                dataTableRowsPage: {
                    items: [
                        {id: 'row-1', values: {photo, title: 'first'}},
                        {id: 'row-2', values: {photo: null, title: 'second'}},
                    ],
                },
            },
        ],
    },
    error: null,
    fetchNextPage: vi.fn(),
    hasNextPage: false,
    isFetchingNextPage: false,
    isLoading: false,
});

const getFileButton = () => screen.getByRole('button', {name: /holiday\.png/});

const getFileCell = () => screen.getByTitle('holiday.png').closest<HTMLElement>('[role="gridcell"]')!;

const openFile = async () => {
    await userEvent.click(getFileButton());

    await screen.findByRole('button', {name: 'Save'});
};

beforeEach(() => {
    windowResizeObserver();
    mockScrollIntoView();

    vi.spyOn(Element.prototype, 'clientHeight', 'get').mockReturnValue(800);
    vi.spyOn(Element.prototype, 'clientWidth', 'get').mockReturnValue(1000);

    hoisted.grantedScopes = ['DATA_TABLE_EDIT'];
    hoisted.downloadDataTableFile.mockResolvedValue(undefined);
    hoisted.updateRowMutate.mockResolvedValue(undefined);
    hoisted.rowsQueryResult = createRowsQueryResult(PHOTO);
    hoisted.tablesQueryResult = {
        data: {
            dataTables: [
                {
                    baseName: 'albums',
                    columns: [
                        {id: 'column-1', name: 'title', type: ColumnType.String},
                        {id: 'column-2', name: 'photo', type: ColumnType.File},
                    ],
                    id: '7',
                },
            ],
        },
        error: null,
        isLoading: false,
    };
});

afterEach(() => {
    resetAll();
    vi.restoreAllMocks();
});

describe('DataTableGrid with a file column', () => {
    it('shows name and size of a file and nothing for empty and new rows', () => {
        render(<DataTableGrid tableId="7" />);

        expect(getFileButton()).toHaveTextContent('holiday.png');
        expect(getFileButton()).toHaveTextContent('12 KB');
        expect(screen.getByTitle('holiday.png')).toHaveClass('truncate');
        expect(screen.queryByText('[object Object]')).not.toBeInTheDocument();
        expect(document.querySelectorAll('[aria-haspopup="dialog"]')).toHaveLength(1);
    });

    it('saves the file from a read-only grid without offering to remove it', async () => {
        hoisted.grantedScopes = [];

        render(<DataTableGrid tableId="7" />);

        await openFile();

        expect(screen.queryByRole('button', {name: 'Remove'})).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(hoisted.downloadDataTableFile).toHaveBeenCalledWith({
            columnName: 'photo',
            dataTableId: '7',
            environmentId: '2',
            fileName: 'holiday.png',
            rowId: 'row-1',
        });
        expect(hoisted.toastError).not.toHaveBeenCalled();
    });

    it('shows one toast when the file cannot be saved', async () => {
        hoisted.downloadDataTableFile.mockRejectedValue(new Error('The file is no longer there.'));

        render(<DataTableGrid tableId="7" />);

        await openFile();
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => expect(hoisted.toastError).toHaveBeenCalledTimes(1));

        expect(hoisted.toastError).toHaveBeenCalledWith('The file is no longer there.');
    });

    it('clears only the file cell, and only after a confirmation', async () => {
        render(<DataTableGrid tableId="7" />);

        await openFile();
        await userEvent.click(screen.getByRole('button', {name: 'Remove'}));

        expect(screen.getByRole('alertdialog', {name: 'Remove file'})).toHaveTextContent('holiday.png');
        expect(hoisted.updateRowMutate).not.toHaveBeenCalled();

        await userEvent.click(screen.getByRole('button', {name: 'Remove'}));

        expect(hoisted.updateRowMutate).toHaveBeenCalledTimes(1);
        expect(hoisted.updateRowMutate).toHaveBeenCalledWith({
            input: {environmentId: '2', id: 'row-1', tableId: '7', values: {photo: null}},
        });
        expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
    });

    it('keeps the file when the confirmation is cancelled and returns to the cell', async () => {
        render(<DataTableGrid tableId="7" />);

        await openFile();
        await userEvent.click(screen.getByRole('button', {name: 'Remove'}));
        await userEvent.click(screen.getByRole('button', {name: 'Cancel'}));

        expect(hoisted.updateRowMutate).not.toHaveBeenCalled();
        await waitFor(() => expect(getFileButton()).toHaveFocus());
    });

    it('opens, moves through and closes the popover by keyboard', async () => {
        render(<DataTableGrid tableId="7" />);

        await userEvent.click(screen.getByText('first'));
        await userEvent.keyboard('{ArrowRight}');

        expect(getFileButton()).toHaveFocus();

        await userEvent.keyboard('{Enter}');

        await waitFor(() => expect(screen.getByRole('button', {name: 'Save'})).toHaveFocus());

        await userEvent.keyboard('{Tab}');

        expect(screen.getByRole('button', {name: 'Remove'})).toHaveFocus();

        await userEvent.keyboard('{Escape}');

        await waitFor(() => expect(screen.queryByRole('button', {name: 'Save'})).not.toBeInTheDocument());
        await waitFor(() => expect(getFileButton()).toHaveFocus());

        await userEvent.keyboard('{ArrowLeft}');

        expect(screen.getByText('first').closest('[role="gridcell"]')).toHaveFocus();
    });

    it('keeps the popover open when another row is hovered', async () => {
        render(<DataTableGrid tableId="7" />);

        await openFile();

        fireEvent.mouseEnter(screen.getByTitle('Row 2'));

        expect(screen.getByRole('checkbox', {name: 'Select row 2'})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Save'})).toBeInTheDocument();
    });

    it('leaves the focus on the cell when its file is gone', async () => {
        const {rerender} = render(<DataTableGrid tableId="7" />);

        await openFile();
        await userEvent.click(screen.getByRole('button', {name: 'Remove'}));

        const fileCell = getFileCell();

        await userEvent.click(screen.getByRole('button', {name: 'Remove'}));

        await waitFor(() => expect(getFileButton()).toHaveFocus());

        hoisted.rowsQueryResult = createRowsQueryResult(null);

        rerender(<DataTableGrid tableId="7" />);

        await waitFor(() => expect(fileCell).toHaveFocus());

        expect(fileCell).toHaveAttribute('tabindex', '0');
    });

    it('closes the confirmation when the cell gets another file', async () => {
        const {rerender} = render(<DataTableGrid tableId="7" />);

        await openFile();
        await userEvent.click(screen.getByRole('button', {name: 'Remove'}));

        hoisted.rowsQueryResult = createRowsQueryResult({...PHOTO, id: 'f2', name: 'other.png'});

        rerender(<DataTableGrid tableId="7" />);

        await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument());
        await waitFor(() => expect(screen.getByRole('button', {name: /other\.png/})).toHaveFocus());

        expect(hoisted.updateRowMutate).not.toHaveBeenCalled();
    });

    it('closes the popover when the cell gets another file', async () => {
        const {rerender} = render(<DataTableGrid tableId="7" />);

        await openFile();

        hoisted.rowsQueryResult = createRowsQueryResult({...PHOTO, id: 'f2'});

        rerender(<DataTableGrid tableId="7" />);

        await waitFor(() => expect(screen.queryByRole('button', {name: 'Save'})).not.toBeInTheDocument());
    });

    it.each(['popover', 'confirmation'])(
        'does not reopen the %s when a file returns to an emptied cell',
        async (view) => {
            const {rerender} = render(<DataTableGrid tableId="7" />);

            await openFile();

            const fileCell = getFileCell();

            if (view === 'confirmation') {
                await userEvent.click(screen.getByRole('button', {name: 'Remove'}));
            }

            hoisted.rowsQueryResult = createRowsQueryResult(null);

            rerender(<DataTableGrid tableId="7" />);

            await waitFor(() => expect(fileCell).toHaveFocus());

            hoisted.rowsQueryResult = createRowsQueryResult(PHOTO);

            rerender(<DataTableGrid tableId="7" />);

            expect(getFileButton()).toHaveAttribute('aria-expanded', 'false');
            expect(screen.queryByRole('button', {name: 'Save'})).not.toBeInTheDocument();
            expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
        }
    );

    it('does not move the focus to the cell after a failed remove', async () => {
        hoisted.updateRowMutate.mockRejectedValue(new Error('refused'));

        const {rerender} = render(<DataTableGrid tableId="7" />);

        await openFile();
        await userEvent.click(screen.getByRole('button', {name: 'Remove'}));

        const fileCell = getFileCell();

        await userEvent.click(screen.getByRole('button', {name: 'Remove'}));
        await waitFor(() => expect(getFileButton()).toHaveFocus());

        getFileButton().blur();

        hoisted.rowsQueryResult = createRowsQueryResult(null);

        rerender(<DataTableGrid tableId="7" />);

        expect(fileCell).not.toHaveFocus();
    });

    it('starts no second download while one is running', async () => {
        let finishDownload: () => void = () => {};

        hoisted.downloadDataTableFile.mockImplementation(
            () =>
                new Promise<void>((resolve) => {
                    finishDownload = resolve;
                })
        );

        render(<DataTableGrid tableId="7" />);

        await openFile();
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));
        await waitFor(() => expect(screen.queryByRole('button', {name: 'Save'})).not.toBeInTheDocument());

        await openFile();

        expect(screen.getByRole('button', {name: 'Save'})).toBeDisabled();

        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(hoisted.downloadDataTableFile).toHaveBeenCalledTimes(1);

        finishDownload();

        await waitFor(() => expect(screen.getByRole('button', {name: 'Save'})).toBeEnabled());
    });

    it.each([
        [0, 'empty.txt0 B', 'empty.txt (0 B)'],
        [null, 'empty.txt', 'empty.txt'],
        [undefined, 'empty.txt', 'empty.txt'],
    ])('shows a file with the size %s', async (size, cellText, popoverName) => {
        hoisted.rowsQueryResult = createRowsQueryResult({...PHOTO, name: 'empty.txt', size});

        render(<DataTableGrid tableId="7" />);

        const fileButton = screen.getByRole('button', {name: /empty\.txt/});

        expect(fileButton.textContent).toBe(cellText);

        await userEvent.click(fileButton);

        expect(await screen.findByRole('dialog', {name: popoverName})).toBeInTheDocument();
    });

    it('does not take an object with only a name for a file', () => {
        hoisted.rowsQueryResult = createRowsQueryResult({name: 'holiday.png'});

        render(<DataTableGrid tableId="7" />);

        expect(screen.queryByRole('button', {name: /holiday\.png/})).not.toBeInTheDocument();
    });

    it('keeps the file on screen when it could not be removed', async () => {
        hoisted.updateRowMutate.mockRejectedValue(new Error('refused'));

        render(<DataTableGrid tableId="7" />);

        await openFile();
        await userEvent.click(screen.getByRole('button', {name: 'Remove'}));
        await userEvent.click(screen.getByRole('button', {name: 'Remove'}));

        expect(hoisted.updateRowMutate).toHaveBeenCalledTimes(1);
        expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
        expect(getFileButton()).toBeInTheDocument();
    });

    it('shows one toast when the server cannot be reached to remove the file', async () => {
        hoisted.updateRowMutate.mockRejectedValue(new TypeError('Failed to fetch'));

        render(<DataTableGrid tableId="7" />);

        await openFile();
        await userEvent.click(screen.getByRole('button', {name: 'Remove'}));
        await userEvent.click(screen.getByRole('button', {name: 'Remove'}));

        await waitFor(() => expect(hoisted.toastError).toHaveBeenCalledTimes(1));

        expect(hoisted.toastError).toHaveBeenCalledWith('The file could not be removed. Please try again.');
    });

    it.each([new GraphQLResponseError('The row is gone'), new GraphQLHttpError(500)])(
        'leaves the toast of $name to the global handler when the file cannot be removed',
        async (error) => {
            hoisted.updateRowMutate.mockRejectedValue(error);

            render(<DataTableGrid tableId="7" />);

            await openFile();
            await userEvent.click(screen.getByRole('button', {name: 'Remove'}));
            await userEvent.click(screen.getByRole('button', {name: 'Remove'}));

            await waitFor(() => expect(getFileButton()).toHaveFocus());

            expect(hoisted.updateRowMutate).toHaveBeenCalledTimes(1);
            expect(hoisted.toastError).not.toHaveBeenCalled();
        }
    );

    describe('with files in several rows and columns', () => {
        beforeEach(() => {
            hoisted.tablesQueryResult = {
                data: {
                    dataTables: [
                        {
                            baseName: 'albums',
                            columns: [
                                {id: 'column-1', name: 'photo', type: ColumnType.File},
                                {id: 'column-2', name: 'contract', type: ColumnType.File},
                            ],
                            id: '7',
                        },
                    ],
                },
                error: null,
                isLoading: false,
            };

            const items = ['row-1', 'row-2'].map((rowId) => ({
                id: rowId,
                values: {
                    contract: {...PHOTO, id: `${rowId}-contract`, name: `${rowId}-contract.pdf`},
                    photo: {...PHOTO, id: `${rowId}-photo`, name: `${rowId}-photo.png`},
                },
            }));

            hoisted.rowsQueryResult = {
                ...createRowsQueryResult(null),
                data: {pages: [{dataTableRowsPage: {items}}]},
            };
        });

        it('saves the file of the chosen row and column', async () => {
            render(<DataTableGrid tableId="7" />);

            await userEvent.click(screen.getByRole('button', {name: /row-2-contract\.pdf/}));
            await userEvent.click(await screen.findByRole('button', {name: 'Save'}));

            expect(hoisted.downloadDataTableFile).toHaveBeenCalledTimes(1);
            expect(hoisted.downloadDataTableFile).toHaveBeenCalledWith({
                columnName: 'contract',
                dataTableId: '7',
                environmentId: '2',
                fileName: 'row-2-contract.pdf',
                rowId: 'row-2',
            });
        });

        it('removes the file of the chosen row and column only', async () => {
            render(<DataTableGrid tableId="7" />);

            await userEvent.click(screen.getByRole('button', {name: /row-2-contract\.pdf/}));
            await userEvent.click(await screen.findByRole('button', {name: 'Remove'}));

            expect(screen.getByRole('alertdialog')).toHaveTextContent('row-2-contract.pdf');

            await userEvent.click(screen.getByRole('button', {name: 'Remove'}));

            expect(hoisted.updateRowMutate).toHaveBeenCalledTimes(1);
            expect(hoisted.updateRowMutate).toHaveBeenCalledWith({
                input: {environmentId: '2', id: 'row-2', tableId: '7', values: {contract: null}},
            });
        });
    });
});

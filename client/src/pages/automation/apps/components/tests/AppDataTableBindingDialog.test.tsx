import Button from '@/components/Button/Button';
import {
    mockScrollIntoView,
    render,
    screen,
    stubMutation,
    userEvent,
    waitFor,
    windowResizeObserver,
} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AppDataTableBindingDialog from '../AppDataTableBindingDialog';

vi.mock('@/shared/middleware/graphql', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql')),
    useAppDataTablesQuery: vi.fn(() => ({
        data: {
            appDataTables: [
                {
                    dataTableId: '31',
                    key: 'requests',
                    operations: ['READ'],
                    ownerColumn: null,
                    serverSetValues: [],
                    writableColumns: [],
                },
            ],
        },
        isLoading: false,
    })),
    useBindAppDataTableMutation: vi.fn(),
    useDataTablesQuery: vi.fn(() => ({
        data: {
            dataTables: [
                {
                    baseName: 'Equipment requests',
                    columns: [
                        {id: '1', link: null, name: 'item', type: 'STRING'},
                        {id: '2', link: null, name: 'reason', type: 'STRING'},
                        {id: '3', link: null, name: 'requester', type: 'STRING'},
                        {id: '4', link: null, name: 'status', type: 'STRING'},
                        {id: '5', link: null, name: 'submitted', type: 'DATE_TIME'},
                        {id: '6', link: null, name: 'quantity', type: 'INTEGER'},
                        {id: '7', link: null, name: 'cost', type: 'NUMBER'},
                    ],
                    id: '31',
                },
                {
                    baseName: 'Orders',
                    columns: [
                        {
                            id: '8',
                            link: {
                                displayColumnName: 'name',
                                onDelete: 'SET_NULL',
                                targetDataTableId: '33',
                                targetDataTableName: 'Customers',
                            },
                            name: 'customer',
                            type: 'LINK',
                        },
                    ],
                    id: '32',
                },
            ],
        },
        isLoading: false,
    })),
}));

const {useAppDataTablesQuery, useBindAppDataTableMutation, useDataTablesQuery} =
    await import('@/shared/middleware/graphql');

const bindMutation = stubMutation(vi.mocked(useBindAppDataTableMutation));

const renderDialog = async () => {
    render(
        <AppDataTableBindingDialog
            appInstanceId="9"
            environmentId="0"
            triggerNode={<Button label="Bind Data Table" />}
            workspaceId="7"
        />
    );

    await userEvent.click(screen.getByRole('button', {name: 'Bind Data Table'}));
};

const chooseOption = async (comboboxName: string, optionName: string) => {
    await userEvent.click(screen.getByRole('combobox', {name: comboboxName}));
    await userEvent.click(await screen.findByRole('option', {name: optionName}));
};

const fillKeyAndTable = async () => {
    await userEvent.type(screen.getByLabelText('Table key'), 'requests');
    await userEvent.click(screen.getByRole('combobox', {name: 'Data table'}));
    await userEvent.click(await screen.findByText('Equipment requests'));
};

describe('AppDataTableBindingDialog', () => {
    beforeEach(() => {
        vi.clearAllMocks();
        windowResizeObserver();
        mockScrollIntoView();

        if (!Element.prototype.hasPointerCapture) {
            Element.prototype.hasPointerCapture = vi.fn(() => false);
            Element.prototype.setPointerCapture = vi.fn();
            Element.prototype.releasePointerCapture = vi.fn();
        }
    });

    it('reads the tables of the instance workspace and environment and offers none with a link column', async () => {
        await renderDialog();

        expect(vi.mocked(useDataTablesQuery)).toHaveBeenCalledWith(
            {environmentId: '0', workspaceId: '7'},
            {enabled: true}
        );

        await userEvent.click(screen.getByRole('combobox', {name: 'Data table'}));

        expect(await screen.findByText('Equipment requests')).toBeInTheDocument();
        expect(screen.queryByText('Orders')).not.toBeInTheDocument();
    });

    it('does not submit with the owner column also marked writable', async () => {
        await renderDialog();
        await fillKeyAndTable();

        await userEvent.click(screen.getByRole('checkbox', {name: 'Read'}));
        await chooseOption('Owner column', 'requester');
        await userEvent.click(screen.getByRole('checkbox', {name: 'requester'}));
        await userEvent.click(screen.getByRole('button', {name: 'Bind'}));

        expect(await screen.findByText('The owner column cannot be writable.')).toBeInTheDocument();
        expect(bindMutation.mutate).not.toHaveBeenCalled();
    });

    it('does not submit a server-set value for a writable column', async () => {
        await renderDialog();
        await fillKeyAndTable();

        await userEvent.click(screen.getByRole('checkbox', {name: 'Create'}));
        await userEvent.click(screen.getByRole('checkbox', {name: 'status'}));
        await userEvent.click(screen.getByRole('button', {name: 'Add Server-set Value'}));
        await chooseOption('Column of server-set value 1', 'status');
        await userEvent.click(screen.getByRole('button', {name: 'Bind'}));

        expect(await screen.findByText('A writable column cannot have a server-set value.')).toBeInTheDocument();
        expect(bindMutation.mutate).not.toHaveBeenCalled();
    });

    it('requires at least one operation', async () => {
        await renderDialog();
        await fillKeyAndTable();

        await userEvent.click(screen.getByRole('button', {name: 'Bind'}));

        expect(await screen.findByText('Select at least one operation.')).toBeInTheDocument();
        expect(bindMutation.mutate).not.toHaveBeenCalled();
    });

    it('offers only text and number columns as the owner column', async () => {
        await renderDialog();
        await fillKeyAndTable();

        await userEvent.click(screen.getByRole('combobox', {name: 'Owner column'}));

        const optionNames = (await screen.findAllByRole('option')).map((option) => option.textContent);

        expect(optionNames).toEqual(['None', 'item', 'reason', 'requester', 'status', 'cost']);
    });

    it('binds the table with its operations, owner column, writable columns and server-set values', async () => {
        await renderDialog();
        await fillKeyAndTable();

        await userEvent.click(screen.getByRole('checkbox', {name: 'Create'}));
        await userEvent.click(screen.getByRole('checkbox', {name: 'Read'}));
        await chooseOption('Owner column', 'requester');
        await userEvent.click(screen.getByRole('checkbox', {name: 'reason'}));
        await userEvent.click(screen.getByRole('checkbox', {name: 'item'}));

        await userEvent.click(screen.getByRole('button', {name: 'Add Server-set Value'}));
        await chooseOption('Column of server-set value 1', 'status');
        await userEvent.type(screen.getByRole('textbox', {name: 'Value of server-set value 1'}), 'Waiting');

        await userEvent.click(screen.getByRole('button', {name: 'Add Server-set Value'}));
        await chooseOption('Column of server-set value 2', 'submitted');
        await chooseOption('Type of server-set value 2', 'Time of the call');

        await userEvent.click(screen.getByRole('button', {name: 'Bind'}));

        await waitFor(() => {
            expect(bindMutation.mutate).toHaveBeenCalledWith({
                appInstanceId: '9',
                input: {
                    dataTableId: '31',
                    key: 'requests',
                    operations: ['READ', 'CREATE'],
                    ownerColumn: 'requester',
                    serverSetValues: [
                        {column: 'status', type: 'CONSTANT', value: 'Waiting'},
                        {column: 'submitted', type: 'NOW'},
                    ],
                    writableColumns: ['item', 'reason'],
                },
            });
        });
    });

    it('binds without an owner column when None is kept', async () => {
        await renderDialog();
        await fillKeyAndTable();

        await userEvent.click(screen.getByRole('checkbox', {name: 'Read'}));
        await userEvent.click(screen.getByRole('button', {name: 'Bind'}));

        await waitFor(() => {
            expect(bindMutation.mutate).toHaveBeenCalledWith({
                appInstanceId: '9',
                input: {
                    dataTableId: '31',
                    key: 'requests',
                    operations: ['READ'],
                    ownerColumn: null,
                    serverSetValues: [],
                    writableColumns: [],
                },
            });
        });
    });

    it('says that binding under a key already in use replaces the current binding', async () => {
        await renderDialog();

        await userEvent.type(screen.getByLabelText('Table key'), 'request');

        expect(screen.queryByText(/replaces the current binding/)).not.toBeInTheDocument();

        await userEvent.type(screen.getByLabelText('Table key'), 's');

        expect(screen.getByText(/replaces the current binding/)).toBeInTheDocument();
        expect(vi.mocked(useAppDataTablesQuery)).toHaveBeenLastCalledWith({appInstanceId: '9'}, {enabled: true});
    });
});

import {
    mockScrollIntoView,
    render,
    screen,
    stubMutation,
    userEvent,
    windowResizeObserver,
    within,
} from '@/shared/util/test-utils';
import {type ComponentProps} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AppNeedsConfirmDialog from '../AppNeedsConfirmDialog';

const hoisted = vi.hoisted(() => ({
    dataTables: [] as {baseName: string; columns: {name: string; type: string}[]; id: string}[],
    failing: false,
    listScopes: {apiCollections: true, connections: true, projectDeployments: true, projects: true, tables: true},
}));

vi.mock('@/pages/automation/apps/hooks/useAppNeedListScopes', () => ({
    default: vi.fn(() => hoisted.listScopes),
}));

vi.mock('@/shared/middleware/graphql', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql')),
    useAppConfirmedNeedsQuery: vi.fn(() => ({
        data: {
            appConfirmedNeeds: {
                appInstanceId: '13',
                needs: [
                    {
                        fillingId: null,
                        key: 'approve',
                        kind: 'WORKFLOW',
                        need: {projectUuid: 'project-3', workflowUuid: 'approve-old'},
                        needHash: 'hash-approve-old',
                        usedByLiveVersion: true,
                    },
                ],
            },
        },
    })),
    useConfirmAppNeedsMutation: vi.fn(),
    useDataTablesQuery: vi.fn((_variables: unknown, options: {enabled?: boolean}) => ({
        data: options?.enabled === false || hoisted.failing ? undefined : {dataTables: hoisted.dataTables},
        isError: hoisted.failing,
    })),
}));

vi.mock('@/shared/queries/automation/projects.queries', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/queries/automation/projects.queries')),
    useGetWorkspaceProjectsQuery: vi.fn(() => ({
        data: hoisted.failing
            ? undefined
            : [
                  {id: 3, name: 'Billing', uuid: 'project-3'},
                  {id: 4, name: 'Shared', uuid: 'project-4'},
                  {id: 5, name: 'Reports', uuid: 'project-5'},
              ],
        isError: hoisted.failing,
    })),
}));

vi.mock('@/shared/queries/automation/projectDeployments.queries', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/queries/automation/projectDeployments.queries')),
    useGetWorkspaceProjectDeploymentsQuery: vi.fn(() => ({
        data: [
            {id: 90, name: 'Billing Production', projectId: 3},
            {id: 91, name: 'Shared Production', projectId: 4},
            {id: 93, name: 'Reports Production', projectId: 5},
            {id: 94, name: 'Reports EU', projectId: 5},
        ],
    })),
}));

vi.mock('@/shared/queries/automation/connections.queries', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/queries/automation/connections.queries')),
    useGetWorkspaceConnectionsQuery: vi.fn(() => ({
        data: hoisted.failing
            ? undefined
            : [
                  {componentName: 'slack', id: 5, name: 'Team Slack'},
                  {componentName: 'gmail', id: 6, name: 'Team Mail'},
              ],
        isError: hoisted.failing,
    })),
}));

vi.mock('@/ee/shared/mutations/automation/apiCollections.queries', () => ({
    useGetApiCollectionsQuery: vi.fn(() => ({
        data: hoisted.failing ? undefined : [],
        isError: hoisted.failing,
    })),
}));

const {AppNeedKind, useConfirmAppNeedsMutation, useDataTablesQuery} = await import('@/shared/middleware/graphql');

const confirmMutation = stubMutation(vi.mocked(useConfirmAppNeedsMutation));

const appInstance = {app: {name: 'Customer portal'}, environmentId: '2', id: '13', workspaceId: '7'};

const workflowNeed = (key: string, projectUuid: string) => ({
    key,
    kind: AppNeedKind.Workflow,
    label: `workflow ${key}`,
    linkColumn: null,
    need: {inputSchema: null, outputSchema: null, projectUuid, workflowUuid: `${key}-workflow`},
    needHash: `hash-${key}`,
});

const TABLE_NEED = {
    key: 'stock',
    kind: AppNeedKind.Table,
    label: 'table stock',
    linkColumn: null,
    need: {columns: {}, operations: ['READ'], tableName: 'inventory', writableColumns: []},
    needHash: 'hash-stock',
};

const CONNECTION_NEED = {
    key: 'chat',
    kind: AppNeedKind.Connection,
    label: 'connection chat',
    linkColumn: null,
    need: {actionNames: ['sendMessage'], componentName: 'slack', connectionVersion: 1},
    needHash: 'hash-chat',
};

const FIRST_NEEDS = [
    workflowNeed('approve', 'project-3'),
    workflowNeed('notify', 'project-4'),
    TABLE_NEED,
    CONNECTION_NEED,
];

const renderDialog = (
    canManage: boolean,
    missingNeeds: ComponentProps<typeof AppNeedsConfirmDialog>['missingNeeds'] = FIRST_NEEDS,
    dialogAppInstance = appInstance
) =>
    render(
        <AppNeedsConfirmDialog
            appInstance={dialogAppInstance}
            canManage={canManage}
            missingNeeds={missingNeeds}
            onOpenChange={vi.fn()}
            projectId={3}
            projectVersion={8}
        />
    );

const chooseOption = async (comboboxName: string, optionText: string) => {
    await userEvent.click(screen.getByRole('combobox', {name: comboboxName}));
    await userEvent.click(await screen.findByText(optionText));
};

describe('AppNeedsConfirmDialog', () => {
    beforeEach(() => {
        vi.clearAllMocks();
        windowResizeObserver();
        mockScrollIntoView();

        hoisted.dataTables = [
            {baseName: 'orders', columns: [], id: '41'},
            {baseName: 'Inventory', columns: [], id: '40'},
            {baseName: 'stock', columns: [], id: '42'},
        ];
        hoisted.failing = false;
        hoisted.listScopes = {
            apiCollections: true,
            connections: true,
            projectDeployments: true,
            projects: true,
            tables: true,
        };

        if (!Element.prototype.hasPointerCapture) {
            Element.prototype.hasPointerCapture = vi.fn(() => false);
            Element.prototype.setPointerCapture = vi.fn();
            Element.prototype.releasePointerCapture = vi.fn();
        }
    });

    describe('with a link column', () => {
        const readSentence = "With each row, the app also shows name of its entry in 'customers' (column 'customer').";

        const writeSentence =
            "Everyone who can use the app can search and see every entry in 'customers' (name), to choose one.";

        const movedSentence =
            "The column 'customer' no longer links to the table it was confirmed for. If it links to a table with another name, or to none, change the app first.";

        const toLinkedNeed = (
            operations: string[],
            writableColumns: string[] = [],
            linkColumn: string | null = null
        ) => ({
            ...TABLE_NEED,
            linkColumn,
            need: {
                ...TABLE_NEED.need,
                columns: {customer: 'LINK'},
                links: {customer: {columns: {name: 'STRING'}, labelColumn: 'name', tableName: 'customers'}},
                operations,
                writableColumns,
            },
        });

        it.each([
            [['READ'], [], [readSentence], [writeSentence]],
            [['READ', 'CREATE'], ['customer'], [readSentence, writeSentence], []],
            [['UPDATE'], ['customer'], [writeSentence], [readSentence]],
            [['CREATE'], [], [], [readSentence, writeSentence]],
        ])(
            'says under the table only what the link opens (%s, writable: %s)',
            (operations, writableColumns, sentences, missingSentences) => {
                renderDialog(true, [toLinkedNeed(operations, writableColumns)]);

                const tableNeed = screen.getByRole('listitem', {name: 'table "stock"'});

                sentences.forEach((sentence) => expect(within(tableNeed).getByText(sentence)).toBeInTheDocument());
                missingSentences.forEach((sentence) =>
                    expect(within(tableNeed).queryByText(sentence)).not.toBeInTheDocument()
                );
                expect(within(tableNeed).queryByText(movedSentence)).not.toBeInTheDocument();
            }
        );

        it('says that the link moved', () => {
            renderDialog(true, [toLinkedNeed(['READ'], [], 'customer')]);

            expect(screen.getByText(movedSentence).parentElement).toHaveClass('text-content-warning-primary');
            expect(screen.getByText(/so someone has to confirm them again\.$/)).toBeInTheDocument();
            expect(screen.queryByText(/nobody confirmed them there yet/)).not.toBeInTheDocument();
        });

        it('says the same when the tables cannot be listed and to a person who may not confirm', () => {
            hoisted.listScopes = {...hoisted.listScopes, tables: false};

            const {unmount} = renderDialog(true, [toLinkedNeed(['READ'], [], 'customer')]);

            expect(screen.getByText(readSentence)).toBeInTheDocument();
            expect(screen.getByText(movedSentence)).toBeInTheDocument();

            unmount();

            renderDialog(false, [toLinkedNeed(['READ'], [], 'customer')]);

            expect(screen.getByText(readSentence)).toBeInTheDocument();
            expect(screen.getByText(movedSentence)).toBeInTheDocument();
        });
    });

    it('works from the needs of the version on a first confirmation and chooses nothing by itself', async () => {
        renderDialog(true);

        const dialog = screen.getByRole('dialog');

        expect(within(dialog).getByText(/Version V8 of Customer portal needs these in Production/)).toBeInTheDocument();
        expect(
            within(dialog).getByText(
                'Confirming gives the app what you choose at once. The version that is online now may use it too, wherever its own needs fit within it.'
            )
        ).toBeInTheDocument();

        expect(
            within(within(dialog).getByRole('listitem', {name: 'workflow "approve"'})).getByText(
                'Runs in this deployment.'
            )
        ).toBeInTheDocument();

        const notifyNeed = within(dialog).getByRole('listitem', {name: 'workflow "notify"'});

        expect(within(notifyNeed).getByText('Suggested: Shared Production')).toBeInTheDocument();
        expect(within(notifyNeed).getByRole('combobox', {name: 'Deployment for "notify"'})).toHaveTextContent(/Select/);

        const tableNeed = within(dialog).getByRole('listitem', {name: 'table "stock"'});

        expect(within(tableNeed).getByText('Suggested: Inventory')).toBeInTheDocument();
        expect(within(tableNeed).getByRole('combobox', {name: 'Data table for "stock"'})).toHaveTextContent(/Select/);

        expect(within(dialog).getByRole('button', {name: 'Confirm'})).toBeDisabled();

        await userEvent.click(screen.getByRole('combobox', {name: 'Connection for "chat"'}));

        expect(await screen.findByText('Team Slack')).toBeInTheDocument();
        expect(screen.queryByText('Team Mail')).not.toBeInTheDocument();

        await userEvent.click(screen.getByText('Team Slack'));

        await chooseOption('Data table for "stock"', 'Inventory');
        await chooseOption('Deployment for "notify"', 'Shared Production');

        await userEvent.click(within(dialog).getByRole('button', {name: 'Confirm'}));

        expect(confirmMutation.mutate).toHaveBeenCalledWith({
            appInstanceId: '13',
            choices: {
                apiCollections: [],
                connections: [{id: '5', key: 'chat'}],
                projectDeployments: [{id: '91', key: 'notify'}],
                tables: [{id: '40', key: 'stock'}],
            },
            projectVersion: 8,
        });
    });

    it('asks for a deployment of the other project when the version moved a workflow there, whatever was confirmed before', async () => {
        renderDialog(true, [workflowNeed('approve', 'project-5')]);

        const approveNeed = screen.getByRole('listitem', {name: 'workflow "approve"'});

        expect(within(approveNeed).queryByText('Runs in this deployment.')).not.toBeInTheDocument();
        expect(
            within(approveNeed).getByText(
                'The workflow is in the project Reports: choose its deployment in Production.'
            )
        ).toBeInTheDocument();
        expect(within(approveNeed).queryByText(/Suggested:/)).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Confirm'})).toBeDisabled();

        await userEvent.click(screen.getByRole('combobox', {name: 'Deployment for "approve"'}));

        expect(await screen.findByText('Reports EU')).toBeInTheDocument();
        expect(screen.queryByText('Billing Production')).not.toBeInTheDocument();

        await userEvent.click(screen.getByText('Reports EU'));

        await userEvent.click(screen.getByRole('button', {name: 'Confirm'}));

        expect(confirmMutation.mutate).toHaveBeenCalledWith(
            expect.objectContaining({
                choices: expect.objectContaining({projectDeployments: [{id: '94', key: 'approve'}]}),
            })
        );
    });

    it('says the tables cannot be listed instead of offering an empty picker', () => {
        hoisted.listScopes = {...hoisted.listScopes, tables: false};

        renderDialog(true, [TABLE_NEED]);

        const tableNeed = screen.getByRole('listitem', {name: 'table "stock"'});

        expect(within(tableNeed).getByText('You cannot list tables here.')).toBeInTheDocument();
        expect(within(tableNeed).queryByRole('combobox')).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Confirm'})).toBeDisabled();
        expect(vi.mocked(useDataTablesQuery)).toHaveBeenCalledWith(
            expect.anything(),
            expect.objectContaining({enabled: false})
        );
    });

    it('says what to do when the environment has no data table', () => {
        hoisted.dataTables = [];

        renderDialog(true, [TABLE_NEED]);

        const tableNeed = screen.getByRole('listitem', {name: 'table "stock"'});

        expect(
            within(tableNeed).getByText(
                'No data table in Production has the columns this app needs. Promote the table to Production first, or create it there.'
            )
        ).toBeInTheDocument();
        expect(within(tableNeed).queryByRole('combobox')).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Confirm'})).toBeDisabled();
    });

    it.each([
        ['the name', [{name: 'amount', type: 'STRING'}]],
        ['the type', [{name: 'quantity', type: 'STRING'}]],
    ])('says what to do when no data table has the needed column by %s', (_difference, columns) => {
        hoisted.dataTables = [{baseName: 'Inventory', columns, id: '40'}];

        renderDialog(true, [{...TABLE_NEED, need: {...TABLE_NEED.need, columns: {quantity: 'NUMBER'}}}]);

        const tableNeed = screen.getByRole('listitem', {name: 'table "stock"'});

        expect(within(tableNeed).getByText(/^No data table in Production has the columns/)).toBeInTheDocument();
        expect(within(tableNeed).getByRole('combobox', {name: 'Data table for "stock"'})).toBeInTheDocument();
        expect(within(tableNeed).queryByText(/Suggested:/)).not.toBeInTheDocument();
    });

    it('offers the data tables without a note when one has the needed columns, whatever the case of their names', () => {
        hoisted.dataTables = [{baseName: 'Inventory', columns: [{name: 'Quantity', type: 'NUMBER'}], id: '40'}];

        renderDialog(true, [{...TABLE_NEED, need: {...TABLE_NEED.need, columns: {quantity: 'NUMBER'}}}]);

        const tableNeed = screen.getByRole('listitem', {name: 'table "stock"'});

        expect(within(tableNeed).queryByText(/^No data table in/)).not.toBeInTheDocument();
        expect(within(tableNeed).getByText('Suggested: Inventory')).toBeInTheDocument();
    });

    it('does not speak of a promotion in Development, where tables start', () => {
        hoisted.dataTables = [];

        renderDialog(true, [TABLE_NEED], {...appInstance, environmentId: '0'});

        expect(
            screen.getByText('No data table in Development has the columns this app needs. Create it there first.')
        ).toBeInTheDocument();
    });

    it('says which lists could not be loaded instead of loading forever or offering an empty picker', () => {
        hoisted.failing = true;

        renderDialog(true, [
            workflowNeed('notify', 'project-4'),
            TABLE_NEED,
            CONNECTION_NEED,
            {
                key: 'orders',
                kind: AppNeedKind.ApiCollection,
                label: 'API collection orders',
                linkColumn: null,
                need: {endpoints: [], name: 'orders'},
                needHash: 'hash-orders',
            },
        ]);

        const notifyNeed = screen.getByRole('listitem', {name: 'workflow "notify"'});

        expect(
            within(notifyNeed).getByText('The projects and their deployments could not be loaded.')
        ).toBeInTheDocument();
        expect(screen.getByText('The data tables could not be loaded.')).toBeInTheDocument();
        expect(screen.getByText('The connections could not be loaded.')).toBeInTheDocument();
        expect(screen.getByText('The API collections could not be loaded.')).toBeInTheDocument();
        expect(screen.queryByText('Loading…')).not.toBeInTheDocument();
        expect(screen.queryByRole('combobox')).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Confirm'})).toBeDisabled();
    });

    it.each([true, false])('keeps what it says inside the body of the dialog, canManage %s', (canManage) => {
        renderDialog(canManage);

        const dialogBody = screen.getByRole('dialog').querySelector('[data-slot="dialog-body"]');

        expect(dialogBody).toContainElement(screen.getByRole('list'));
        expect(dialogBody).toContainElement(
            screen.getByText(canManage ? /^Confirming gives the app/ : /^Only someone who may manage apps/)
        );
    });

    it('shows someone without APP_MANAGE the needs and who can confirm them, and asks for nothing to choose from', () => {
        renderDialog(false);

        const dialog = screen.getByRole('dialog');

        expect(within(dialog).getByRole('listitem', {name: 'table "stock"'})).toBeInTheDocument();
        expect(
            within(dialog).getByText(
                'Only someone who may manage apps in Production can confirm them: a workspace admin there, or a member whose role includes APP_MANAGE there.'
            )
        ).toBeInTheDocument();
        expect(within(dialog).queryByRole('button', {name: 'Confirm'})).not.toBeInTheDocument();
        expect(within(dialog).queryByRole('combobox')).not.toBeInTheDocument();
        expect(vi.mocked(useDataTablesQuery)).toHaveBeenCalledWith(
            expect.anything(),
            expect.objectContaining({enabled: false})
        );
    });
});

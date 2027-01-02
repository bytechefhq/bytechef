import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {graphQlRequests, neverAnswer, stubGraphQl} from '@/shared/util/graphql-test-utils';
import {render, screen, userEvent, waitFor, within} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, render as renderWithoutProviders} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import {CreateByteChefAppApprovalBody, UpdateByteChefAppPlanApprovalBody} from '../ByteChefAppPlanApprovalBody';

vi.mock('@/shared/middleware/graphqlFetcher', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphqlFetcher')),
    fetcher: (await import('@/shared/util/graphql-test-utils')).stubbedFetcher,
}));

const EVERYONE_SENTENCE = 'Everyone who can open the app can use these operations with any input.';

const DEPLOY_SENTENCE =
    'Allowing this also publishes the project and deploys it in Development once. If a workflow still needs a connection or a value, the deployment asks again.';

const OPEN_STEPS_CASES = [
    {
        planDeploymentOpen: true,
        planPublishOpen: true,
        sentence:
            'The assistant may still publish this project and deploy it in Development once without asking again, as long as the project holds only the planned workflows. If a workflow still needs a connection or a value, the deployment asks again.',
    },
    {
        planDeploymentOpen: false,
        planPublishOpen: true,
        sentence:
            'The assistant may still publish this project once without asking again, as long as the project holds only the planned workflows. The deployment in Development asks again.',
    },
    {
        planDeploymentOpen: true,
        planPublishOpen: false,
        sentence:
            'The assistant may still deploy this project in Development once without asking again, as long as the project holds only the planned workflows. If a workflow still needs a connection or a value, the deployment asks again.',
    },
];

const CHANGE_ALLOWED_SENTENCE = "Allowing this also lets the assistant change the app's screen in this chat.";

const plan = {
    description: 'Ask for equipment',
    name: 'Equipment requests',
    screens: ['A list of requests', 'A form for a new request'],
    tables: [
        {
            columns: ['status', 'title'],
            dataTableId: 40,
            key: 'requests',
            operations: ['READ', 'CREATE'],
            ownerColumn: 'requester',
            serverSetValues: {created: {type: 'NOW'}, state: {type: 'CONSTANT', value: '5'}},
            writableColumns: ['title'],
        },
        {
            key: 'notes',
            newColumns: [{name: 'body', type: 'STRING'}],
            newTableName: 'request_notes',
            operations: ['DELETE'],
        },
    ],
    workflows: [
        {key: 'approve', purpose: 'Asks the manager'},
        {key: 'notify', purpose: 'Tells the team', workflowUuid: 'w-1'},
    ],
};

const availableAbilities = {
    chatMemory: true,
    label: 'Support agent',
    mayAskByItself: false,
    notesAndSkillChangesOff: false,
    rulesRead: true,
    source: 'DRAFT',
    state: 'AVAILABLE',
    tools: [
        {
            approval: 'ASKS',
            block: 'NEVER',
            componentName: 'slack',
            depth: 0,
            kind: 'TOOL',
            label: 'Slack: Send message',
            name: 'sendMessage',
            state: 'AVAILABLE',
            viaAgent: null,
        },
    ],
};

const helperAgent = {abilities: availableAbilities, key: 'helper', projectName: null};

const salesAgent = {
    abilities: {...availableAbilities, chatMemory: false, label: 'Sales agent', source: 'DEPLOYMENT', tools: []},
    key: 'sales',
    projectName: 'Sales',
};

const agentPlan = {
    ...plan,
    agents: [
        {key: 'helper', workflowUuid: 'a-1'},
        {key: 'sales', projectDeploymentId: 12, workflowUuid: 'a-2'},
    ],
};

const NO_CHAT_SENTENCE = 'The app cannot show a chat yet.';

const review = {
    agents: [] as Record<string, unknown>[],
    builtWorkflowKeys: [] as string[],
    changes: [] as string[],
    fileColumnNames: {} as Record<string, string[]>,
    links: [] as Record<string, unknown>[],
    planDeploymentOpen: false,
    planPublishOpen: false,
    problems: [] as string[],
    projectName: null as string | null,
    tableNames: {requests: 'equipment_requests'},
    triggeredWorkflowNames: {requests: ['Sync to ERP']},
    workflowNames: {notify: 'Notify team'},
};

const planNames = {
    agents: [] as Record<string, unknown>[],
    appName: null as string | null,
    projectId: null as string | null,
    projectName: null as string | null,
    tableNames: {requests: 'equipment_requests'},
    workflowNames: {notify: 'Notify team'},
};

const TOOLS_NOT_KEPT_SENTENCE = 'What the agents could do at the time of the decision is not kept here.';

const answerNames = (overrides: Partial<typeof planNames> = {}, scopes = ['APP_MANAGE']) => ({
    MyWorkspaceScopes: () => ({myWorkspaceScopes: scopes}),
    byteChefAppPlanNames: () => ({byteChefAppPlanNames: {...planNames, ...overrides}}),
});

const answer = (overrides: Partial<typeof review> = {}, scopes = ['APP_MANAGE']) => ({
    MyWorkspaceScopes: () => ({myWorkspaceScopes: scopes}),
    byteChefAppPlanReview: () => ({byteChefAppPlanReview: {...review, ...overrides}}),
});

const operationNames = () => graphQlRequests.map((request) => request.operationName);

const renderCreate = (args: Record<string, unknown>, resolved = false) => {
    const onBlockedChange = vi.fn();

    render(
        <CreateByteChefAppApprovalBody
            args={args}
            blockedReasonId="reason"
            onBlockedChange={onBlockedChange}
            resolved={resolved}
        />
    );

    return onBlockedChange;
};

const renderUpdate = (args: Record<string, unknown>, resolved = false) => {
    const onBlockedChange = vi.fn();

    render(
        <UpdateByteChefAppPlanApprovalBody
            args={args}
            blockedReasonId="reason"
            onBlockedChange={onBlockedChange}
            resolved={resolved}
        />
    );

    return onBlockedChange;
};

const linkedPlan = {
    ...plan,
    tables: [
        {
            columns: ['title', 'customer'],
            dataTableId: 40,
            key: 'requests',
            links: {customer: {columns: ['name', 'city'], dataTableId: 41, labelColumn: 'name'}},
            operations: ['READ', 'CREATE'],
            writableColumns: ['title', 'customer'],
        },
    ],
};

const reviewedLink = {
    blocksDeletes: false,
    column: 'customer',
    columns: ['name', 'city'],
    key: 'requests',
    labelColumn: 'name',
    tableName: 'customers',
    writable: true,
};

const READ_SENTENCE =
    "With each row, the app also shows name and city of its entry in 'customers' (column 'customer').";

const WRITE_SENTENCE =
    "Everyone who can use the app can search and see every entry in 'customers' (name, city), to choose one.";

const DELETE_SENTENCE =
    "An entry in 'customers' that is in use can then no longer be deleted: not in this app, in other apps, in workflows or on the data table page.";

const UNNAMED_READ_SENTENCE =
    "With each row, the app also shows name and city of its entry in the table that the column 'customer' links to.";

const UNNAMED_WRITE_SENTENCE =
    "Everyone who can use the app can search and see every entry in the table that the column 'customer' links to (name, city), to choose one.";

const OPEN_FILES_SENTENCE = 'Everyone who can see a row can also open its file.';

const OWN_FILES_SENTENCE = 'Through this use of the table, only the person whose row it is can open the file.';

const ADD_FILES_SENTENCE = "People can add a file to 'photo'. Files are not checked for viruses.";

const newFileTable = {
    key: 'reports',
    newColumns: [
        {name: 'title', type: 'STRING'},
        {name: 'photo', type: 'FILE'},
    ],
    newTableName: 'reports',
    operations: ['READ', 'CREATE'],
    writableColumns: ['title', 'photo'],
};

const existingFileTable = {
    columns: ['title', 'photo'],
    dataTableId: 42,
    key: 'reports',
    operations: ['READ', 'CREATE'],
    writableColumns: ['title', 'photo'],
};

const toFilePlan = (...tables: Record<string, unknown>[]) => ({...plan, tables, workflows: []});

const getReason = () => document.getElementById('reason');

describe('CreateByteChefAppApprovalBody', () => {
    beforeEach(() => {
        useWorkspaceStore.setState({currentWorkspaceId: 7});

        stubGraphQl(answer());
    });

    it('shows everything the plan gives the app', async () => {
        const onBlockedChange = renderCreate({plan});

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

        expect(screen.getByText('Equipment requests')).toBeInTheDocument();
        expect(screen.getByText('Ask for equipment')).toBeInTheDocument();
        expect(screen.getByText('New project with the name of the app')).toBeInTheDocument();
        expect(screen.getByText('A form for a new request')).toBeInTheDocument();

        const requests = screen.getByRole('listitem', {name: 'Data table requests'});

        expect(requests).toHaveTextContent('Existing');
        expect(requests).toHaveTextContent('equipment_requests (data table 40)');
        expect(requests).toHaveTextContent(/OperationsReadCreate/);
        expect(requests).toHaveTextContent(/Readable columnsstatustitle/);
        expect(requests).toHaveTextContent(/Owner columnrequester/);
        expect(requests).toHaveTextContent(/Writable columnstitle/);
        expect(requests).toHaveTextContent('created: time of the call');
        expect(requests).toHaveTextContent('state: "5"');
        expect(requests).toHaveTextContent(/A write startsSync to ERP/);

        const notes = screen.getByRole('listitem', {name: 'Data table notes'});

        expect(notes).toHaveTextContent('New');
        expect(notes).toHaveTextContent('request_notes');
        expect(notes).toHaveTextContent('body (Text)');
        expect(notes).toHaveTextContent('None, so the operations reach the rows of all people');

        const approve = screen.getByRole('listitem', {name: 'Workflow approve'});

        expect(approve).toHaveTextContent('New');
        expect(approve).toHaveTextContent('Asks the manager');

        const notify = screen.getByRole('listitem', {name: 'Workflow notify'});

        expect(notify).toHaveTextContent('Existing');
        expect(notify).toHaveTextContent('Notify team (w-1)');

        expect(screen.getByText(EVERYONE_SENTENCE)).toBeInTheDocument();
        expect(screen.getByText(DEPLOY_SENTENCE)).toBeInTheDocument();
        expect(screen.queryByText(CHANGE_ALLOWED_SENTENCE)).not.toBeInTheDocument();
        expect(getReason()).toBeNull();
    });

    it('says that a workflow of a deployment is in another project', async () => {
        const onBlockedChange = renderCreate({
            plan: {
                ...plan,
                workflows: [{key: 'notify', projectDeploymentId: 12, purpose: 'Tells the team', workflowUuid: 'w-1'}],
            },
        });

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

        expect(screen.getByRole('listitem', {name: 'Workflow notify'})).toHaveTextContent('12, in another project');
    });

    it('sends the plan as it is in the arguments', async () => {
        renderCreate({plan});

        await waitFor(() => expect(operationNames()).toContain('byteChefAppPlanReview'));

        expect(graphQlRequests.at(-1)?.variables).toEqual({plan, workspaceId: '7'});
    });

    it('names the existing project and does not announce a deployment there', async () => {
        stubGraphQl(answer({projectName: 'Office'}));

        const onBlockedChange = renderCreate({plan: {...plan, projectId: 3}});

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

        expect(screen.getByText('Office (project 3)')).toBeInTheDocument();
        expect(screen.queryByText(DEPLOY_SENTENCE)).not.toBeInTheDocument();
    });

    it('does not announce a deployment when no workflow is new', async () => {
        const onBlockedChange = renderCreate({plan: {...plan, workflows: [plan.workflows[1]]}});

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

        expect(screen.queryByText(DEPLOY_SENTENCE)).not.toBeInTheDocument();
    });

    it('blocks Allow on a problem and lists it', async () => {
        stubGraphQl(answer({problems: ["Data table 'requests' has no column 'status'"]}));

        const onBlockedChange = renderCreate({plan});

        expect(await screen.findByText("Data table 'requests' has no column 'status'")).toBeInTheDocument();

        expect(getReason()).toHaveTextContent('The plan has problems. Ask the assistant to solve them.');
        expect(onBlockedChange).not.toHaveBeenCalledWith(false);
    });

    it('blocks Allow while the review is pending', async () => {
        stubGraphQl({...answer(), byteChefAppPlanReview: neverAnswer});

        const onBlockedChange = renderCreate({plan});

        await waitFor(() => expect(operationNames()).toContain('byteChefAppPlanReview'));

        expect(getReason()).toHaveTextContent('Checking the plan.');
        expect(onBlockedChange).not.toHaveBeenCalledWith(false);
    });

    it('blocks Allow when the review fails and offers Retry', async () => {
        stubGraphQl({MyWorkspaceScopes: answer().MyWorkspaceScopes});

        const onBlockedChange = renderCreate({plan});

        const retryButton = await screen.findByRole('button', {name: 'Retry'});

        expect(getReason()).toHaveTextContent('The plan could not be checked.');
        expect(onBlockedChange).not.toHaveBeenCalledWith(false);

        stubGraphQl(answer());

        await userEvent.click(retryButton);

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));
    });

    it('asks nothing but the rights without APP_MANAGE and says so', async () => {
        stubGraphQl(answer({}, ['PROJECT_PUBLISH']));

        const onBlockedChange = renderCreate({plan});

        await waitFor(() =>
            expect(getReason()).toHaveTextContent('Only someone who can manage apps in Development can allow this.')
        );

        expect(operationNames()).toEqual(['MyWorkspaceScopes']);
        expect(onBlockedChange).not.toHaveBeenCalledWith(false);
    });

    it('makes hidden characters and line breaks in names visible and renders no markup', async () => {
        const onBlockedChange = renderCreate({
            plan: {...plan, name: 'Pay\u202Eroll\nApproved <b>safe</b>', screens: ['**bold**']},
        });

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

        expect(screen.getByText('Pay<U+202E>roll<U+000A>Approved <b>safe</b>')).toBeInTheDocument();
        expect(screen.getByText('**bold**')).toBeInTheDocument();
    });

    it.each([
        ['no plan', {}],
        ['a plan that is a text', {plan: '{}'}],
        ['an unknown argument', {force: true, plan}],
        ['an unknown field of the plan', {plan: {...plan, publicLink: true}}],
        ['an unknown field of a table', {plan: {...plan, tables: [{...plan.tables[0], everyRow: true}]}}],
        ['an unknown field of a workflow', {plan: {...plan, workflows: [{...plan.workflows[0], run: true}]}}],
        ['an unknown operation', {plan: {...plan, tables: [{...plan.tables[0], operations: ['DROP']}]}}],
        ['an empty table', {plan: {...plan, tables: [null]}}],
        ['a hidden field', {plan: JSON.parse('{"name":"A","screens":[],"__proto__":{"force":true}}')}],
        [
            'a hidden server-set column',
            {
                plan: {
                    ...plan,
                    tables: [{...plan.tables[0], serverSetValues: JSON.parse('{"__proto__":{"type":"NOW"}}')}],
                },
            },
        ],
        ['a number that lost digits', {plan: {...plan, projectId: 2 ** 60}}],
    ])('shows the arguments raw, blocks Allow and asks nothing for %s', (_case, args) => {
        const onBlockedChange = renderCreate(args);

        expect(getReason()).toHaveTextContent('The arguments of this call cannot be read, so it cannot be allowed.');
        expect(screen.getByLabelText('Arguments')).toHaveTextContent('{');
        expect(onBlockedChange).toHaveBeenLastCalledWith(true);
        expect(graphQlRequests).toEqual([]);
    });

    describe('with a link column', () => {
        const withTable = (overrides: Record<string, unknown>) => ({
            plan: {...linkedPlan, tables: [{...linkedPlan.tables[0], ...overrides}]},
        });

        it.each([
            ['READ and writable', ['READ', 'CREATE'], true, [READ_SENTENCE, WRITE_SENTENCE], []],
            ['READ only', ['READ'], false, [READ_SENTENCE], [WRITE_SENTENCE]],
            ['writable only', ['UPDATE'], true, [WRITE_SENTENCE], [READ_SENTENCE]],
            ['neither', ['CREATE'], false, [], [READ_SENTENCE, WRITE_SENTENCE]],
        ])(
            'says only what the link opens with %s',
            async (_case, operations, writable, sentences, missingSentences) => {
                stubGraphQl(answer({links: [{...reviewedLink, writable}]}));

                const onBlockedChange = renderCreate(
                    withTable({operations, writableColumns: writable ? ['customer'] : ['title']})
                );

                await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

                const requests = screen.getByRole('listitem', {name: 'Data table requests'});

                sentences.forEach((sentence) => expect(within(requests).getByText(sentence)).toBeInTheDocument());
                missingSentences.forEach((sentence) =>
                    expect(within(requests).queryByText(sentence)).not.toBeInTheDocument()
                );
            }
        );

        it('warns that entries of the linked table can no longer be deleted', async () => {
            stubGraphQl(answer({links: [{...reviewedLink, blocksDeletes: true}]}));

            renderCreate({plan: linkedPlan});

            expect((await screen.findByText(DELETE_SENTENCE)).parentElement).toHaveClass(
                'text-content-warning-primary'
            );
            expect(screen.getByText(WRITE_SENTENCE).parentElement).toHaveClass('text-content-warning-primary');
            expect(screen.getByText(READ_SENTENCE).parentElement).not.toHaveClass('text-content-warning-primary');
        });

        it('shows the links of the arguments without a table name while the review is pending', async () => {
            stubGraphQl({...answer(), byteChefAppPlanReview: neverAnswer});

            renderCreate({plan: linkedPlan});

            await waitFor(() => expect(operationNames()).toContain('byteChefAppPlanReview'));

            expect(screen.getByText(UNNAMED_READ_SENTENCE)).toBeInTheDocument();
            expect(screen.getByText(UNNAMED_WRITE_SENTENCE)).toBeInTheDocument();
            expect(getReason()).toHaveTextContent('Checking the plan.');
        });

        it('shows them when the review fails and when it leaves a link out because of a problem', async () => {
            stubGraphQl({MyWorkspaceScopes: answer().MyWorkspaceScopes});

            renderCreate({plan: linkedPlan});

            await screen.findByRole('button', {name: 'Retry'});

            expect(screen.getByText(UNNAMED_READ_SENTENCE)).toBeInTheDocument();

            stubGraphQl(answer({links: [], problems: ['A problem']}));

            await userEvent.click(screen.getByRole('button', {name: 'Retry'}));

            expect(await screen.findByText('A problem')).toBeInTheDocument();
            expect(screen.getByText(UNNAMED_WRITE_SENTENCE)).toBeInTheDocument();
        });

        it('shows them once the card is resolved', () => {
            renderCreate({plan: linkedPlan}, true);

            expect(screen.getByText(UNNAMED_READ_SENTENCE)).toBeInTheDocument();
            expect(screen.getByText(UNNAMED_WRITE_SENTENCE)).toBeInTheDocument();
        });

        it.each([
            [{dataTableId: 41}, 'customer: links to data table 41', true],
            [{tableKey: 'customers'}, "customer: links to the planned table 'customers'", false],
        ])('says from the arguments where a new link column goes: %j', (linkTo, text, blocksDeletes) => {
            const newTable = {
                key: 'requests',
                links: linkedPlan.tables[0].links,
                newColumns: [{linkTo, name: 'customer', type: 'LINK'}],
                newTableName: 'requests',
                operations: ['READ'],
            };

            const customers = {
                key: 'customers',
                newColumns: [{name: 'name', type: 'STRING'}],
                newTableName: 'customers',
                operations: ['READ'],
            };

            renderCreate({plan: {...plan, tables: [newTable, customers]}}, true);

            expect(screen.getByText(text)).toBeInTheDocument();
            expect(screen.queryAllByText(/can then no longer be deleted/)).toHaveLength(blocksDeletes ? 1 : 0);
        });

        it('warns about deleting when a new table links to a planned table that exists already', () => {
            const newTable = {
                key: 'requests',
                links: {customer: {columns: ['name']}},
                newColumns: [{linkTo: {tableKey: 'customers'}, name: 'customer', type: 'LINK'}],
                newTableName: 'requests',
                operations: ['READ'],
            };

            const customers = {columns: ['name'], dataTableId: 41, key: 'customers', operations: ['READ']};

            renderCreate({plan: {...plan, tables: [newTable, customers]}}, true);

            expect(screen.getByText(/can then no longer be deleted/)).toBeInTheDocument();
        });

        it.each([
            ['runs', {...answer(), byteChefAppPlanReview: neverAnswer}, 'Checking the plan again.'],
            ['fails', {MyWorkspaceScopes: answer().MyWorkspaceScopes}, 'Retry'],
        ])('names no table from the old review when a new one %s', async (_case, nextAnswers, reason) => {
            stubGraphQl(answer({links: [reviewedLink]}));

            const queryClient = new QueryClient({defaultOptions: {queries: {retry: false}}});

            renderWithoutProviders(
                <QueryClientProvider client={queryClient}>
                    <CreateByteChefAppApprovalBody
                        args={{plan: linkedPlan}}
                        blockedReasonId="reason"
                        onBlockedChange={vi.fn()}
                        resolved={false}
                    />
                </QueryClientProvider>
            );

            expect(await screen.findByText(READ_SENTENCE)).toBeInTheDocument();

            stubGraphQl(nextAnswers);

            act(() => void queryClient.invalidateQueries());

            await waitFor(() => expect(document.body).toHaveTextContent(reason));

            expect(screen.getByText(UNNAMED_READ_SENTENCE)).toBeInTheDocument();
            expect(screen.queryByText(READ_SENTENCE)).not.toBeInTheDocument();
        });

        it('says that a new link column opens something even when the plan lists no linked columns', () => {
            const newTable = {
                key: 'requests',
                newColumns: [{linkTo: {dataTableId: 41}, name: 'customer', type: 'LINK'}],
                newTableName: 'requests',
                operations: ['READ'],
            };

            renderCreate({plan: {...plan, tables: [newTable]}}, true);

            expect(
                screen.getByText(
                    "With each row, the app also shows columns of its entry in the table that the column 'customer' links to."
                )
            ).toBeInTheDocument();
        });

        it('makes hidden characters of the link visible', async () => {
            stubGraphQl(answer({links: [{...reviewedLink, tableName: 'cust\u202Eomers'}]}));

            renderCreate({plan: linkedPlan});

            expect(
                await screen.findByText(
                    "With each row, the app also shows name and city of its entry in 'cust<U+202E>omers' (column 'customer')."
                )
            ).toBeInTheDocument();
        });

        it.each([
            ['links', withTable({links: {customer: {columns: ['name'], everyRow: true}}})],
            ['linkTo', withTable({newColumns: [{linkTo: {everyRow: true}, name: 'customer', type: 'LINK'}]})],
        ])('cannot be allowed with an unknown field in %s', (_case, args) => {
            const onBlockedChange = renderCreate(args);

            expect(getReason()).toHaveTextContent('The arguments of this call cannot be read');
            expect(onBlockedChange).toHaveBeenLastCalledWith(true);
        });
    });

    describe('with a file column', () => {
        const fileColumnNames = {reports: ['photo']};

        it.each([
            ['a new table', newFileTable, 'New columns, all readable'],
            ['an existing table', existingFileTable, 'Readable columns'],
        ])('says who can open and add files of %s', async (_case, table, label) => {
            stubGraphQl(answer({fileColumnNames}));

            const onBlockedChange = renderCreate({plan: toFilePlan(table)});

            await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

            const reports = screen.getByRole('listitem', {name: 'Data table reports'});

            const getItem = (fieldLabel: string) =>
                within(within(reports).getByText(fieldLabel).parentElement!).getByText('photo (File)');

            expect(getItem(label)).toBeVisible();
            expect(getItem('Writable columns')).toBeVisible();

            [OPEN_FILES_SENTENCE, ADD_FILES_SENTENCE].forEach((sentence) => {
                expect(within(reports).getByText(sentence)).toBeVisible();
                expect(within(reports).getByText(sentence).parentElement).toHaveClass('text-content-warning-primary');
            });
        });

        it('makes hidden characters in the name of a second file column visible', async () => {
            const columns = ['photo', 'rec\u202Eeipt'];

            stubGraphQl(answer({fileColumnNames: {reports: columns}}));

            renderCreate({plan: toFilePlan({...existingFileTable, columns, writableColumns: columns})});

            const receiptSentence = "People can add a file to 'rec<U+202E>eipt'. Files are not checked for viruses.";

            expect(await screen.findByText(receiptSentence)).toBeInTheDocument();
            expect(screen.getByText(ADD_FILES_SENTENCE)).toBeInTheDocument();

            ['Readable columns', 'Writable columns'].forEach((label) => {
                const field = within(screen.getByText(label).parentElement!);

                expect(field.getByText('photo (File)')).toBeInTheDocument();
                expect(field.getByText('rec<U+202E>eipt (File)')).toBeInTheDocument();
            });
        });

        it('says that only the owner of a row can open its file', async () => {
            stubGraphQl(answer({fileColumnNames}));

            renderCreate({plan: toFilePlan({...existingFileTable, ownerColumn: 'requester'})});

            expect((await screen.findByText(OWN_FILES_SENTENCE)).parentElement).not.toHaveClass(
                'text-content-warning-primary'
            );
            expect(screen.queryByText(OPEN_FILES_SENTENCE)).not.toBeInTheDocument();
        });

        it('knows the files of a new table from the plan while the review is pending', async () => {
            stubGraphQl({...answer(), byteChefAppPlanReview: neverAnswer});

            renderCreate({plan: toFilePlan(newFileTable)});

            await waitFor(() => expect(operationNames()).toContain('byteChefAppPlanReview'));

            expect(screen.getByText(OPEN_FILES_SENTENCE)).toBeInTheDocument();
            expect(screen.getByText(ADD_FILES_SENTENCE)).toBeInTheDocument();
        });

        it('says nothing of an existing table while the review runs again and says it once more before Allow', async () => {
            stubGraphQl(answer({fileColumnNames}));

            const queryClient = new QueryClient({defaultOptions: {queries: {retry: false}}});

            const onBlockedChange = vi.fn();

            renderWithoutProviders(
                <QueryClientProvider client={queryClient}>
                    <CreateByteChefAppApprovalBody
                        args={{plan: toFilePlan(existingFileTable)}}
                        blockedReasonId="reason"
                        onBlockedChange={onBlockedChange}
                        resolved={false}
                    />
                </QueryClientProvider>
            );

            expect(await screen.findByText(ADD_FILES_SENTENCE)).toBeInTheDocument();

            let answerReview: (value: unknown) => void = () => {};

            stubGraphQl({
                ...answer(),
                byteChefAppPlanReview: () => new Promise((resolve) => (answerReview = resolve)),
            });

            act(() => void queryClient.refetchQueries({queryKey: ['byteChefAppPlanReview']}));

            await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(true));

            expect(screen.queryByText(ADD_FILES_SENTENCE)).not.toBeInTheDocument();
            expect(screen.queryByText(OPEN_FILES_SENTENCE)).not.toBeInTheDocument();

            await act(async () => answerReview({byteChefAppPlanReview: {...review, fileColumnNames}}));

            await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

            expect(screen.getByText(ADD_FILES_SENTENCE)).toBeInTheDocument();
            expect(screen.getByText(OPEN_FILES_SENTENCE)).toBeInTheDocument();
        });

        it('says it once the card is resolved for new tables only', () => {
            renderCreate({plan: toFilePlan(newFileTable, {...existingFileTable, key: 'archive'})}, true);

            const reports = screen.getByRole('listitem', {name: 'Data table reports'});
            const archive = screen.getByRole('listitem', {name: 'Data table archive'});

            expect(within(reports).getByText(OPEN_FILES_SENTENCE)).toBeInTheDocument();
            expect(within(reports).getByText(ADD_FILES_SENTENCE)).toBeInTheDocument();
            expect(archive).not.toHaveTextContent(/file/i);
        });
    });

    it('shows the names of a resolved plan and no review', async () => {
        stubGraphQl(answerNames({projectId: '3', projectName: 'Office'}));

        renderCreate({plan: {...plan, projectId: 3}}, true);

        expect(screen.getByRole('listitem', {name: 'Data table requests'})).toHaveTextContent('Data table 40');

        expect(await screen.findByText('equipment_requests (data table 40)')).toBeInTheDocument();
        expect(screen.getByText('Office (project 3)')).toBeInTheDocument();
        expect(screen.getByText('Notify team (w-1)')).toBeInTheDocument();
        expect(screen.queryByText(TOOLS_NOT_KEPT_SENTENCE)).not.toBeInTheDocument();
        expect(getReason()).toBeNull();
        expect(operationNames()).not.toContain('byteChefAppPlanReview');
        expect(graphQlRequests.at(-1)?.variables).toEqual({plan: {...plan, projectId: 3}, workspaceId: '7'});
    });

    it('asks for no names of a resolved plan without the right to manage apps', async () => {
        stubGraphQl(answerNames({}, ['APP_VIEW']));

        renderCreate({plan}, true);

        await waitFor(() => expect(operationNames()).toEqual(['MyWorkspaceScopes']));

        expect(screen.getByText('Equipment requests')).toBeInTheDocument();
        expect(screen.getByRole('listitem', {name: 'Data table requests'})).toHaveTextContent('Data table 40');
        expect(getReason()).toBeNull();
    });
});

describe('agents of a new app', () => {
    beforeEach(() => {
        useWorkspaceStore.setState({currentWorkspaceId: 7});
    });

    it('shows whose agent it is and what it can do', async () => {
        stubGraphQl(answer({agents: [helperAgent, salesAgent]}));

        const onBlockedChange = renderCreate({plan: agentPlan});

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

        const agents = screen.getByRole('region', {name: 'Agents'});

        expect(
            screen.getByRole('region', {name: 'Workflows'}).compareDocumentPosition(agents) &
                Node.DOCUMENT_POSITION_FOLLOWING
        ).toBeTruthy();

        const helper = within(agents).getByRole('listitem', {name: 'Agent helper'});

        expect(helper).toHaveTextContent('Support agent (this project)');
        expect(helper).toHaveTextContent('Slack: Send message (asks first)');
        expect(helper).toHaveTextContent('Everyone who can open this app can use it through the agent.');
        expect(helper).toHaveTextContent("In the preview the agent's tools act for real.");
        expect(helper).not.toHaveTextContent('Project deployment');

        const sales = within(agents).getByRole('listitem', {name: 'Agent sales'});

        expect(sales).toHaveTextContent('Sales agent (Sales)');
        expect(sales).toHaveTextContent('12, in another project');
        expect(sales).toHaveTextContent('This agent has no tools.');
        expect(sales).toHaveTextContent('This agent does not remember earlier messages.');

        expect(screen.getAllByText(NO_CHAT_SENTENCE)).toHaveLength(1);
    });

    it('shows the uuid of an agent the person cannot see', async () => {
        const hiddenAbilities = {...availableAbilities, label: null, source: null, state: 'HIDDEN', tools: []};

        stubGraphQl(answer({agents: [{...salesAgent, abilities: hiddenAbilities, projectName: null}]}));

        const onBlockedChange = renderCreate({plan: {...agentPlan, agents: [agentPlan.agents[1]]}});

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

        const sales = screen.getByRole('listitem', {name: 'Agent sales'});

        expect(sales).toHaveTextContent('a-2 (another project)');
        expect(sales).toHaveTextContent('You cannot see what this agent can do.');
    });

    it('shows the uuid and blocks Allow while the review is loading', async () => {
        stubGraphQl({...answer(), byteChefAppPlanReview: neverAnswer});

        const onBlockedChange = renderCreate({plan: agentPlan});

        await waitFor(() => expect(getReason()).toHaveTextContent('Checking the plan.'));

        const helper = screen.getByRole('listitem', {name: 'Agent helper'});

        expect(helper).toHaveTextContent('a-1 (this project)');
        expect(helper).not.toHaveTextContent('could not be loaded');
        expect(onBlockedChange).not.toHaveBeenCalledWith(false);
    });

    it('says that the tools could not be loaded when the review fails', async () => {
        stubGraphQl({
            ...answer(),
            byteChefAppPlanReview: () => {
                throw new Error('failed');
            },
        });

        const onBlockedChange = renderCreate({plan: agentPlan});

        await waitFor(() => expect(getReason()).toHaveTextContent('The plan could not be checked.'));

        expect(screen.getByRole('listitem', {name: 'Agent helper'})).toHaveTextContent(
            'What this agent can do could not be loaded.'
        );
        expect(onBlockedChange).not.toHaveBeenCalledWith(false);
    });

    it('names the agents once it is resolved and says that their tools are not kept', async () => {
        stubGraphQl(
            answerNames({
                agents: [{key: 'helper', label: 'Support agent', projectName: 'Office'}],
            })
        );

        renderCreate({plan: agentPlan}, true);

        expect(await screen.findByText('Support agent (this project)')).toBeInTheDocument();

        const sales = screen.getByRole('listitem', {name: 'Agent sales'});

        expect(sales).toHaveTextContent('a-2 (another project)');
        expect(sales).not.toHaveTextContent('could not be loaded');
        expect(screen.getByText(TOOLS_NOT_KEPT_SENTENCE)).toBeInTheDocument();
    });

    it('offers to check again when the tools of an agent could not be read', async () => {
        const problem = "Agent 'helper': what the agent can do could not be read. Try again.";
        const unreadableAgent = {...helperAgent, abilities: {...availableAbilities, state: 'UNREADABLE', tools: []}};
        const helperPlan = {...agentPlan, agents: [agentPlan.agents[0]]};

        stubGraphQl(answer({agents: [unreadableAgent], problems: [problem]}));

        const onBlockedChange = renderCreate({plan: helperPlan});

        expect(await screen.findByText(problem)).toBeInTheDocument();
        expect(onBlockedChange).not.toHaveBeenCalledWith(false);

        stubGraphQl(answer({agents: [helperAgent]}));

        await userEvent.click(screen.getByRole('button', {name: 'Retry'}));

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

        expect(screen.queryByText(problem)).not.toBeInTheDocument();
    });

    it('keeps the checked tools and says that the plan is checked again', async () => {
        stubGraphQl(answer({agents: [helperAgent, salesAgent]}));

        const queryClient = new QueryClient({defaultOptions: {queries: {retry: false}}});

        const onBlockedChange = vi.fn();

        renderWithoutProviders(
            <QueryClientProvider client={queryClient}>
                <CreateByteChefAppApprovalBody
                    args={{plan: agentPlan}}
                    blockedReasonId="reason"
                    onBlockedChange={onBlockedChange}
                    resolved={false}
                />
            </QueryClientProvider>
        );

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

        stubGraphQl({...answer(), byteChefAppPlanReview: neverAnswer});

        act(() => void queryClient.refetchQueries({queryKey: ['byteChefAppPlanReview']}));

        await waitFor(() => expect(getReason()).toHaveTextContent('Checking the plan again.'));

        expect(onBlockedChange).toHaveBeenLastCalledWith(true);

        const helper = screen.getByRole('listitem', {name: 'Agent helper'});

        expect(helper).toHaveTextContent('Support agent (this project)');
        expect(helper).toHaveTextContent('Slack: Send message (asks first)');
    });

    it('says nothing about agents when the plan has none', async () => {
        stubGraphQl(answer());

        const onBlockedChange = renderCreate({plan});

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

        expect(screen.queryByRole('region', {name: 'Agents'})).not.toBeInTheDocument();
        expect(screen.queryByText(NO_CHAT_SENTENCE)).not.toBeInTheDocument();
    });
});

describe('UpdateByteChefAppPlanApprovalBody', () => {
    const currentPlan = {
        ...plan,
        screens: ['A list of requests', 'A page with statistics'],
        tables: [{...plan.tables[0], operations: ['READ']}],
        workflows: [
            {key: 'notify', purpose: 'Tells the team', workflowUuid: 'w-1'},
            {key: 'escalate', purpose: 'Reminds the manager', workflowUuid: 'w-2'},
        ],
    };

    const args = {appId: 5, expectedPlanSha256: 'f'.repeat(64), plan};

    const change = "Data table 'requests': the app can now also add rows";

    const builderState = (overrides: Record<string, unknown> = {}) => ({
        byteChefAppBuilderState: {
            name: 'Equipment requests',
            neededAgents: [] as Record<string, unknown>[],
            plan: currentPlan,
            planSha256: 'f'.repeat(64),
            projectId: '3',
            tables: [{columns: [], key: 'requests', links: [], tableName: 'equipment_requests'}],
            workflows: [
                {key: 'notify', name: 'Notify team'},
                {key: 'escalate', name: 'Escalate'},
            ],
            ...overrides,
        },
    });

    beforeEach(() => {
        useWorkspaceStore.setState({currentWorkspaceId: 7});

        stubGraphQl({
            ...answer({changes: [change], projectName: 'Office'}),
            byteChefAppBuilderState: () => builderState(),
        });
    });

    it('asks for the review with the hash of its arguments', async () => {
        const onBlockedChange = renderUpdate(args);

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

        const reviewRequest = graphQlRequests.find((request) => request.operationName === 'byteChefAppPlanReview');

        expect(reviewRequest?.variables).toEqual({
            appId: '5',
            expectedPlanSha256: 'f'.repeat(64),
            plan,
            workspaceId: '7',
        });
    });

    it('shows what the change opens up before the plan', async () => {
        renderUpdate(args);

        const changes = await screen.findByRole('list', {name: 'What this change opens up or takes away'});

        expect(within(changes).getByText(change)).toBeInTheDocument();
        expect(
            changes.compareDocumentPosition(screen.getByText('A list of requests')) & Node.DOCUMENT_POSITION_FOLLOWING
        ).toBeTruthy();
    });

    it('marks a new agent, a changed deployment, another agent and a removed agent', async () => {
        const oldAgent = {abilities: {...availableAbilities, label: 'Old agent'}, key: 'old'};

        stubGraphQl({
            ...answer({
                agents: [helperAgent, salesAgent, {...helperAgent, key: 'guide'}],
                projectName: 'Office',
            }),
            byteChefAppBuilderState: () =>
                builderState({
                    neededAgents: [
                        {abilities: salesAgent.abilities, key: 'sales'},
                        {abilities: {...availableAbilities, label: 'First guide'}, key: 'guide'},
                        oldAgent,
                    ],
                    plan: {
                        ...currentPlan,
                        agents: [
                            {key: 'sales', projectDeploymentId: 9, workflowUuid: 'a-2'},
                            {key: 'guide', workflowUuid: 'a-3'},
                            {key: 'old', workflowUuid: 'a-4'},
                        ],
                    },
                }),
        });

        const onBlockedChange = renderUpdate({
            ...args,
            plan: {...agentPlan, agents: [...agentPlan.agents, {key: 'guide', workflowUuid: 'a-1'}]},
        });

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

        expect(screen.getByRole('listitem', {name: 'Agent helper, added'})).toHaveTextContent('Slack: Send message');

        const sales = screen.getByRole('listitem', {name: 'Agent sales'});

        expect(within(sales).getByText('Sales agent (Sales)').closest('li')).toHaveTextContent(/\)$/);
        expect(within(sales).getByText('12, in another project').closest('li')).toHaveTextContent(/Added$/);
        expect(within(sales).getByText('9, in another project').closest('li')).toHaveTextContent(/Removed$/);

        const guide = screen.getByRole('listitem', {name: 'Agent guide'});

        expect(within(guide).getByText('Support agent (this project)').closest('li')).toHaveTextContent(/Added$/);
        expect(within(guide).getByText('First guide (this project)').closest('li')).toHaveTextContent(/Removed$/);

        const old = screen.getByRole('listitem', {name: 'Agent old, removed'});

        expect(old).toHaveTextContent('Old agent (this project)');
        expect(old).not.toHaveTextContent('Slack: Send message');
    });

    it('shows a removed agent when no agent is left', async () => {
        stubGraphQl({
            ...answer({projectName: 'Office'}),
            byteChefAppBuilderState: () =>
                builderState({
                    neededAgents: [{abilities: availableAbilities, key: 'helper'}],
                    plan: {...currentPlan, agents: [{key: 'helper', workflowUuid: 'a-1'}]},
                }),
        });

        const onBlockedChange = renderUpdate(args);

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

        expect(screen.getByRole('listitem', {name: 'Agent helper, removed'})).toBeInTheDocument();
        expect(screen.queryByText(NO_CHAT_SENTENCE)).not.toBeInTheDocument();
    });

    it('marks what the plan adds and removes', async () => {
        const onBlockedChange = renderUpdate(args);

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

        const toItem = (text: string) => screen.getByText(text).closest('li');

        expect(toItem('A list of requests')).toHaveTextContent(/^A list of requests$/);
        expect(toItem('A form for a new request')).toHaveTextContent(/Added$/);
        expect(toItem('A page with statistics')).toHaveTextContent(/Removed$/);

        const requests = screen.getByRole('listitem', {name: 'Data table requests'});

        expect(within(requests).getByText('Create').closest('li')).toHaveTextContent(/Added$/);
        expect(within(requests).getByText('Create').closest('li')).toHaveClass('flex-wrap');
        expect(within(requests).getByText('Read').closest('li')).toHaveTextContent(/^Read$/);
        expect(within(requests).getByText('Sync to ERP').closest('li')).toHaveTextContent(/^Sync to ERP$/);

        expect(screen.getByRole('listitem', {name: 'Data table notes, added'})).toBeInTheDocument();
        expect(screen.getByRole('listitem', {name: 'Workflow approve, added'})).toBeInTheDocument();
        expect(screen.getByRole('listitem', {name: 'Workflow escalate, removed'})).toHaveTextContent('Escalate (w-2)');
        expect(screen.getByRole('listitem', {name: 'Workflow notify'})).toBeInTheDocument();
    });

    describe('with a link column', () => {
        const toLinkedPlan = (columns: string[]) => ({
            ...linkedPlan,
            tables: [{...linkedPlan.tables[0], links: {customer: {columns, dataTableId: 41, labelColumn: 'name'}}}],
        });

        const stubLinkedState = (planSha256 = 'f'.repeat(64)) =>
            stubGraphQl({
                ...answer({links: [reviewedLink]}),
                byteChefAppBuilderState: () =>
                    builderState({
                        plan: toLinkedPlan(['name', 'street']),
                        planSha256,
                        tables: [
                            {
                                columns: [],
                                key: 'requests',
                                links: [
                                    {
                                        column: 'customer',
                                        columns: [
                                            {name: 'name', type: 'STRING'},
                                            {name: 'street', type: 'STRING'},
                                        ],
                                        labelColumn: 'name',
                                        tableName: 'customers',
                                    },
                                ],
                                tableName: 'equipment_requests',
                            },
                        ],
                    }),
            });

        it('marks a new linked column as added and a dropped one as removed', async () => {
            stubLinkedState();

            const onBlockedChange = renderUpdate({...args, plan: linkedPlan});

            await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

            const toItem = (text: string) => screen.getByText(text).closest('li');

            expect(toItem('customer: city')).toHaveTextContent(/Added$/);
            expect(toItem('customer: street')).toHaveTextContent(/Removed$/);
            expect(toItem('customer: name')).toHaveTextContent(/^customer: name$/);
            expect(toItem("customer: links to 'customers' (data table 41)")).not.toHaveTextContent(/Added|Removed/);
            expect(screen.getByText(READ_SENTENCE)).toBeInTheDocument();
        });

        it('marks a link to another table of the same name as changed', async () => {
            stubLinkedState();

            const links = {customer: {columns: ['name', 'city'], dataTableId: 51, labelColumn: 'name'}};

            const onBlockedChange = renderUpdate({
                ...args,
                plan: {...linkedPlan, tables: [{...linkedPlan.tables[0], links}]},
            });

            await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

            const toItem = (id: number) =>
                screen.getByText(`customer: links to 'customers' (data table ${id})`).closest('li');

            expect(toItem(51)).toHaveTextContent(/Added$/);
            expect(toItem(41)).toHaveTextContent(/Removed$/);
        });

        it('does not mark an unchanged link while the review is pending', async () => {
            const linkedState = () =>
                builderState({
                    plan: {...linkedPlan, screens: ['An old screen']},
                    tables: [
                        {
                            columns: [],
                            key: 'requests',
                            links: [
                                {
                                    column: 'customer',
                                    columns: [{name: 'name', type: 'STRING'}],
                                    labelColumn: 'name',
                                    tableName: 'customers',
                                },
                            ],
                            tableName: 'equipment_requests',
                        },
                    ],
                });

            stubGraphQl({...answer(), byteChefAppBuilderState: linkedState, byteChefAppPlanReview: neverAnswer});

            renderUpdate({...args, plan: linkedPlan});

            expect(await screen.findByText('An old screen')).toBeInTheDocument();

            const linkTargets = screen.getAllByText(/^customer: links to/);

            expect(linkTargets).toHaveLength(1);
            expect(linkTargets[0].closest('li')).not.toHaveTextContent(/Added|Removed/);
        });

        it('names no table from a review of a plan that was replaced', async () => {
            stubLinkedState('e'.repeat(64));

            renderUpdate({...args, plan: linkedPlan});

            await waitFor(() => expect(getReason()).toHaveTextContent('The app was changed after this card was made.'));

            expect(screen.getByText(UNNAMED_READ_SENTENCE)).toBeInTheDocument();
            expect(screen.queryByText(READ_SENTENCE)).not.toBeInTheDocument();
        });

        it('says of a removed table nothing that it opens', async () => {
            stubLinkedState();

            const onBlockedChange = renderUpdate({...args, plan: {...linkedPlan, tables: []}});

            await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

            expect(screen.getByRole('listitem', {name: 'Data table requests, removed'})).toBeInTheDocument();
            expect(screen.queryByText(/^With each row|^Everyone who can use the app/)).not.toBeInTheDocument();
        });
    });

    describe('with a file column', () => {
        const readableTable = {...existingFileTable, writableColumns: ['title']};

        const stubFileState = (currentTable: Record<string, unknown> = readableTable, planSha256 = 'f'.repeat(64)) =>
            stubGraphQl({
                ...answer({
                    changes: ["Data table 'reports': people can now also add files to 'photo'"],
                    fileColumnNames: {reports: ['photo']},
                }),
                byteChefAppBuilderState: () =>
                    builderState({
                        plan: toFilePlan(currentTable),
                        planSha256,
                        tables: [
                            {
                                columns: [
                                    {name: 'title', type: 'STRING'},
                                    {name: 'photo', type: 'FILE'},
                                ],
                                key: 'reports',
                                links: [],
                                tableName: 'reports',
                            },
                        ],
                        workflows: [],
                    }),
            });

        const getField = (label: string) => {
            const reports = screen.getByRole('listitem', {name: 'Data table reports'});

            return within(within(reports).getByText(label).parentElement!);
        };

        it('marks a file column that becomes writable only there and says who can add files', async () => {
            stubFileState();

            const onBlockedChange = renderUpdate({...args, plan: toFilePlan(existingFileTable)});

            await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

            expect(getField('Readable columns').getByText('photo (File)').closest('li')).toHaveTextContent(
                /^photo \(File\)$/
            );
            expect(getField('Writable columns').getByText('photo (File)').closest('li')).toHaveTextContent(/Added$/);
            expect(screen.getByText(OPEN_FILES_SENTENCE)).toBeVisible();
            expect(screen.getByText(ADD_FILES_SENTENCE)).toBeVisible();
        });

        it('says that everyone can open the files when the plan drops the owner column', async () => {
            stubFileState({...readableTable, ownerColumn: 'requester'});

            const onBlockedChange = renderUpdate({...args, plan: toFilePlan(readableTable)});

            await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

            expect(getField('Owner column').getByText('requester').closest('li')).toHaveTextContent(/Removed$/);
            expect(screen.getByText(OPEN_FILES_SENTENCE)).toBeVisible();
            expect(screen.queryByText(OWN_FILES_SENTENCE)).not.toBeInTheDocument();
        });

        it('names the type of a file column that the plan drops', async () => {
            stubFileState();

            const onBlockedChange = renderUpdate({
                ...args,
                plan: toFilePlan({...readableTable, columns: ['title']}),
            });

            await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

            expect(getField('Readable columns').getByText('photo (File)').closest('li')).toHaveTextContent(/Removed$/);
        });

        it('says nothing about files from a review of a plan that was replaced', async () => {
            stubFileState(readableTable, 'e'.repeat(64));

            renderUpdate({...args, plan: toFilePlan(existingFileTable)});

            await waitFor(() => expect(getReason()).toHaveTextContent('The app was changed after this card was made.'));

            expect(screen.queryByText(OPEN_FILES_SENTENCE)).not.toBeInTheDocument();
            expect(screen.queryByText('photo (File)')).not.toBeInTheDocument();
        });

        it('says of a removed table nothing about its files', async () => {
            stubFileState();

            const onBlockedChange = renderUpdate({...args, plan: toFilePlan()});

            await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

            expect(screen.getByRole('listitem', {name: 'Data table reports, removed'})).toBeInTheDocument();
            expect(screen.queryByText(OPEN_FILES_SENTENCE)).not.toBeInTheDocument();
        });
    });

    it('names the app and its project', async () => {
        renderUpdate(args);

        expect(await screen.findByText('Equipment requests (app 5)')).toBeInTheDocument();
        expect(await screen.findByText('Office (project 3)')).toBeInTheDocument();
    });

    it.each([
        {...OPEN_STEPS_CASES[0], changedPlan: {...plan, workflows: [plan.workflows[1]]}},
        ...OPEN_STEPS_CASES.map((openStepsCase) => ({...openStepsCase, changedPlan: plan})),
    ])('says only what goes without another card: $sentence', async ({changedPlan, sentence, ...openSteps}) => {
        stubGraphQl({
            ...answer({...openSteps, projectName: 'Office'}),
            byteChefAppBuilderState: () => builderState(),
        });

        const onBlockedChange = renderUpdate({...args, plan: changedPlan});

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

        expect(screen.getByText(/The assistant may still/)).toHaveTextContent(sentence);
        expect(screen.queryByText(DEPLOY_SENTENCE)).not.toBeInTheDocument();
    });

    it('says that the assistant can then change the screen in this chat', () => {
        renderUpdate(args);

        expect(screen.getByText(CHANGE_ALLOWED_SENTENCE)).toBeInTheDocument();
    });

    it('says nothing about publishing or deploying when the changed plan would ask for both', async () => {
        stubGraphQl({
            ...answer({projectName: 'Office'}),
            byteChefAppBuilderState: () => builderState({planDeploymentOpen: true, planPublishOpen: true}),
        });

        const onBlockedChange = renderUpdate(args);

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

        expect(screen.queryByText(/without asking again|deploys it in Development/)).not.toBeInTheDocument();
    });

    describe('with a built workflow that the plan names without its uuid', () => {
        const keptPlan = {...plan, workflows: [{key: 'escalate', purpose: 'Reminds the manager'}]};

        const renderKept = async (workflowNames: Record<string, string>) => {
            stubGraphQl({
                ...answer({
                    builtWorkflowKeys: ['escalate'],
                    projectName: 'Office',
                    workflowNames: workflowNames as never,
                }),
                byteChefAppBuilderState: () => builderState(),
            });

            const onBlockedChange = renderUpdate({...args, plan: keptPlan});

            await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

            return screen.getByRole('listitem', {name: 'Workflow escalate'});
        };

        it('shows it as existing and kept', async () => {
            const escalate = await renderKept({escalate: 'Escalate'});

            expect(escalate).toHaveTextContent('Existing');
            expect(escalate).toHaveTextContent('Escalate (w-2)');
            expect(escalate).not.toHaveTextContent(/New|Added|Removed/);
        });

        it('says when it is no longer in the project', async () => {
            const escalate = await renderKept({});

            expect(escalate).toHaveTextContent('No longer in the project');
            expect(escalate).not.toHaveTextContent(/New|Existing|Added|Removed/);
        });
    });

    it('does not say that a built workflow is gone when the review has problems', async () => {
        stubGraphQl({
            ...answer({builtWorkflowKeys: ['escalate'], problems: ['The app needs a name'], projectName: 'Office'}),
            byteChefAppBuilderState: () => builderState(),
        });

        renderUpdate({...args, plan: {...plan, workflows: [{key: 'escalate', purpose: 'Reminds the manager'}]}});

        await screen.findByText('The app needs a name');

        const escalate = screen.getByRole('listitem', {name: 'Workflow escalate'});

        expect(escalate).toHaveTextContent('Existing');
        expect(escalate).not.toHaveTextContent('No longer in the project');
    });

    describe('when the app has another plan than the card', () => {
        const CHANGED = 'The app was changed after this card was made. Ask the assistant to change the plan again.';

        const otherState = () => builderState({planSha256: 'e'.repeat(64)});

        const renderWithClient = (queryClient: QueryClient) => {
            const onBlockedChange = vi.fn();

            renderWithoutProviders(
                <QueryClientProvider client={queryClient}>
                    <UpdateByteChefAppPlanApprovalBody
                        args={args}
                        blockedReasonId="reason"
                        onBlockedChange={onBlockedChange}
                        resolved={false}
                    />
                </QueryClientProvider>
            );

            return onBlockedChange;
        };

        it('blocks Allow and marks no changes against the other plan', async () => {
            stubGraphQl({...answer({projectName: 'Office'}), byteChefAppBuilderState: otherState});

            const onBlockedChange = renderUpdate(args);

            await waitFor(() => expect(getReason()).toHaveTextContent(CHANGED));

            expect(screen.queryByText('Removed')).not.toBeInTheDocument();
            expect(onBlockedChange).not.toHaveBeenCalledWith(false);
        });

        it('waits while a cached state is loaded again', async () => {
            const queryClient = new QueryClient({defaultOptions: {queries: {retry: false}}});

            queryClient.setQueryData(['byteChefAppBuilderState', {appId: '5'}], otherState());

            let answerState: (value: unknown) => void = () => {};

            stubGraphQl({
                ...answer({projectName: 'Office'}),
                byteChefAppBuilderState: () => new Promise((resolve) => (answerState = resolve)),
            });

            const onBlockedChange = renderWithClient(queryClient);

            await screen.findByText('Office (project 3)');

            expect(getReason()).toHaveTextContent('Checking the plan again.');
            expect(onBlockedChange).not.toHaveBeenCalledWith(false);

            await act(async () => answerState(builderState()));

            await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));
        });

        it('blocks Allow again when the app is changed while the card is open', async () => {
            const queryClient = new QueryClient({defaultOptions: {queries: {retry: false}}});

            const onBlockedChange = renderWithClient(queryClient);

            await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

            stubGraphQl({...answer({projectName: 'Office'}), byteChefAppBuilderState: otherState});

            await act(async () => queryClient.refetchQueries({queryKey: ['byteChefAppBuilderState']}));

            await waitFor(() => expect(getReason()).toHaveTextContent(CHANGED));

            expect(onBlockedChange).toHaveBeenLastCalledWith(true);
        });

        it.each(['byteChefAppBuilderState', 'byteChefAppPlanReview'])(
            'blocks Allow while %s is fetched again',
            async (operationName) => {
                const queryClient = new QueryClient({defaultOptions: {queries: {retry: false}}});

                const onBlockedChange = renderWithClient(queryClient);

                await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

                stubGraphQl({
                    ...answer({projectName: 'Office'}),
                    byteChefAppBuilderState: builderState,
                    [operationName]: neverAnswer,
                });

                act(() => void queryClient.refetchQueries({queryKey: [operationName]}));

                await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(true));

                expect(getReason()).toHaveTextContent('Checking the plan again.');
            }
        );

        it('shows no checked agents when the app was changed after the card', async () => {
            stubGraphQl({
                ...answer({agents: [helperAgent], projectName: 'Office'}),
                byteChefAppBuilderState: otherState,
            });

            renderUpdate({...args, plan: {...agentPlan, agents: [agentPlan.agents[0]]}});

            await waitFor(() => expect(getReason()).toHaveTextContent(CHANGED));

            const helper = screen.getByRole('listitem', {name: 'Agent helper'});

            expect(helper).toHaveTextContent('a-1 (this project)');
            expect(helper).not.toHaveTextContent('Slack: Send message');
        });
    });

    it('blocks Allow while the plan it is compared with cannot be loaded', async () => {
        stubGraphQl(answer({projectName: 'Office'}));

        const onBlockedChange = renderUpdate(args);

        expect(await screen.findByRole('button', {name: 'Retry'})).toBeInTheDocument();
        expect(onBlockedChange).not.toHaveBeenCalledWith(false);
    });

    it('blocks Allow when the current plan cannot be read', async () => {
        stubGraphQl({
            ...answer({projectName: 'Office'}),
            byteChefAppBuilderState: () => ({
                byteChefAppBuilderState: {...builderState().byteChefAppBuilderState, plan: {publicLink: true}},
            }),
        });

        const onBlockedChange = renderUpdate(args);

        await waitFor(() =>
            expect(getReason()).toHaveTextContent(
                'The current plan of the app cannot be read, so the changes cannot be shown.'
            )
        );

        expect(onBlockedChange).not.toHaveBeenCalledWith(false);
    });

    it.each([
        ['no app', {expectedPlanSha256: 'f', plan}],
        ['no hash', {appId: 5, plan}],
    ])('cannot be read with %s', (_case, incompleteArgs) => {
        renderUpdate(incompleteArgs);

        expect(getReason()).toHaveTextContent('The arguments of this call cannot be read');
        expect(graphQlRequests).toEqual([]);
    });

    it('names the app and its project once it is resolved', async () => {
        stubGraphQl(answerNames({appName: 'Equipment', projectId: '3', projectName: 'Office'}));

        renderUpdate(args, true);

        expect(screen.getByText('App 5')).toBeInTheDocument();

        expect(await screen.findByText('Equipment (app 5)')).toBeInTheDocument();
        expect(screen.getByText('Office (project 3)')).toBeInTheDocument();
        expect(graphQlRequests.at(-1)?.variables).toEqual({appId: '5', plan, workspaceId: '7'});
        expect(screen.getByRole('listitem', {name: 'Workflow approve'})).toBeInTheDocument();
    });
});

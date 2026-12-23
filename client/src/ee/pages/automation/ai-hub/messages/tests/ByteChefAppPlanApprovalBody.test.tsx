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

const review = {
    builtWorkflowKeys: [] as string[],
    changes: [] as string[],
    planDeploymentOpen: false,
    planPublishOpen: false,
    problems: [] as string[],
    projectName: null as string | null,
    tableNames: {requests: 'equipment_requests'},
    triggeredWorkflowNames: {requests: ['Sync to ERP']},
    workflowNames: {notify: 'Notify team'},
};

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
        expect(notes).toHaveTextContent('body (STRING)');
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

    it('makes no request once it is resolved and shows the plan of its arguments', () => {
        renderCreate({plan}, true);

        expect(graphQlRequests).toEqual([]);
        expect(getReason()).toBeNull();
        expect(screen.getByText('Equipment requests')).toBeInTheDocument();
        expect(screen.getByRole('listitem', {name: 'Data table requests'})).toHaveTextContent('Data table 40');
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
            plan: currentPlan,
            planSha256: 'f'.repeat(64),
            projectId: '3',
            tables: [{key: 'requests', tableName: 'equipment_requests'}],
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

            expect(getReason()).toHaveTextContent('Checking the plan.');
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

                expect(getReason()).toHaveTextContent('Checking the plan.');
            }
        );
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

    it('makes no request once it is resolved', () => {
        renderUpdate(args, true);

        expect(graphQlRequests).toEqual([]);
        expect(screen.getByText('App 5')).toBeInTheDocument();
        expect(screen.getByRole('listitem', {name: 'Workflow approve'})).toBeInTheDocument();
    });
});

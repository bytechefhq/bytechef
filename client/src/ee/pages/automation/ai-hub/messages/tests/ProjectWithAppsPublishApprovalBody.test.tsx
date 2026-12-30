import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {graphQlRequests, neverAnswer, stubGraphQl} from '@/shared/util/graphql-test-utils';
import {monacoDiffEditorStub} from '@/shared/util/monaco-test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, render, screen, waitFor, within} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ProjectWithAppsPublishApprovalBody from '../ProjectWithAppsPublishApprovalBody';

const CHANGED_AFTER_CARD = 'The project changed after this card was made. Ask the assistant to publish again.';

const hoisted = vi.hoisted(() => ({getProject: vi.fn()}));

vi.mock('@/shared/middleware/graphqlFetcher', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphqlFetcher')),
    fetcher: (await import('@/shared/util/graphql-test-utils')).stubbedFetcher,
}));

vi.mock('@/shared/queries/automation/projects.queries', async () => {
    const {useQuery} = await import('@tanstack/react-query');

    return {
        useGetProjectQuery: (id: number, _initialData: unknown, enabled: boolean) =>
            useQuery({enabled, queryFn: () => hoisted.getProject(id), queryKey: ['project', id]}),
    };
});

vi.mock('@/pages/automation/apps/hooks/useAppWorkflowNames', () => ({
    default: () => ({workflowItems: [], workflowLabel: () => 'Billing / Approve'}),
}));

vi.mock('@/shared/components/version-workflow-changes/WorkflowChangeCanvasTab', () => ({
    WorkflowChangeCanvasToolbar: () => null,
    default: () => null,
}));

vi.mock('@/shared/components/MonacoDiffEditorWrapper', () => import('@/shared/util/monaco-test-utils'));

const emptyNeeds = {agents: [], apiCollections: [], connections: [], tables: [], workflows: []};

const UNREAD_KEY = 'app:u5:unread:1';
const OUTDATED_KEY = 'app:u6:outdated:1';

const args = {contentKeys: [OUTDATED_KEY], description: 'First version', projectId: 3, unreadKeys: [UNREAD_KEY]};

const reviews = [
    {appId: '5', contentKey: UNREAD_KEY, details: null, name: 'Requests', state: 'SOURCE_UNREAD'},
    {appId: '6', contentKey: OUTDATED_KEY, details: null, name: 'Portal', state: 'CHANGED'},
    {appId: '7', contentKey: null, details: null, name: 'Stock', state: 'LEFT_OUT'},
];

const publishSource = {
    acceptedNeeds: {
        ...emptyNeeds,
        workflows: [{inputSchema: null, key: 'approve', outputSchema: null, projectUuid: 'p', workflowUuid: 'w'}],
    },
    acceptedSha256: 'a',
    acceptedSource: 'const a\u200B = 1;',
    appId: '5',
    appName: 'Requests',
    contentKey: UNREAD_KEY,
    publishedNeeds: emptyNeeds,
    publishedProjectVersion: 1,
    publishedSource: 'const a = 0;',
    publishedSourceMissing: false,
};

const answers = {
    MyWorkspaceScopes: () => ({myWorkspaceScopes: ['APP_MANAGE', 'PROJECT_PUBLISH', 'WORKFLOW_EDIT', 'WORKFLOW_VIEW']}),
    byteChefAppPublishSource: () => ({byteChefAppPublishSource: publishSource}),
    projectAppPublishReview: () => ({projectAppPublishReview: reviews}),
    projectVersionWorkflowChange: () => ({
        projectVersionWorkflowChange: {
            baseVersion: 1,
            changeType: 'MODIFIED',
            changes: [
                {
                    kind: 'MODIFIED',
                    label: 'Send\u200B message',
                    name: 'slack_1',
                    parentPath: null,
                    target: 'TASK',
                    type: 'slack/v1/sendMessage',
                    valueChanges: [{newValue: 'b\u2066', oldValue: 'a', path: 'parameters.text'}],
                },
            ],
            label: 'Notify\u202E team',
            newDefinition: '{}',
            oldDefinition: '{}',
            version: 2,
            workflowUuid: 'w-1',
        },
    }),
    projectVersionWorkflowChanges: () => ({
        projectVersionWorkflowChanges: {
            baseProjectVersion: 1,
            projectVersion: 2,
            workflows: [{changeCount: 2, changeType: 'MODIFIED', label: 'Notify\u202E team', workflowUuid: 'w-1'}],
        },
    }),
};

let queryClient: QueryClient;

const renderBody = (bodyArgs: Record<string, unknown> = args, resolved = false) => {
    const onBlockedChange = vi.fn();

    render(
        <QueryClientProvider client={queryClient}>
            <ProjectWithAppsPublishApprovalBody
                args={bodyArgs}
                blockedReasonId="reason"
                onBlockedChange={onBlockedChange}
                resolved={resolved}
            />
        </QueryClientProvider>
    );

    return onBlockedChange;
};

const getReason = () => document.getElementById('reason');

describe('ProjectWithAppsPublishApprovalBody', () => {
    beforeEach(() => {
        queryClient = new QueryClient({defaultOptions: {queries: {retry: false}}});

        hoisted.getProject.mockReset().mockResolvedValue({id: 3, lastProjectVersion: 2, name: 'Office'});
        monacoDiffEditorStub.fails = false;
        monacoDiffEditorStub.mounts = true;

        useWorkspaceStore.setState({currentWorkspaceId: 7});

        stubGraphQl(answers);
    });

    it('shows the project, its changed workflows, every app and the unread source', async () => {
        const onBlockedChange = renderBody();

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

        expect(screen.getByText('Office (project 3)')).toBeInTheDocument();
        expect(screen.getByText('First version')).toBeInTheDocument();
        expect(screen.getByText('Notify<U+202E> team')).toBeInTheDocument();

        const apps = screen.getByRole('list', {name: 'Apps'});

        expect(apps).toHaveTextContent('Requests');
        expect(apps).toHaveTextContent('Portal');
        expect(apps).toHaveTextContent('Allowing this publishes it with the last accepted version.');
        expect(apps).toHaveTextContent('Left out: its draft was never accepted.');

        expect(screen.getByTestId('original-source')).toHaveTextContent('const a = 0;');
        expect(screen.getByTestId('current-source')).toHaveTextContent('const a<U+200B> = 1;');
        expect(screen.getByText('Billing / Approve')).toBeInTheDocument();
        expect(
            screen.getByText('Allowing this confirms that you have read every source shown here.')
        ).toBeInTheDocument();
        expect(screen.queryByRole('checkbox')).not.toBeInTheDocument();
        expect(
            screen.getByText(
                'Allowing this publishes the workflows as they are at that moment, also changes made after this list was loaded.'
            )
        ).toBeInTheDocument();
        expect(
            screen.getByText('The version also includes the agents and data syncs of the project.')
        ).toBeInTheDocument();
        expect(getReason()).toBeNull();
    });

    it('shows the hidden characters of a changed workflow in its dialog', async () => {
        renderBody();

        await userEvent.click(await screen.findByRole('button', {name: 'Open changes of Notify<U+202E> team'}));

        const dialog = await screen.findByRole('dialog');

        expect(await within(dialog).findByText('Notify<U+202E> team')).toBeInTheDocument();
        expect(within(dialog).getByText('Send<U+200B> message')).toBeInTheDocument();
        expect(within(dialog).getByText('a \u2192 b<U+2066>')).toBeInTheDocument();
    });

    it('names an app whose agent is missing and lets a person publish anyway', async () => {
        stubGraphQl({
            ...answers,
            projectAppPublishReview: () => ({
                projectAppPublishReview: [reviews[0], {...reviews[1], state: 'AGENT_MISSING'}],
            }),
        });

        const onBlockedChange = renderBody();

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

        expect(screen.getByText('An agent it needs is not in the draft of the project.')).toBeInTheDocument();
    });

    it('compares the keys as sets', async () => {
        const onBlockedChange = renderBody({...args, contentKeys: [OUTDATED_KEY, OUTDATED_KEY]});

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));
    });

    it.each([
        ['another unread key', {...args, unreadKeys: ['app:u5:unread:0']}],
        ['a missing unread key', {...args, unreadKeys: []}],
        ['a missing content key', {...args, contentKeys: []}],
        ['a content key too many', {...args, contentKeys: [OUTDATED_KEY, 'app:u9:outdated:1']}],
        ['an unread key among the content keys', {...args, contentKeys: [OUTDATED_KEY, UNREAD_KEY], unreadKeys: []}],
    ])('blocks Allow for %s', async (_case, bodyArgs) => {
        const onBlockedChange = renderBody(bodyArgs);

        await waitFor(() => expect(getReason()).toHaveTextContent(CHANGED_AFTER_CARD));

        expect(onBlockedChange).not.toHaveBeenCalledWith(false);
    });

    it('blocks Allow again and announces it when a refetch replaces the source', async () => {
        const onBlockedChange = renderBody();

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

        stubGraphQl({
            ...answers,
            byteChefAppPublishSource: () => ({
                byteChefAppPublishSource: {
                    ...publishSource,
                    acceptedSource: 'const b = 1;',
                    contentKey: 'app:u5:unread:2',
                },
            }),
        });

        await act(async () => queryClient.refetchQueries());

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(true));

        expect(screen.getByRole('alert')).toHaveTextContent(CHANGED_AFTER_CARD);
        expect(screen.getByText('This source changed while it was shown. Read it again.')).toBeInTheDocument();
    });

    it('blocks Allow until the difference is on the screen', async () => {
        monacoDiffEditorStub.mounts = false;

        const onBlockedChange = renderBody();

        await screen.findByTestId('current-source');

        expect(getReason()).toHaveTextContent('Loading the source.');
        expect(onBlockedChange).not.toHaveBeenCalledWith(false);
    });

    it.each(['byteChefAppPublishSource', 'projectAppPublishReview', 'projectVersionWorkflowChanges'])(
        'blocks Allow while %s is pending',
        async (operationName) => {
            stubGraphQl({...answers, [operationName]: neverAnswer});

            const onBlockedChange = renderBody();

            await waitFor(() =>
                expect(graphQlRequests.map((request) => request.operationName)).toContain(operationName)
            );

            expect(getReason()).toHaveTextContent('Checking the project.');
            expect(onBlockedChange).not.toHaveBeenCalledWith(false);
        }
    );

    it.each(['byteChefAppPublishSource', 'projectAppPublishReview', 'projectVersionWorkflowChanges'])(
        'offers Retry when %s failed',
        async (operationName) => {
            stubGraphQl({
                ...answers,
                [operationName]: () => {
                    throw new Error('down');
                },
            });

            const onBlockedChange = renderBody();

            await waitFor(() => expect(getReason()).toHaveTextContent('The project could not be checked.'));

            expect(onBlockedChange).not.toHaveBeenCalledWith(false);

            stubGraphQl(answers);

            const retryButtons = screen.getAllByRole('button', {name: 'Retry'});

            act(() => retryButtons[retryButtons.length - 1].click());

            await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));
        }
    );

    it.each([
        [['PROJECT_PUBLISH', 'WORKFLOW_EDIT'], 'You do not have the right to view workflows (WORKFLOW_VIEW).'],
        [['PROJECT_PUBLISH', 'WORKFLOW_VIEW'], 'You do not have the right to edit workflows (WORKFLOW_EDIT).'],
        [['WORKFLOW_EDIT', 'WORKFLOW_VIEW'], 'You do not have the right to publish projects (PROJECT_PUBLISH).'],
        [
            [],
            'You do not have the right to view workflows (WORKFLOW_VIEW), to edit workflows (WORKFLOW_EDIT), and to publish projects (PROJECT_PUBLISH).',
        ],
    ])('names the missing rights beforehand for the scopes %j', async (projectScopes, reason) => {
        stubGraphQl({
            ...answers,
            MyWorkspaceScopes: ({environment}) => ({
                myWorkspaceScopes: environment === undefined ? projectScopes : ['APP_MANAGE'],
            }),
        });

        const onBlockedChange = renderBody();

        await waitFor(() => expect(getReason()).toHaveTextContent(reason));

        expect(screen.queryByRole('button', {name: 'Retry'})).not.toBeInTheDocument();
        expect(hoisted.getProject).not.toHaveBeenCalled();
        expect(graphQlRequests.map((request) => request.operationName)).toEqual([
            'MyWorkspaceScopes',
            'MyWorkspaceScopes',
        ]);
        expect(onBlockedChange).not.toHaveBeenCalledWith(false);
    });

    it('waits for the rights on the project and offers Retry when they cannot be loaded', async () => {
        let failRights: (error: Error) => void = () => {};

        stubGraphQl({
            ...answers,
            MyWorkspaceScopes: ({environment}) =>
                environment === undefined
                    ? new Promise((_resolve, reject) => (failRights = reject))
                    : {myWorkspaceScopes: ['APP_MANAGE']},
        });

        const onBlockedChange = renderBody();

        await waitFor(() => expect(graphQlRequests).toHaveLength(2));

        expect(getReason()).toHaveTextContent('Checking your permissions.');

        await act(async () => failRights(new Error('down')));

        await waitFor(() => expect(getReason()).toHaveTextContent('Your permissions could not be checked.'));

        stubGraphQl(answers);

        act(() => screen.getByRole('button', {name: 'Retry'}).click());

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));
    });

    it('offers Retry when a check fails for another reason than a missing right', async () => {
        stubGraphQl({
            ...answers,
            MyWorkspaceScopes: () => ({
                myWorkspaceScopes: ['APP_MANAGE', 'PROJECT_PUBLISH', 'WORKFLOW_EDIT', 'WORKFLOW_VIEW'],
            }),
            projectAppPublishReview: () => {
                throw new Error('down');
            },
        });

        renderBody();

        await waitFor(() => expect(getReason()).toHaveTextContent('The project could not be checked.'));

        expect(screen.getByRole('button', {name: 'Retry'})).toBeInTheDocument();
    });

    it('blocks Allow while the project is pending', async () => {
        hoisted.getProject.mockReturnValue(new Promise(() => {}));

        const onBlockedChange = renderBody();

        await screen.findByTestId('current-source');

        expect(getReason()).toHaveTextContent('Checking the project.');
        expect(onBlockedChange).not.toHaveBeenCalledWith(false);
    });

    it.each(['project', 'projectVersionWorkflowChanges'])(
        'blocks Allow while the cached %s is loaded again',
        async (queryName) => {
            const onBlockedChange = renderBody();

            await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

            hoisted.getProject.mockReturnValue(new Promise(() => {}));
            stubGraphQl({...answers, projectVersionWorkflowChanges: neverAnswer});

            act(() => void queryClient.refetchQueries({queryKey: [queryName]}));

            await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(true));

            expect(getReason()).toHaveTextContent('Checking the project.');
            expect(screen.getByText('Notify<U+202E> team')).toBeInTheDocument();
        }
    );

    it('announces a workflow list that replaces the shown one', async () => {
        const onBlockedChange = renderBody();

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

        expect(screen.queryByText(/The list of workflows changed/)).not.toBeInTheDocument();

        stubGraphQl({
            ...answers,
            projectVersionWorkflowChanges: () => ({
                projectVersionWorkflowChanges: {baseProjectVersion: 1, projectVersion: 2, workflows: []},
            }),
        });

        await act(async () => queryClient.refetchQueries({queryKey: ['projectVersionWorkflowChanges']}));

        const announcement = await screen.findByText(
            'The list of workflows changed while it was shown. Check it again.'
        );

        expect(announcement).toHaveAttribute('role', 'status');
    });

    it('blocks Allow when the source cannot be shown', async () => {
        monacoDiffEditorStub.fails = true;

        vi.spyOn(console, 'error').mockImplementation(() => {});

        const onBlockedChange = renderBody();

        await waitFor(() => expect(getReason()).toHaveTextContent('The source could not be shown. Reload the page.'));

        expect(onBlockedChange).not.toHaveBeenCalledWith(false);
    });

    it('counts the source as not shown after a failed refetch until its difference has loaded again', async () => {
        const onBlockedChange = renderBody();

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

        stubGraphQl({
            ...answers,
            byteChefAppPublishSource: () => {
                throw new Error('down');
            },
        });

        await act(async () => queryClient.refetchQueries({queryKey: ['byteChefAppPublishSource']}));

        await waitFor(() => expect(getReason()).toHaveTextContent('The project could not be checked.'));

        monacoDiffEditorStub.mounts = false;

        stubGraphQl(answers);

        await act(async () => queryClient.refetchQueries({queryKey: ['byteChefAppPublishSource']}));

        await waitFor(() => expect(getReason()).toHaveTextContent('Loading the source.'));

        expect(onBlockedChange).toHaveBeenLastCalledWith(true);
    });

    it('mounts one difference at a time and names the sources that are still to be opened', async () => {
        stubGraphQl({
            ...answers,
            byteChefAppPublishSource: ({appId}) => ({
                byteChefAppPublishSource: {
                    ...publishSource,
                    acceptedSource: `const app = ${appId};`,
                    appId,
                    contentKey: appId === '5' ? UNREAD_KEY : 'app:u8:unread:1',
                },
            }),
            projectAppPublishReview: () => ({
                projectAppPublishReview: [
                    ...reviews,
                    {
                        appId: '8',
                        contentKey: 'app:u8:unread:1',
                        details: null,
                        name: 'Holidays',
                        state: 'SOURCE_UNREAD',
                    },
                ],
            }),
        });

        const onBlockedChange = renderBody({...args, unreadKeys: [UNREAD_KEY, 'app:u8:unread:1']});

        await waitFor(() => expect(getReason()).toHaveTextContent('Still to be opened: Holidays.'));

        expect(screen.getAllByTestId('current-source')).toHaveLength(1);
        expect(onBlockedChange).not.toHaveBeenCalledWith(false);

        act(() => screen.getByRole('button', {name: 'Show the source of Holidays'}).click());

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

        expect(screen.getByTestId('current-source')).toHaveTextContent('const app = 8;');
    });

    it('blocks Allow when the project could not be loaded', async () => {
        hoisted.getProject.mockRejectedValue(new Error('down'));

        const onBlockedChange = renderBody();

        await waitFor(() => expect(getReason()).toHaveTextContent('The project could not be checked.'));

        expect(onBlockedChange).not.toHaveBeenCalledWith(false);
    });

    it('asks nothing but the rights without APP_MANAGE and says so', async () => {
        stubGraphQl({...answers, MyWorkspaceScopes: () => ({myWorkspaceScopes: ['PROJECT_PUBLISH']})});

        const onBlockedChange = renderBody();

        await waitFor(() =>
            expect(getReason()).toHaveTextContent('Only someone who can manage apps in Development can allow this.')
        );

        expect(graphQlRequests.map((request) => request.operationName)).toEqual(['MyWorkspaceScopes']);
        expect(hoisted.getProject).not.toHaveBeenCalled();
        expect(onBlockedChange).not.toHaveBeenCalledWith(false);
    });

    it.each([
        ['an unknown argument', {...args, syncWithGit: true}],
        ['keys that are no list', {...args, unreadKeys: UNREAD_KEY}],
        ['no project', {contentKeys: [], unreadKeys: []}],
    ])('shows the arguments raw and blocks Allow for %s', (_case, bodyArgs) => {
        const onBlockedChange = renderBody(bodyArgs);

        expect(getReason()).toHaveTextContent('The arguments of this call cannot be read, so it cannot be allowed.');
        expect(screen.getByLabelText('Arguments')).toBeInTheDocument();
        expect(graphQlRequests).toEqual([]);
        expect(onBlockedChange).toHaveBeenLastCalledWith(true);
    });

    it('makes no request once it is resolved and shows what was decided', () => {
        renderBody(args, true);

        expect(graphQlRequests).toEqual([]);
        expect(hoisted.getProject).not.toHaveBeenCalled();
        expect(screen.getByText('Project 3')).toBeInTheDocument();
        expect(screen.getByText('First version')).toBeInTheDocument();
        expect(screen.getByText(UNREAD_KEY)).toBeInTheDocument();
        expect(screen.getByText(OUTDATED_KEY)).toBeInTheDocument();
    });
});

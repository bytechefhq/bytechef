import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {graphQlRequests, neverAnswer, stubGraphQl} from '@/shared/util/graphql-test-utils';
import {monacoDiffEditorStub} from '@/shared/util/monaco-test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, render, screen, waitFor} from '@testing-library/react';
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

vi.mock('@/pages/automation/project/components/ProjectWorkflowVersionChangeDialog', () => ({default: () => null}));

vi.mock('@/shared/components/MonacoDiffEditorWrapper', () => import('@/shared/util/monaco-test-utils'));

const emptyNeeds = {apiCollections: [], connections: [], tables: [], workflows: []};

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
    MyWorkspaceScopes: () => ({myWorkspaceScopes: ['APP_MANAGE']}),
    byteChefAppPublishSource: () => ({byteChefAppPublishSource: publishSource}),
    projectAppPublishReview: () => ({projectAppPublishReview: reviews}),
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
        expect(getReason()).toBeNull();
    });

    it('compares the keys as sets', async () => {
        const onBlockedChange = renderBody({...args, contentKeys: [OUTDATED_KEY, OUTDATED_KEY]});

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));
    });

    it.each([
        ['another unread key', {...args, unreadKeys: ['app:u5:unread:0']}],
        ['a missing unread key', {...args, unreadKeys: []}],
        ['no unread keys', {contentKeys: [OUTDATED_KEY], projectId: 3}],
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

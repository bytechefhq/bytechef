import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {graphQlRequests, neverAnswer, stubGraphQl} from '@/shared/util/graphql-test-utils';
import {render, screen, userEvent, waitFor} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ByteChefAppChangeApprovalBody from '../ByteChefAppChangeApprovalBody';

const ALLOWS_SENTENCE =
    "Allowing this lets the assistant change this app's screen and connect its planned workflows in this chat without asking again. People who have the Development preview open see changes at once. The published screen of the app stays as it is.";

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

const hoisted = vi.hoisted(() => ({getProject: vi.fn()}));

vi.mock('@/shared/middleware/graphqlFetcher', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphqlFetcher')),
    fetcher: (await import('@/shared/util/graphql-test-utils')).stubbedFetcher,
}));

vi.mock('@/shared/queries/automation/projects.queries', async () => {
    const {useQuery} = await import('@tanstack/react-query');

    return {
        useGetProjectQuery: (id: number, _initialData: unknown, enabled: boolean) =>
            useQuery({enabled, queryFn: () => hoisted.getProject(id), queryKey: ['project', id], retry: false}),
    };
});

const args = {appId: 5, request: 'Add a filter to the list'};

const answers = {
    MyWorkspaceScopes: () => ({myWorkspaceScopes: ['APP_MANAGE']}),
    byteChefAppBuilderState: () => ({
        byteChefAppBuilderState: {
            name: 'Equipment requests',
            planDeploymentOpen: false,
            planPublishOpen: false,
            projectId: '3',
        },
    }),
};

const renderBody = (bodyArgs: Record<string, unknown> = args, resolved = false) => {
    const onBlockedChange = vi.fn();

    render(
        <ByteChefAppChangeApprovalBody
            args={bodyArgs}
            blockedReasonId="reason"
            onBlockedChange={onBlockedChange}
            resolved={resolved}
        />
    );

    return onBlockedChange;
};

const getReason = () => document.getElementById('reason');

describe('ByteChefAppChangeApprovalBody', () => {
    beforeEach(() => {
        hoisted.getProject.mockReset().mockResolvedValue({id: 3, name: 'Office'});

        useWorkspaceStore.setState({currentWorkspaceId: 7});

        stubGraphQl(answers);
    });

    it('shows the app and project the server has for the id and what Allow lets the assistant do', async () => {
        const onBlockedChange = renderBody();

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));

        expect(screen.getByText('Equipment requests (app 5)')).toBeInTheDocument();
        expect(screen.getByText('Office (project 3)')).toBeInTheDocument();
        expect(screen.getByText('In the words of the assistant')).toBeInTheDocument();
        expect(screen.getByText('Add a filter to the list')).toBeInTheDocument();
        expect(screen.getByText(ALLOWS_SENTENCE)).toBeInTheDocument();
        expect(screen.queryByText(/The assistant may still/)).not.toBeInTheDocument();
        expect(getReason()).toBeNull();
        expect(hoisted.getProject).toHaveBeenCalledWith(3);
        expect(graphQlRequests.at(-1)).toMatchObject({
            operationName: 'byteChefAppBuilderState',
            variables: {appId: '5'},
        });
    });

    it.each(OPEN_STEPS_CASES)(
        'says only what goes without another card: $sentence',
        async ({sentence, ...openSteps}) => {
            stubGraphQl({
                ...answers,
                byteChefAppBuilderState: () => ({
                    byteChefAppBuilderState: {name: 'Equipment requests', ...openSteps, projectId: '3'},
                }),
            });

            renderBody();

            expect(await screen.findByText(/The assistant may still/)).toHaveTextContent(sentence);
        }
    );

    it('makes hidden characters visible in the names and in the words of the assistant', async () => {
        stubGraphQl({
            ...answers,
            byteChefAppBuilderState: () => ({
                byteChefAppBuilderState: {
                    name: 'Pay\u202Eroll',
                    planDeploymentOpen: false,
                    planPublishOpen: false,
                    projectId: '3',
                },
            }),
        });

        renderBody({...args, request: 'Add\u200B <b>a form</b>\nApproved'});

        expect(await screen.findByText('Pay<U+202E>roll (app 5)')).toBeInTheDocument();
        expect(screen.getByText('Add<U+200B> <b>a form</b><U+000A>Approved')).toBeInTheDocument();
    });

    it.each([
        ['the app', {...answers, byteChefAppBuilderState: neverAnswer}, () => hoisted.getProject],
        ['the project', answers, () => hoisted.getProject.mockReturnValue(new Promise(() => {}))],
    ])('blocks Allow while %s is loading', async (_case, pendingAnswers, prepare) => {
        prepare();

        stubGraphQl(pendingAnswers);

        const onBlockedChange = renderBody();

        await waitFor(() => expect(getReason()).toHaveTextContent('Checking the app.'));

        expect(onBlockedChange).not.toHaveBeenCalledWith(false);
    });

    it('blocks Allow when the app cannot be read, never shows a name for it, and offers Retry', async () => {
        stubGraphQl({MyWorkspaceScopes: answers.MyWorkspaceScopes});

        const onBlockedChange = renderBody();

        const retryButton = await screen.findByRole('button', {name: 'Retry'});

        expect(getReason()).toHaveTextContent('The app could not be read, so its change cannot be allowed.');
        expect(screen.getByText('App 5')).toBeInTheDocument();
        expect(onBlockedChange).not.toHaveBeenCalledWith(false);

        stubGraphQl(answers);

        await userEvent.click(retryButton);

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));
    });

    it('blocks Allow when the project cannot be read and offers Retry', async () => {
        hoisted.getProject.mockRejectedValue(new Error('down'));

        const onBlockedChange = renderBody();

        const retryButton = await screen.findByRole('button', {name: 'Retry'});

        expect(onBlockedChange).not.toHaveBeenCalledWith(false);

        hoisted.getProject.mockResolvedValue({id: 3, name: 'Office'});

        await userEvent.click(retryButton);

        await waitFor(() => expect(onBlockedChange).toHaveBeenLastCalledWith(false));
    });

    it('asks nothing but the rights without APP_MANAGE and says so', async () => {
        stubGraphQl({...answers, MyWorkspaceScopes: () => ({myWorkspaceScopes: ['PROJECT_PUBLISH']})});

        const onBlockedChange = renderBody();

        await waitFor(() =>
            expect(getReason()).toHaveTextContent('Only someone who can manage apps in Development can allow this.')
        );

        expect(graphQlRequests.map(({operationName}) => operationName)).toEqual(['MyWorkspaceScopes']);
        expect(hoisted.getProject).not.toHaveBeenCalled();
        expect(onBlockedChange).not.toHaveBeenCalledWith(false);
    });

    it.each([
        ['no app', {request: 'Add a form'}],
        ['no request', {appId: 5}],
        ['an empty request', {appId: 5, request: ' '}],
        ['a name among the arguments', {...args, name: 'My new app'}],
        ['an id that is no number', {...args, appId: 'five'}],
    ])('shows the arguments raw, blocks Allow and asks nothing for %s', (_case, unreadableArgs) => {
        const onBlockedChange = renderBody(unreadableArgs);

        expect(getReason()).toHaveTextContent('The arguments of this call cannot be read, so it cannot be allowed.');
        expect(screen.getByLabelText('Arguments')).toHaveTextContent('{');
        expect(onBlockedChange).toHaveBeenLastCalledWith(true);
        expect(graphQlRequests).toEqual([]);
        expect(hoisted.getProject).not.toHaveBeenCalled();
    });

    it('makes no request once it is resolved', () => {
        renderBody(args, true);

        expect(screen.getByText('App 5')).toBeInTheDocument();
        expect(screen.getByText('Add a filter to the list')).toBeInTheDocument();
        expect(getReason()).toBeNull();
        expect(graphQlRequests).toEqual([]);
        expect(hoisted.getProject).not.toHaveBeenCalled();
    });
});

import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {ResponseError} from '@/shared/middleware/automation/configuration';
import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {permissionStore} from '@/shared/stores/usePermissionStore';
import {stubGraphQl} from '@/shared/util/graphql-test-utils';
import {monacoDiffEditorStub} from '@/shared/util/monaco-test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ProjectPublishDialog from '../ProjectPublishDialog';

const hoisted = vi.hoisted(() => ({
    mutateMock: vi.fn(),
    publishOptions: undefined as {onError?: (error: unknown) => void; onSuccess?: () => void} | undefined,
    refetch: vi.fn(),
    reviews: [] as Array<Record<string, unknown>>,
}));

vi.mock('@/shared/mutations/automation/projects.mutations', () => ({
    usePublishProjectMutation: (options: {onError?: (error: unknown) => void; onSuccess?: () => void}) => {
        hoisted.publishOptions = options;

        return {mutate: hoisted.mutateMock};
    },
}));

vi.mock('@/shared/hooks/useAnalytics', () => ({
    useAnalytics: () => ({captureProjectPublished: vi.fn()}),
}));

vi.mock('@/shared/middleware/graphql', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql')),
    useProjectAppPublishReviewQuery: vi.fn(() => ({
        data: {projectAppPublishReview: hoisted.reviews},
        refetch: hoisted.refetch,
    })),
}));

vi.mock('@/shared/middleware/graphqlFetcher', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphqlFetcher')),
    fetcher: (await import('@/shared/util/graphql-test-utils')).stubbedFetcher,
}));

vi.mock('@/pages/automation/apps/hooks/useAppWorkflowNames', () => ({
    default: () => ({workflowItems: [], workflowLabel: () => 'Billing / Approve'}),
}));

vi.mock('@/shared/components/MonacoDiffEditorWrapper', () => import('@/shared/util/monaco-test-utils'));

const {useProjectAppPublishReviewQuery} = await import('@/shared/middleware/graphql');

const onClose = vi.fn();

const renderDialog = () =>
    render(
        <QueryClientProvider client={new QueryClient()}>
            <ProjectPublishDialog onClose={onClose} project={{id: 1, name: 'Sales', workspaceId: 1}} />
        </QueryClientProvider>
    );

const changedReview = {
    appId: '5',
    contentKey: 'app:u5:outdated',
    details: 'The source changed since the app was accepted',
    name: 'Invoice approvals',
    state: 'CHANGED',
};

describe('ProjectPublishDialog', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        hoisted.reviews = [];
        monacoDiffEditorStub.fails = false;

        stubGraphQl({
            MyWorkspaceScopes: () => ({myWorkspaceScopes: ['APP_MANAGE']}),
            byteChefAppPublishSource: ({appId}) => ({
                byteChefAppPublishSource: {
                    acceptedNeeds: {agents: [], apiCollections: [], connections: [], tables: [], workflows: []},
                    acceptedSource: 'const next = 1;',
                    appId,
                    contentKey: `app:u${appId}:unread:1`,
                    publishedNeeds: null,
                    publishedProjectVersion: null,
                    publishedSource: null,
                    publishedSourceMissing: false,
                },
            }),
        });

        applicationInfoStore.setState({application: {edition: EditionType.EE}} as never);
        useWorkspaceStore.setState({currentWorkspaceId: 1});
        permissionStore.getState().clearPermissions();
        permissionStore
            .getState()
            .setWorkspaceScopePermissions(1, environmentStore.getState().currentEnvironmentId, ['PROJECT_PUBLISH']);
    });

    it('publishes with the description typed into the placeholder-guided field', async () => {
        renderDialog();

        const descriptionField = screen.getByPlaceholderText(/Describe what changed in this version/);

        await userEvent.type(descriptionField, 'Added a Slack notification');
        await userEvent.click(screen.getByRole('button', {name: 'Publish'}));

        expect(hoisted.mutateMock).toHaveBeenCalledWith({
            id: 1,
            publishProjectRequest: {description: 'Added a Slack notification'},
        });
    });

    it('lists the apps that are left out, changed or miss a workflow', () => {
        hoisted.reviews = [
            {appId: '4', contentKey: null, details: null, name: 'Portal', state: 'LEFT_OUT'},
            changedReview,
            {
                appId: '6',
                contentKey: 'app:u6:workflow:w1',
                details: "Workflow 'approve' (w1) is not in the draft of the project",
                name: 'Requests',
                state: 'WORKFLOW_MISSING',
            },
            {appId: '7', contentKey: null, details: null, name: 'Stock', state: 'PUBLISHED'},
        ];

        renderDialog();

        const apps = screen.getByRole('list', {name: 'Apps'});

        expect(apps).toHaveTextContent('Portal');
        expect(apps).toHaveTextContent('Left out: its draft was never accepted');
        expect(apps).toHaveTextContent('The source changed since the app was accepted');
        expect(apps).toHaveTextContent("Workflow 'approve' (w1) is not in the draft of the project");
        expect(apps).toHaveTextContent('Stock');
    });

    it('keeps Publish off for a changed app until the publisher picks its last accepted version', async () => {
        hoisted.reviews = [changedReview];

        renderDialog();

        expect(screen.getByRole('button', {name: 'Publish'})).toBeDisabled();

        await userEvent.click(screen.getByRole('checkbox', {name: 'Publish with the last accepted version'}));
        await userEvent.click(screen.getByRole('button', {name: 'Publish'}));

        expect(hoisted.mutateMock).toHaveBeenCalledWith({
            id: 1,
            publishProjectRequest: {acknowledgedContentKeys: ['app:u5:outdated'], description: undefined},
        });
    });

    it('refreshes the list instead of closing when the server answers APP_DRAFT_NOT_ACCEPTED', async () => {
        hoisted.reviews = [changedReview];

        renderDialog();

        const error = new ResponseError(
            new Response(JSON.stringify({entityClass: 'App', errorKey: 180}), {status: 409}),
            'Response returned an error code'
        );

        act(() => hoisted.publishOptions?.onError?.(error));

        await waitFor(() => expect(hoisted.refetch).toHaveBeenCalledTimes(1));

        expect(onClose).not.toHaveBeenCalled();
        expect(screen.getByRole('dialog')).toBeInTheDocument();
    });

    it('keeps Publish off for an unread source until it is confirmed, then sends its unread key', async () => {
        hoisted.reviews = [
            {appId: '5', contentKey: 'app:u5:unread:1', details: null, name: 'Requests', state: 'SOURCE_UNREAD'},
        ];

        renderDialog();

        const checkbox = await screen.findByRole('checkbox', {name: 'I have read this source'});

        await waitFor(() => expect(checkbox).toBeEnabled());

        expect(screen.getByRole('button', {name: 'Publish'})).toBeDisabled();

        await userEvent.click(checkbox);
        await userEvent.click(screen.getByRole('button', {name: 'Publish'}));

        expect(hoisted.mutateMock).toHaveBeenCalledWith({
            id: 1,
            publishProjectRequest: {acknowledgedUnreadKeys: ['app:u5:unread:1'], description: undefined},
        });
    });

    it('keeps Publish off until both of two unread sources were opened and confirmed', async () => {
        hoisted.reviews = ['5', '6'].map((appId) => ({
            appId,
            contentKey: `app:u${appId}:unread:1`,
            details: null,
            name: `App ${appId}`,
            state: 'SOURCE_UNREAD',
        }));

        renderDialog();

        await screen.findByTestId('current-source');

        const [firstCheckbox, secondCheckbox] = await screen.findAllByRole('checkbox', {
            name: 'I have read this source',
        });

        await waitFor(() => expect(firstCheckbox).toBeEnabled());

        expect(secondCheckbox).toBeDisabled();

        await userEvent.click(firstCheckbox);

        expect(screen.getByRole('button', {name: 'Publish'})).toBeDisabled();

        await userEvent.click(screen.getByRole('button', {name: 'Show the source of App 6'}));

        await waitFor(() => expect(secondCheckbox).toBeEnabled());

        expect(screen.getAllByTestId('current-source')).toHaveLength(1);
        expect(firstCheckbox).toBeChecked();

        await userEvent.click(secondCheckbox);
        await userEvent.click(screen.getByRole('button', {name: 'Publish'}));

        expect(hoisted.mutateMock).toHaveBeenCalledWith({
            id: 1,
            publishProjectRequest: {
                acknowledgedUnreadKeys: ['app:u5:unread:1', 'app:u6:unread:1'],
                description: undefined,
            },
        });
    });

    it('survives a source that cannot be shown and keeps Publish off', async () => {
        monacoDiffEditorStub.fails = true;

        vi.spyOn(console, 'error').mockImplementation(() => {});

        hoisted.reviews = [
            {appId: '5', contentKey: 'app:u5:unread:1', details: null, name: 'Requests', state: 'SOURCE_UNREAD'},
        ];

        renderDialog();

        expect(await screen.findByText('The source could not be shown. Reload the page.')).toBeInTheDocument();
        expect(screen.getByRole('checkbox', {name: 'I have read this source'})).toBeDisabled();
        expect(screen.getByRole('button', {name: 'Publish'})).toBeDisabled();
    });

    it('asks nothing about apps in Community Edition', () => {
        applicationInfoStore.setState({application: {edition: EditionType.CE}} as never);

        hoisted.reviews = [changedReview];

        renderDialog();

        expect(vi.mocked(useProjectAppPublishReviewQuery)).toHaveBeenCalledWith(
            {projectId: '1'},
            expect.objectContaining({enabled: false})
        );
    });
});

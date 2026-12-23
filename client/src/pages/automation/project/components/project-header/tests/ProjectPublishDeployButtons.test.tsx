import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import ProjectPublishDeployButtons from '@/pages/automation/project/components/project-header/components/ProjectPublishDeployButtons';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {Project, ResponseError} from '@/shared/middleware/automation/configuration';
import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {permissionStore} from '@/shared/stores/usePermissionStore';
import {act, fireEvent, render, screen, waitFor} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({
    mutate: vi.fn(),
    publishOptions: undefined as {onError?: (error: unknown) => void; onSuccess: () => void} | undefined,
    refetch: vi.fn(),
    reviews: [] as Array<Record<string, unknown>> | undefined,
}));

vi.mock('@/shared/middleware/graphql', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql')),
    useProjectAppPublishReviewQuery: vi.fn(() => ({
        data: hoisted.reviews ? {projectAppPublishReview: hoisted.reviews} : undefined,
        isError: false,
        refetch: hoisted.refetch,
    })),
}));

vi.mock('@/pages/automation/project/components/project-header/components/DeployButton', () => ({
    default: ({onDeploymentSaved}: {onDeploymentSaved: (projectDeploymentId: number) => void}) => (
        <button onClick={() => onDeploymentSaved(5)}>Deploy</button>
    ),
}));

vi.mock('@/pages/automation/project/components/ProjectDeploymentsSheet', () => ({
    default: ({expandedProjectDeploymentId}: {expandedProjectDeploymentId?: number}) => (
        <div data-testid="deployments-sheet">{expandedProjectDeploymentId ?? 'none'}</div>
    ),
}));

vi.mock('@/shared/mutations/automation/projects.mutations', () => ({
    usePublishProjectMutation: (options: {onError?: (error: unknown) => void; onSuccess: () => void}) => {
        hoisted.publishOptions = options;

        return {isPending: false, mutate: hoisted.mutate};
    },
}));

vi.mock('@/pages/automation/apps/hooks/useProjectAppPublishReview', {spy: true});

const {default: useProjectAppPublishReview} = await import('@/pages/automation/apps/hooks/useProjectAppPublishReview');

const {useProjectAppPublishReviewQuery} = await import('@/shared/middleware/graphql');

const grantScopes = (scopes: string[]) =>
    permissionStore
        .getState()
        .setWorkspaceScopePermissions(1, environmentStore.getState().currentEnvironmentId, scopes);

const renderButtons = (project: Partial<Project> = {}, onBeforePublish?: () => Promise<boolean>) => {
    const queryClient = new QueryClient();

    render(
        <QueryClientProvider client={queryClient}>
            <MemoryRouter>
                <TooltipProvider>
                    <ProjectPublishDeployButtons
                        onBeforePublish={onBeforePublish}
                        project={{id: 7, name: 'Support', workspaceId: 1, ...project} as Project}
                    />
                </TooltipProvider>
            </MemoryRouter>
        </QueryClientProvider>
    );

    return queryClient;
};

const publish = async () => {
    fireEvent.click(screen.getByRole('button', {name: 'Publish'}));
    fireEvent.click(await screen.findByRole('button', {name: 'Publish button'}));
};

beforeEach(() => {
    hoisted.mutate.mockReset();
    hoisted.refetch.mockReset();

    hoisted.reviews = [];

    applicationInfoStore.setState({application: {edition: EditionType.EE}} as never);
    useWorkspaceStore.setState({currentWorkspaceId: 1});
    permissionStore.getState().clearPermissions();
    grantScopes(['PROJECT_PUBLISH', 'WORKFLOW_EDIT']);
});

it('asks for the app review only once the publish popover is open', async () => {
    renderButtons({unpublishedChanges: true});

    expect(vi.mocked(useProjectAppPublishReviewQuery)).toHaveBeenLastCalledWith({projectId: '7'}, {enabled: false});

    fireEvent.click(screen.getByRole('button', {name: 'Publish'}));

    await screen.findByRole('button', {name: 'Publish button'});

    expect(vi.mocked(useProjectAppPublishReviewQuery)).toHaveBeenLastCalledWith({projectId: '7'}, {enabled: true});
});

it('never asks for the app review of someone who may not publish the project', async () => {
    grantScopes(['WORKFLOW_EDIT']);

    renderButtons({unpublishedChanges: true});

    fireEvent.click(screen.getByRole('button', {name: 'Publish'}));

    expect(vi.mocked(useProjectAppPublishReviewQuery)).not.toHaveBeenCalledWith({projectId: '7'}, {enabled: true});
});

it('keeps Publish off while the app review loads', async () => {
    hoisted.reviews = undefined;

    renderButtons({unpublishedChanges: true});

    fireEvent.click(screen.getByRole('button', {name: 'Publish'}));

    expect(await screen.findByRole('button', {name: 'Publish button'})).toBeDisabled();
});

it('disables Publish while there is nothing to publish', () => {
    renderButtons({unpublishedChanges: false});

    expect(screen.getByRole('button', {name: 'Publish'})).toBeDisabled();
});

it('publishes the project', async () => {
    renderButtons({unpublishedChanges: true});

    await publish();

    await waitFor(() =>
        expect(hoisted.mutate).toHaveBeenCalledWith(
            {id: 7, publishProjectRequest: {description: undefined}},
            expect.objectContaining({onSuccess: expect.any(Function)})
        )
    );
});

it('publishes only after the preparation succeeded', async () => {
    const onBeforePublish = vi.fn().mockResolvedValueOnce(false).mockResolvedValueOnce(true);

    renderButtons({unpublishedChanges: true}, onBeforePublish);

    await publish();

    await waitFor(() => expect(screen.getByRole('button', {name: 'Publish button'})).toBeEnabled());

    expect(onBeforePublish).toHaveBeenCalledTimes(1);
    expect(hoisted.mutate).not.toHaveBeenCalled();

    fireEvent.click(screen.getByRole('button', {name: 'Publish button'}));

    await waitFor(() => expect(hoisted.mutate).toHaveBeenCalledTimes(1));
});

it('refreshes the project, its versions and its items after publishing', () => {
    const queryClient = renderButtons();
    const invalidateQueriesSpy = vi.spyOn(queryClient, 'invalidateQueries');

    act(() => hoisted.publishOptions?.onSuccess());

    for (const queryKey of [['aiAgent'], ['dataSync'], ['projects'], ['projectVersions', 'projects', 7]]) {
        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey});
    }
});

it('opens the deployments, expanded on the one that was just saved', () => {
    renderButtons();

    expect(screen.queryByTestId('deployments-sheet')).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', {name: 'Project Deployments'}));

    expect(screen.getByTestId('deployments-sheet')).toHaveTextContent('none');

    fireEvent.click(screen.getByRole('button', {name: 'Deploy'}));

    expect(screen.getByTestId('deployments-sheet')).toHaveTextContent('5');
});

it('keeps Publish off for a changed app until the publisher picks its last accepted version', async () => {
    hoisted.reviews = [
        {
            appId: '5',
            contentKey: 'app:u5:outdated',
            details: 'The needs changed since the app was accepted',
            name: 'Invoice approvals',
            state: 'CHANGED',
        },
    ];

    renderButtons({unpublishedChanges: true});

    fireEvent.click(screen.getByRole('button', {name: 'Publish'}));

    expect(await screen.findByRole('button', {name: 'Publish button'})).toBeDisabled();

    fireEvent.click(screen.getByRole('checkbox', {name: 'Publish with the last accepted version'}));
    fireEvent.click(screen.getByRole('button', {name: 'Publish button'}));

    await waitFor(() =>
        expect(hoisted.mutate).toHaveBeenCalledWith(
            {id: 7, publishProjectRequest: {acknowledgedContentKeys: ['app:u5:outdated'], description: undefined}},
            expect.anything()
        )
    );
});

it('refreshes the app list when the server answers APP_DRAFT_NOT_ACCEPTED', async () => {
    renderButtons({unpublishedChanges: true});

    const error = new ResponseError(
        new Response(JSON.stringify({entityClass: 'App', errorKey: 180}), {status: 409}),
        'Response returned an error code'
    );

    act(() => hoisted.publishOptions?.onError?.(error));

    await waitFor(() => expect(hoisted.refetch).toHaveBeenCalledTimes(1));
});

it('sends the unread keys a person confirmed', async () => {
    vi.mocked(useProjectAppPublishReview).mockReturnValue({
        acknowledgedContentKeys: [],
        acknowledgedUnreadKeys: ['app:u5:unread:1'],
        blocked: false,
        handlePublishError: vi.fn(),
        reviewFailed: false,
        reviews: [],
        toggleContentKey: vi.fn(),
        unreadSources: undefined,
    });

    renderButtons({unpublishedChanges: true});

    await publish();

    await waitFor(() =>
        expect(hoisted.mutate).toHaveBeenCalledWith(
            {
                id: 7,
                publishProjectRequest: {acknowledgedUnreadKeys: ['app:u5:unread:1'], description: undefined},
            },
            expect.anything()
        )
    );

    vi.mocked(useProjectAppPublishReview).mockRestore();
});

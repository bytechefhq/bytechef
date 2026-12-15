import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import ProjectPublishDeployButtons from '@/pages/automation/project/components/project-header/components/ProjectPublishDeployButtons';
import {Project} from '@/shared/middleware/automation/configuration';
import {act, fireEvent, render, screen, waitFor} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({
    mutate: vi.fn(),
    publishOptions: undefined as {onSuccess: () => void} | undefined,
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
    usePublishProjectMutation: (options: {onSuccess: () => void}) => {
        hoisted.publishOptions = options;

        return {isPending: false, mutate: hoisted.mutate};
    },
}));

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

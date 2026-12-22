import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {useProjectListItemActions} from '@/pages/automation/projects/components/project-list/useProjectListItemActions';
import {registerProjectGitApi} from '@/shared/edition/project-git/projectGitApi';
import {Project} from '@/shared/middleware/automation/configuration';
import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, cleanup, render, renderHook, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    options: {} as Record<string, any>,
    toast: Object.assign(vi.fn(), {warning: vi.fn()}),
}));

vi.mock('@/pages/automation/projects/hooks/useProjectListItemScopes', () => ({
    useProjectListItemScopes: () => ({
        canCreateWorkflow: true,
        canDeployProject: true,
        canPublishProject: true,
    }),
}));

vi.mock('sonner', () => ({toast: hoisted.toast}));

vi.mock('@/shared/mutations/automation/projects.mutations', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/mutations/automation/projects.mutations')>()),
    useDeleteProjectMutation: (options: unknown) => {
        hoisted.options.delete = options;

        return {isPending: false, mutate: vi.fn()};
    },
    useDuplicateProjectMutation: (options: unknown) => {
        hoisted.options.duplicate = options;

        return {isPending: false, mutate: vi.fn()};
    },
}));

const APP_LIST_QUERY_KEY = ['workspaceApps', {workspaceId: '1'}];

const project: Project = {id: 7, name: 'Orders', projectWorkflowIds: [11], workspaceId: 1};

const ProjectActionsMenu = ({project}: {project: Project}) => {
    const {menu} = useProjectListItemActions({onTabChange: vi.fn(), project});

    return menu;
};

const openMenu = async (queryClient: QueryClient, menuProject: Project) => {
    render(
        <QueryClientProvider client={queryClient}>
            <MemoryRouter>
                <TooltipProvider>
                    <ProjectActionsMenu project={menuProject} />
                </TooltipProvider>
            </MemoryRouter>
        </QueryClientProvider>
    );

    await userEvent.click(screen.getByRole('button', {name: 'More Project Actions'}));
};

describe('useProjectListItemActions', () => {
    let queryClient: QueryClient;

    beforeEach(() => {
        queryClient = new QueryClient({defaultOptions: {queries: {enabled: false}}});

        hoisted.toast.mockClear();
        hoisted.toast.warning.mockClear();

        registerProjectGitApi({
            useProjectGitConfigurationQuery: () => ({data: undefined}),
            usePullProjectFromGitMutation: (callbacks) => {
                hoisted.options.pull = callbacks;

                return {isPending: false, mutate: vi.fn()};
            },
            useUpdateProjectGitConfigurationMutation: () => ({mutate: vi.fn()}),
            useWorkspaceProjectGitConfigurationsQuery: () => ({data: undefined, error: null, isLoading: false}),
        });

        queryClient.setQueryData(APP_LIST_QUERY_KEY, {apps: []});

        renderHook(() => useProjectListItemActions({onTabChange: vi.fn(), project}), {
            wrapper: ({children}: {children: ReactNode}) => (
                <QueryClientProvider client={queryClient}>
                    <MemoryRouter>{children}</MemoryRouter>
                </QueryClientProvider>
            ),
        });
    });

    it.each([
        ['deleted', () => hoisted.options.delete.onSuccess(undefined, 7)],
        ['duplicated', () => hoisted.options.duplicate.onSuccess()],
        ['pulled from Git', () => hoisted.options.pull.onSuccess({publishBlockers: [], published: true})],
    ])('refreshes the app counts of the rows after a project is %s', (_, succeed) => {
        act(() => succeed());

        expect(queryClient.getQueryState(APP_LIST_QUERY_KEY)?.isInvalidated).toBe(true);
    });

    it('says why a pulled project was not published', () => {
        act(() =>
            hoisted.options.pull.onSuccess({
                publishBlockers: ["App 'Orders': Its draft changed since it was accepted."],
                published: false,
            })
        );

        expect(hoisted.toast).not.toHaveBeenCalled();
        expect(hoisted.toast.warning).toHaveBeenCalledWith('Project pulled from git repository, but not published.', {
            description: "App 'Orders': Its draft changed since it was accepted.",
        });
    });

    it('publishes and deploys a project that has only an app the server calls publishable', async () => {
        await openMenu(queryClient, {
            ...project,
            lastProjectVersion: 2,
            lastPublishedDate: new Date(),
            projectWorkflowIds: [],
            publishable: true,
        });

        expect(screen.getByRole('menuitem', {name: 'Publish Project'})).not.toHaveAttribute('data-disabled');
        expect(screen.getByRole('menuitem', {name: 'New Deployment'})).not.toHaveAttribute('data-disabled');
    });

    it.each([
        [EditionType.CE, 'Add a workflow before publishing the project.'],
        [EditionType.EE, 'Add a workflow or accept an app before publishing the project.'],
    ])('says in %s what a project with nothing to publish lacks', async (edition, reason) => {
        applicationInfoStore.setState({application: {edition}} as never);

        await openMenu(queryClient, {...project, projectWorkflowIds: [], publishable: false});

        const publishMenuItem = screen.getByRole('menuitem', {name: 'Publish Project'});

        expect(publishMenuItem).toHaveAttribute('data-disabled');

        await userEvent.hover(publishMenuItem.parentElement!);

        await waitFor(() => expect(screen.getByRole('tooltip')).toHaveTextContent(reason));
    });

    it('offers adding a workflow to a project, and not to a code project', async () => {
        await openMenu(queryClient, project);

        expect(screen.getByRole('menuitem', {name: 'New Workflow'})).toBeInTheDocument();
        expect(screen.getByRole('menuitem', {name: 'Import Workflow'})).toBeInTheDocument();

        cleanup();

        await openMenu(queryClient, {...project, codeWorkflow: true});

        expect(screen.queryByRole('menuitem', {name: 'New Workflow'})).not.toBeInTheDocument();
        expect(screen.queryByRole('menuitem', {name: 'Import Workflow'})).not.toBeInTheDocument();
        expect(screen.getByRole('menuitem', {name: 'View Workflows'})).toBeInTheDocument();
    });
});

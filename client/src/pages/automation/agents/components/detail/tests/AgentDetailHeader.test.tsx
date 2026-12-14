import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import AgentDetailHeader from '@/pages/automation/agents/components/detail/AgentDetailHeader';
import {QueryClient, QueryClientProvider, onlineManager} from '@tanstack/react-query';
import {act, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({
    agentVersionsQueryMock: vi.fn(),
    exportAgentMock: vi.fn(),
    projectVersionHistorySheetMock: vi.fn(),
    publishProjectMutate: vi.fn(),
    publishProjectOptions: undefined as {onSuccess?: () => void} | undefined,
    toastErrorMock: vi.fn(),
}));

vi.mock('sonner', () => ({toast: {error: hoisted.toastErrorMock, success: vi.fn()}}));

vi.mock('@/pages/automation/agents/utils/agentImportExport', () => ({default: hoisted.exportAgentMock}));

vi.mock('@/pages/automation/agents/components/AgentDialog', () => ({
    default: ({agent}: {agent: {id: string; title: string}}) => (
        <div data-testid="agent-dialog">{`${agent.id}:${agent.title}`}</div>
    ),
}));
vi.mock('@/pages/automation/project/components/project-header/components/DeployButton', () => ({
    default: ({project}: {project: {name: string}}) => <button>{`Deploy ${project.name}`}</button>,
}));
vi.mock('@/pages/automation/project/components/ProjectVersionHistorySheet', () => ({
    default: (props: {projectVersions: unknown[]; title: string}) => {
        hoisted.projectVersionHistorySheetMock(props);

        return <div data-testid="version-history-sheet">{props.title}</div>;
    },
}));
vi.mock('@/shared/components/PublishPopover', () => ({
    default: ({
        onPublishSubmit,
        title,
    }: {
        onPublishSubmit: ({description, onSuccess}: {description?: string; onSuccess: () => void}) => void;
        title: string;
    }) => <button onClick={() => onPublishSubmit({description: 'First release', onSuccess: () => {}})}>{title}</button>,
}));

const mockSettingsMenu = vi.fn();

vi.mock('@/pages/automation/project/components/project-header/components/settings-menu/SettingsMenu', () => ({
    default: (props: {
        firstTab?: {
            ariaLabel: string;
            content: (onCloseDropdownMenu: () => void) => ReactNode;
            label: string;
            value: string;
        };
        project: {id?: number};
    }) => {
        mockSettingsMenu(props);

        return <div data-testid="settings-menu" />;
    },
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: vi.fn((selector) => selector({currentEnvironmentId: 123})),
}));

const mockDeleteAiAgentMutate = vi.fn();

vi.mock('@/shared/middleware/graphql', () => ({
    useAiAgentVersionsQuery: (variables: unknown, options: {enabled: boolean}) =>
        hoisted.agentVersionsQueryMock(variables, options),
    useDeleteAiAgentMutation: () => ({isPending: false, mutate: mockDeleteAiAgentMutate}),
}));

vi.mock('@/shared/mutations/automation/projects.mutations', () => ({
    usePublishProjectMutation: (options: typeof hoisted.publishProjectOptions) => {
        hoisted.publishProjectOptions = options;

        return {isPending: false, mutate: hoisted.publishProjectMutate};
    },
}));

const createQueryClient = () => new QueryClient({defaultOptions: {mutations: {retry: false}, queries: {retry: false}}});

const wrap = (ui: ReactNode, queryClient = createQueryClient()) =>
    render(
        <QueryClientProvider client={queryClient}>
            <MemoryRouter>
                <TooltipProvider>{ui}</TooltipProvider>
            </MemoryRouter>
        </QueryClientProvider>
    );

const renderHeaderElement = (
    project?: {id: number; name: string; workspaceId: number},
    {id = 'agent-1', title = 'Agent1'}: {id?: string; title?: string} = {}
) => (
    <AgentDetailHeader
        id={id}
        onToggleTestPanel={vi.fn()}
        project={project}
        projectId="7"
        testPanelOpen={false}
        title={title}
    />
);

const renderHeader = (project?: {id: number; name: string; workspaceId: number}) => wrap(renderHeaderElement(project));

const openAgentTab = () => {
    const {firstTab} = mockSettingsMenu.mock.calls.at(-1)![0] as {
        firstTab: {content: (onCloseDropdownMenu: () => void) => ReactNode};
    };

    return wrap(firstTab.content(vi.fn()));
};

beforeEach(() => {
    hoisted.agentVersionsQueryMock.mockReset().mockReturnValue({data: undefined});
    hoisted.exportAgentMock.mockReset();
    hoisted.projectVersionHistorySheetMock.mockReset();
    hoisted.toastErrorMock.mockReset();

    onlineManager.setOnline(true);
});

afterEach(() => {
    onlineManager.setOnline(true);
});

describe('AgentDetailHeader', () => {
    it('does not render an agent-only version badge', () => {
        renderHeader();

        expect(screen.queryByText('DRAFT')).not.toBeInTheDocument();
        expect(screen.queryByText('V4')).not.toBeInTheDocument();
    });

    it('shows no saving indicator while nothing is being saved', () => {
        renderHeader();

        expect(screen.queryByLabelText('Loading indicator')).not.toBeInTheDocument();
    });

    it('shows no saving indicator while data is only being fetched', () => {
        const queryClient = createQueryClient();

        void queryClient.fetchQuery({queryFn: () => new Promise<never>(() => {}), queryKey: ['pending']});

        wrap(renderHeaderElement(), queryClient);

        expect(queryClient.isFetching()).toBe(1);
        expect(screen.queryByLabelText('Loading indicator')).not.toBeInTheDocument();
    });

    it('shows the labelled saving indicator only while a change is being saved', async () => {
        const queryClient = createQueryClient();

        let finishSaving = () => {};

        const mutation = queryClient.getMutationCache().build(queryClient, {
            mutationFn: () =>
                new Promise<void>((resolve) => {
                    finishSaving = resolve;
                }),
        });

        wrap(renderHeaderElement(), queryClient);

        act(() => {
            void mutation.execute(undefined);
        });

        await waitFor(() => expect(screen.getByLabelText('Loading indicator')).toHaveTextContent('Saving…'));

        act(() => finishSaving());

        await waitFor(() => expect(screen.queryByLabelText('Loading indicator')).not.toBeInTheDocument());
    });

    it('shows the offline indicator while the connection is down', () => {
        renderHeader();

        act(() => onlineManager.setOnline(false));

        expect(screen.getByLabelText('Loading indicator')).toHaveTextContent('Offline');

        act(() => onlineManager.setOnline(true));

        expect(screen.queryByLabelText('Loading indicator')).not.toBeInTheDocument();
    });

    it('shows a settings menu with an Agent tab once the project has loaded', () => {
        renderHeader({id: 7, name: 'Support Project', workspaceId: 1});

        expect(screen.getByTestId('settings-menu')).toBeInTheDocument();
        expect(mockSettingsMenu).toHaveBeenCalledWith(
            expect.objectContaining({
                firstTab: expect.objectContaining({ariaLabel: 'Agent tab', label: 'Agent', value: 'agent'}),
                project: {id: 7, name: 'Support Project', workspaceId: 1},
            })
        );
    });

    it('does not render the settings menu before the project has loaded', () => {
        renderHeader();

        expect(screen.queryByTestId('settings-menu')).not.toBeInTheDocument();
    });

    it('no longer renders its own agent menu', () => {
        renderHeader({id: 7, name: 'Support Project', workspaceId: 1});

        expect(screen.queryByLabelText('Agent menu')).not.toBeInTheDocument();
    });

    it('wires the settings menu Agent tab to delete the agent through the shared agent-actions mutation, guarded by a confirmation dialog', () => {
        renderHeader({id: 7, name: 'Support Project', workspaceId: 1});

        const {firstTab} = mockSettingsMenu.mock.calls.at(-1)![0] as {
            firstTab: {content: (onCloseDropdownMenu: () => void) => ReactNode};
        };

        wrap(firstTab.content(vi.fn()));

        fireEvent.click(screen.getByRole('button', {name: 'Delete'}));

        expect(mockDeleteAiAgentMutate).not.toHaveBeenCalled();
        expect(screen.getByText('Are you absolutely sure?')).toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', {name: 'Confirm Agent Deletion'}));

        expect(mockDeleteAiAgentMutate).toHaveBeenCalledWith({id: 'agent-1'});
    });

    it('publishes the agent project through the project publish', () => {
        renderHeader();

        fireEvent.click(screen.getByRole('button', {name: 'Publish Project'}));

        expect(hoisted.publishProjectMutate).toHaveBeenCalledWith(
            {id: 7, publishProjectRequest: {description: 'First release'}},
            expect.objectContaining({onSuccess: expect.any(Function)})
        );
    });

    it('mounts the edit dialog only when opened, seeded with the agent shown at that time', () => {
        const project = {id: 7, name: 'Support Project', workspaceId: 1};

        const {rerender} = wrap(renderHeaderElement(project));

        expect(screen.queryByTestId('agent-dialog')).not.toBeInTheDocument();

        rerender(
            <QueryClientProvider client={new QueryClient()}>
                <MemoryRouter>
                    <TooltipProvider>{renderHeaderElement(project, {id: 'agent-2', title: 'Agent2'})}</TooltipProvider>
                </MemoryRouter>
            </QueryClientProvider>
        );

        const {firstTab} = mockSettingsMenu.mock.calls.at(-1)![0] as {
            firstTab: {content: (onCloseDropdownMenu: () => void) => ReactNode};
        };

        wrap(firstTab.content(vi.fn()));

        fireEvent.click(screen.getByRole('button', {name: 'Edit'}));

        expect(screen.getByTestId('agent-dialog')).toHaveTextContent('agent-2:Agent2');
    });

    it('deploys through the project deploy button so existing deployments can be updated', () => {
        renderHeader({id: 7, name: 'Support Project', workspaceId: 1});

        expect(screen.getByRole('button', {name: 'Deploy Support Project'})).toBeInTheDocument();
    });

    it('disables Deploy until the project has loaded', () => {
        renderHeader();

        expect(screen.getByRole('button', {name: 'Deploy'})).toBeDisabled();
    });

    it('refreshes the project lists and version history after publishing', () => {
        const invalidateQueriesSpy = vi.spyOn(QueryClient.prototype, 'invalidateQueries');

        renderHeader();

        act(() => {
            hoisted.publishProjectOptions?.onSuccess?.();
        });

        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['aiAgents']});
        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['projects']});
        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['projectVersions', 'projects', 7]});

        invalidateQueriesSpy.mockRestore();
    });

    it('exports the agent from the Agent tab', async () => {
        hoisted.exportAgentMock.mockResolvedValue(undefined);

        wrap(renderHeaderElement({id: 7, name: 'Support Project', workspaceId: 1}, {id: 'agent-3', title: 'Billing'}));

        openAgentTab();

        fireEvent.click(screen.getByRole('button', {name: 'Export'}));

        await waitFor(() => expect(hoisted.exportAgentMock).toHaveBeenCalledWith('agent-3', 'Billing'));

        expect(hoisted.toastErrorMock).not.toHaveBeenCalled();
    });

    it.each([
        [new Error('Export failed'), 'Export failed'],
        ['boom', 'Failed to export the agent.'],
    ])('reports a failed export (%s)', async (error, message) => {
        hoisted.exportAgentMock.mockRejectedValue(error);

        renderHeader({id: 7, name: 'Support Project', workspaceId: 1});

        openAgentTab();

        fireEvent.click(screen.getByRole('button', {name: 'Export'}));

        await waitFor(() => expect(hoisted.toastErrorMock).toHaveBeenCalledWith(message));
    });

    it('loads the agent versions only once Agent History is opened, and lists them in the history sheet', () => {
        hoisted.agentVersionsQueryMock.mockImplementation((_variables, options: {enabled: boolean}) => ({
            data: options.enabled
                ? {
                      aiAgentVersions: [
                          {
                              description: 'First release',
                              publishedDate: '2026-01-05T10:00:00Z',
                              status: 'PUBLISHED',
                              version: 1,
                          },
                          {description: null, publishedDate: null, status: 'DRAFT', version: 2},
                      ],
                  }
                : undefined,
        }));

        renderHeader({id: 7, name: 'Support Project', workspaceId: 1});

        expect(hoisted.agentVersionsQueryMock).toHaveBeenLastCalledWith({id: 'agent-1'}, {enabled: false});
        expect(screen.queryByTestId('version-history-sheet')).not.toBeInTheDocument();

        openAgentTab();

        fireEvent.click(screen.getByRole('button', {name: 'Agent History'}));

        expect(hoisted.agentVersionsQueryMock).toHaveBeenLastCalledWith({id: 'agent-1'}, {enabled: true});
        expect(screen.getByTestId('version-history-sheet')).toHaveTextContent('Agent History');

        const [props] = hoisted.projectVersionHistorySheetMock.mock.calls.at(-1)!;

        expect(props.projectVersions).toEqual([
            {
                description: 'First release',
                publishedDate: new Date('2026-01-05T10:00:00Z'),
                status: 'PUBLISHED',
                version: 1,
            },
            {description: undefined, publishedDate: undefined, status: 'DRAFT', version: 2},
        ]);
    });
});

import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {ResponseError} from '@/shared/middleware/automation/configuration';
import {AiAgent, useDeleteAiAgentMutation} from '@/shared/middleware/graphql';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {ReactNode} from 'react';
import {describe, expect, it, vi} from 'vitest';

import AgentListItem from './AgentListItem';

const {
    deleteAgentMutate,
    exportAgentMock,
    navigateMock,
    publishProjectMutate,
    publishProjectMutationOptions,
    toastErrorMock,
    toastSuccessMock,
} = vi.hoisted(() => ({
    deleteAgentMutate: vi.fn(),
    exportAgentMock: vi.fn(),
    navigateMock: vi.fn(),
    publishProjectMutate: vi.fn(),
    publishProjectMutationOptions: {
        current: undefined as {onError?: (error: unknown) => void; onSuccess?: () => void} | undefined,
    },
    toastErrorMock: vi.fn(),
    toastSuccessMock: vi.fn(),
}));

vi.mock('sonner', () => ({
    toast: {error: toastErrorMock, success: toastSuccessMock},
}));

vi.mock('@/pages/automation/agents/utils/agentImportExport', () => ({
    default: exportAgentMock,
}));

vi.mock('react-router-dom', () => ({
    Link: ({children, to, ...rest}: {children: ReactNode; to: string}) => (
        <a href={to} {...rest}>
            {children}
        </a>
    ),
    useNavigate: () => navigateMock,
}));

vi.mock('@/shared/queries/automation/projects.queries', () => ({
    ProjectKeys: {project: (id: number) => ['projects', id], projects: ['projects']},
}));

vi.mock('@/shared/mutations/automation/projects.mutations', () => ({
    usePublishProjectMutation: (options: {onError?: (error: unknown) => void; onSuccess?: () => void}) => {
        publishProjectMutationOptions.current = options;

        return {isPending: false, mutate: publishProjectMutate};
    },
}));

vi.mock('@/pages/automation/projects/components/ProjectPublishDialog', () => ({
    default: ({project}: {project: {id: number}}) => (
        <div role="dialog">{`Publish dialog of project ${project.id}`}</div>
    ),
}));

vi.mock('@/components/ui/dropdown-menu', () => ({
    DropdownMenu: ({children}: {children: ReactNode}) => <div>{children}</div>,
    DropdownMenuContent: ({children}: {children: ReactNode}) => <div>{children}</div>,
    DropdownMenuItem: ({children, onClick}: {children: ReactNode; onClick?: () => void}) => (
        <button onClick={onClick} type="button">
            {children}
        </button>
    ),
    DropdownMenuSeparator: () => <hr />,
    DropdownMenuTrigger: ({children}: {children: ReactNode}) => <div>{children}</div>,
}));

vi.mock('@/pages/automation/agents/hooks/useAiAgentChannelDefinitions', () => ({
    useAiAgentChannelDefinitions: () => ({
        definitionsByType: {chat: {channelType: 'chat', title: 'Chat'}, slack: {channelType: 'slack', title: 'Slack'}},
    }),
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useDeleteAiAgentMutation: vi.fn().mockReturnValue({isPending: false, mutate: deleteAgentMutate}),
}));

const renderItem = (agent: Partial<AiAgent>) => {
    const queryClient = new QueryClient({defaultOptions: {mutations: {retry: false}, queries: {retry: false}}});

    return render(
        <QueryClientProvider client={queryClient}>
            <TooltipProvider>
                <AgentListItem
                    agent={
                        {
                            channels: [],
                            description: null,
                            elements: [],
                            id: '1',
                            lastPublishedVersion: 0,
                            projectId: '5',
                            title: 'Refund Agent',
                            ...agent,
                            // eslint-disable-next-line @typescript-eslint/no-explicit-any
                        } as any
                    }
                />
            </TooltipProvider>
        </QueryClientProvider>
    );
};

describe('AgentListItem', () => {
    it('shows when a scheduled agent runs, in words rather than in cron', () => {
        renderItem({
            channels: [
                // eslint-disable-next-line @typescript-eslint/no-explicit-any
                {channelType: 'schedule', id: '1', parameters: {frequencyKind: 'DAILY', timeOfDay: '09:30'}} as any,
            ],
        });

        expect(screen.getByText('Daily at 09:30')).toBeInTheDocument();
        expect(screen.queryByText('30 9 * * ?')).not.toBeInTheDocument();
    });

    it('falls back to the expression of a schedule that carries no cadence fields', () => {
        renderItem({
            // eslint-disable-next-line @typescript-eslint/no-explicit-any
            channels: [{channelType: 'schedule', id: '1', parameters: {expression: '30 9 * * ?'}} as any],
        });

        expect(screen.getByText('30 9 * * ?')).toBeInTheDocument();
    });

    it('shows when the agent was last modified, as the Projects page row does', () => {
        renderItem({lastModifiedDate: '2026-09-22T07:58:07Z'});

        expect(screen.getByText(/^Modified at /)).toBeInTheDocument();
    });

    it('shows the channels the agent is reached through, leaving out the schedule and the inert workflow call', () => {
        renderItem({
            channels: [
                {channelType: 'chat', id: '1', parameters: {}},
                {channelType: 'slack', id: '2', parameters: {}},
                {channelType: 'schedule', id: '3', parameters: {frequencyKind: 'DAILY', timeOfDay: '09:30'}},
                {channelType: 'workflowCall', id: '4', parameters: {}},
            ],
        } as never);

        expect(screen.getByText('Chat')).toBeInTheDocument();
        expect(screen.getByText('Slack')).toBeInTheDocument();
        expect(screen.queryByText('schedule')).not.toBeInTheDocument();
        expect(screen.queryByText('workflowCall')).not.toBeInTheDocument();
    });

    it('opens the agent from its name, which sits inside the row link rather than a control the row ignores', () => {
        renderItem({});

        const link = screen.getByRole('link', {name: 'Link to agent Refund Agent'});

        expect(link).toHaveAttribute('href', '/automation/projects/5/agents/1');
        expect(link).toContainElement(screen.getByText('Refund Agent'));
    });

    it('shows nothing about schedules for an agent with no schedule channel', () => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        renderItem({channels: [{channelType: 'chat', id: '1', parameters: {}} as any]});

        expect(screen.queryByText('Scheduled')).not.toBeInTheDocument();
    });

    it('publishes the agent project from the row menu', () => {
        renderItem({projectId: '7'});

        fireEvent.click(screen.getByRole('button', {name: 'Publish Project'}));

        expect(publishProjectMutate).toHaveBeenCalledWith({id: 7, publishProjectRequest: {}});
    });

    it('opens the publish dialog with its app review when the server refuses the quick publish for an app', async () => {
        renderItem({projectId: '7'});

        const refusal = new ResponseError(
            new Response(JSON.stringify({entityClass: 'App', errorKey: 180}), {status: 409}),
            'Response returned an error code'
        );

        await act(async () => {
            await publishProjectMutationOptions.current?.onError?.(refusal);
        });

        expect(await screen.findByRole('dialog')).toHaveTextContent('Publish dialog of project 7');
    });

    it('opens no publish dialog for a refusal that is not about an app', async () => {
        renderItem({projectId: '7'});

        const refusal = new ResponseError(new Response(JSON.stringify({errorKey: 101}), {status: 400}), 'error');

        await act(async () => {
            await publishProjectMutationOptions.current?.onError?.(refusal);
        });

        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });

    it('asks for confirmation before deleting the agent', () => {
        deleteAgentMutate.mockClear();

        renderItem({});

        fireEvent.click(screen.getByRole('button', {name: 'Delete'}));

        expect(deleteAgentMutate).not.toHaveBeenCalled();

        fireEvent.click(screen.getByRole('button', {name: 'Confirm Agent Deletion'}));

        expect(deleteAgentMutate).toHaveBeenCalledWith({id: '1'});
    });

    it('refreshes the agents and their deployments after the agent is deleted', () => {
        const invalidateQueriesSpy = vi.spyOn(QueryClient.prototype, 'invalidateQueries');

        renderItem({});

        const [options] = vi.mocked(useDeleteAiAgentMutation).mock.calls.at(-1)!;

        act(() => {
            // eslint-disable-next-line @typescript-eslint/no-explicit-any
            (options?.onSuccess as any)?.();
        });

        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['aiAgents']});
        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['aiAgentDeployments']});

        invalidateQueriesSpy.mockRestore();
    });

    it('makes the agent link the click target of the whole row, with the menu and tooltips above it', () => {
        renderItem({lastModifiedDate: '2026-09-22T07:58:07Z'});

        const link = screen.getByRole('link', {name: 'Link to agent Refund Agent'});
        const row = link.parentElement!;

        expect(row).not.toHaveAttribute('role');
        expect(row).toHaveClass('relative');
        expect(link).toHaveClass('after:absolute', 'after:inset-0');
        expect(screen.getByRole('button', {name: 'Agent actions'})).toHaveClass('relative', 'z-10');
        expect(screen.getByText(/^Modified at /).closest('button')).toHaveClass('relative', 'z-10');
    });

    it('opens the agent from the Edit menu item', () => {
        navigateMock.mockClear();

        renderItem({id: '3', projectId: '9'});

        fireEvent.click(screen.getByRole('button', {name: 'Edit'}));

        expect(navigateMock).toHaveBeenCalledWith('/automation/projects/9/agents/3');
    });

    it('exports the agent from the row menu', async () => {
        exportAgentMock.mockReset().mockResolvedValue(undefined);
        toastErrorMock.mockClear();

        renderItem({id: '3', title: 'Billing Agent'});

        fireEvent.click(screen.getByRole('button', {name: 'Export'}));

        await waitFor(() => expect(exportAgentMock).toHaveBeenCalledWith('3', 'Billing Agent'));

        expect(toastErrorMock).not.toHaveBeenCalled();
    });

    it('reports a failed export', async () => {
        exportAgentMock.mockReset().mockRejectedValue(new Error('Export failed'));
        toastErrorMock.mockClear();

        renderItem({});

        fireEvent.click(screen.getByRole('button', {name: 'Export'}));

        await waitFor(() => expect(toastErrorMock).toHaveBeenCalledWith('Export failed'));
    });

    it('reports a failed export that carries no error message', async () => {
        exportAgentMock.mockReset().mockRejectedValue('boom');
        toastErrorMock.mockClear();

        renderItem({});

        fireEvent.click(screen.getByRole('button', {name: 'Export'}));

        await waitFor(() => expect(toastErrorMock).toHaveBeenCalledWith('Failed to export the agent.'));
    });

    it('reports a failed deletion', () => {
        toastErrorMock.mockClear();

        renderItem({});

        const [options] = vi.mocked(useDeleteAiAgentMutation).mock.calls.at(-1)!;

        act(() => {
            // eslint-disable-next-line @typescript-eslint/no-explicit-any
            (options?.onError as any)?.(new Error('Agent is in use'));
        });

        expect(toastErrorMock).toHaveBeenCalledWith('Agent is in use');

        act(() => {
            // eslint-disable-next-line @typescript-eslint/no-explicit-any
            (options?.onError as any)?.('boom');
        });

        expect(toastErrorMock).toHaveBeenCalledWith('Failed to delete the agent.');
    });

    it('refreshes the project and its versions and confirms once the project is published', () => {
        const invalidateQueriesSpy = vi.spyOn(QueryClient.prototype, 'invalidateQueries');

        toastSuccessMock.mockClear();

        renderItem({projectId: '7'});

        act(() => {
            publishProjectMutationOptions.current?.onSuccess?.();
        });

        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['projects']});
        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: expect.arrayContaining([7])});
        expect(toastSuccessMock).toHaveBeenCalledWith('The project has been published.');

        invalidateQueriesSpy.mockRestore();
    });
});

import {aiAgentChannelDefinitionsQueryResult} from '@/pages/automation/agents/hooks/aiAgentChannelDefinitions.fixture';
import {AiAgentRespondentsProblem} from '@/shared/middleware/graphql';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {ReactNode} from 'react';
import {beforeAll, beforeEach, describe, expect, it, vi} from 'vitest';

import AgentApprovalSettings from '../AgentApprovalSettings';

beforeAll(() => {
    Element.prototype.hasPointerCapture = vi.fn(() => false);
    Element.prototype.setPointerCapture = vi.fn();
    Element.prototype.releasePointerCapture = vi.fn();
    Element.prototype.scrollIntoView = vi.fn();
});

const {
    addAgentElementMutate,
    deleteAgentElementMutate,
    getComponentDefinitionsQuery,
    getWorkspaceConnectionsQuery,
    invalidateAgentQueriesMock,
    mutationOptions,
    mutationPendingState,
    toastErrorMock,
    updateAgentElementMutate,
} = vi.hoisted(() => ({
    addAgentElementMutate: vi.fn(),
    deleteAgentElementMutate: vi.fn(),
    getComponentDefinitionsQuery: vi.fn().mockReturnValue({
        data: [{name: 'approvalTask', version: 1}],
    }),
    getWorkspaceConnectionsQuery: vi.fn().mockReturnValue({data: []}),
    invalidateAgentQueriesMock: vi.fn(),
    mutationOptions: {} as Record<string, {onError: (error: unknown) => void; onSuccess: () => void}>,
    mutationPendingState: {isAddPending: false},
    toastErrorMock: vi.fn(),
    updateAgentElementMutate: vi.fn(),
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: vi.fn((selector) => selector({currentWorkspaceId: 7})),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: vi.fn((selector) => selector({currentEnvironmentId: 123})),
}));

vi.mock('@/shared/queries/automation/connections.queries', () => ({
    useGetWorkspaceConnectionsQuery: getWorkspaceConnectionsQuery,
}));

vi.mock('@/shared/queries/automation/componentDefinitions.queries', () => ({
    useGetComponentDefinitionsQuery: getComponentDefinitionsQuery,
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useAddAiAgentElementMutation: (options: never) => {
        mutationOptions.add = options;

        return {isPending: mutationPendingState.isAddPending, mutate: addAgentElementMutate};
    },
    useAiAgentChannelDefinitionsQuery: () => aiAgentChannelDefinitionsQueryResult(),
    useDeleteAiAgentElementMutation: (options: never) => {
        mutationOptions.delete = options;

        return {isPending: false, mutate: deleteAgentElementMutate};
    },
    useUpdateAiAgentElementMutation: (options: never) => {
        mutationOptions.update = options;

        return {isPending: false, mutate: updateAgentElementMutate};
    },
}));

vi.mock('@/pages/automation/agents/utils/invalidateAgentQueries', () => ({default: invalidateAgentQueriesMock}));

vi.mock('@/pages/automation/agents/components/detail/AgentRespondentsField', () => ({
    default: ({
        agentId,
        respondents,
        respondentsProblem,
    }: {
        agentId: string;
        respondents: unknown[];
        respondentsProblem?: string;
    }) => <div>{`respondents field of ${agentId} with ${respondents.length} ${respondentsProblem ?? ''}`}</div>,
}));

vi.mock('sonner', () => ({toast: {error: toastErrorMock}}));

const wrap = (ui: ReactNode) => {
    const queryClient = new QueryClient({defaultOptions: {mutations: {retry: false}, queries: {retry: false}}});

    return render(<QueryClientProvider client={queryClient}>{ui}</QueryClientProvider>);
};

const approvalToolElement = {
    connectionId: null,
    id: 'approval-tool-1',
    kind: 'APPROVAL_TOOL',
    parameters: {},
    position: 0,
    referenceId: null,
};

const approvalGateElement = {
    connectionId: null,
    id: 'approval-gate-1',
    kind: 'APPROVAL_GATE',
    parameters: {},
    position: 0,
    referenceId: null,
};

beforeEach(() => {
    addAgentElementMutate.mockReset();
    deleteAgentElementMutate.mockReset();
    updateAgentElementMutate.mockReset();
    getWorkspaceConnectionsQuery.mockReset().mockReturnValue({data: []});
    getComponentDefinitionsQuery.mockReset().mockReturnValue({
        data: [{name: 'approvalTask', version: 1}],
    });
    mutationPendingState.isAddPending = false;
    invalidateAgentQueriesMock.mockReset();
    toastErrorMock.mockReset();
});

const approvalChannelsFixture = [
    {channelType: 'chat', connectionId: null, id: 'chat-1', parameters: {}, position: 0},
    {channelType: 'slack', connectionId: 'conn-1', id: 'slack-1', parameters: {}, position: 1},
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
] as any;

describe('AgentApprovalSettings', () => {
    it('names the agent channels approvals are delivered over', () => {
        wrap(
            <AgentApprovalSettings
                agentId="agent-1"
                channels={approvalChannelsFixture}
                elements={[approvalToolElement]}
                respondents={[]}
            />
        );

        expect(screen.getByText(/delivered to the agent's channels: Chat, Slack/)).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Add channel'})).not.toBeInTheDocument();
    });

    it('names an approval-capable channel by its declared title and skips one that declares none', () => {
        wrap(
            <AgentApprovalSettings
                agentId="agent-1"
                channels={
                    [
                        {channelType: 'twilio', connectionId: 'conn-2', id: 'twilio-1', parameters: {}, position: 0},
                        {channelType: 'workflowCall', connectionId: null, id: 'wc-1', parameters: {}, position: 1},
                        // eslint-disable-next-line @typescript-eslint/no-explicit-any
                    ] as any
                }
                elements={[approvalToolElement]}
                respondents={[]}
            />
        );

        expect(screen.getByText(/delivered to the agent's channels: Twilio \(WhatsApp\)\./)).toBeInTheDocument();
    });

    it('says that a scheduled agent also gets its approvals under Approval Tasks', () => {
        wrap(
            <AgentApprovalSettings
                agentId="agent-1"
                channels={[
                    ...approvalChannelsFixture,
                    {channelType: 'schedule', connectionId: null, id: 'schedule-1', parameters: {}, position: 2},
                ]}
                elements={[approvalToolElement]}
                respondents={[]}
            />
        );

        expect(
            screen.getByText(/channels: Chat, Slack\. .*schedule.*Approval Tasks, where an administrator decides it/)
        ).toBeInTheDocument();
    });

    it('names Approval Tasks as the fallback for an agent without a schedule', () => {
        wrap(
            <AgentApprovalSettings
                agentId="agent-1"
                channels={approvalChannelsFixture}
                elements={[approvalToolElement]}
                respondents={[]}
            />
        );

        expect(
            screen.getByText(/channels: Chat, Slack\. If no channel can ask, .* is listed under Approval Tasks/)
        ).toBeInTheDocument();
    });

    it('warns when the agent has no channel that can carry an approval', () => {
        wrap(
            <AgentApprovalSettings
                agentId="agent-1"
                // eslint-disable-next-line @typescript-eslint/no-explicit-any
                channels={[{channelType: 'workflowCall', id: 'wc-1', parameters: {}, position: 0}] as any}
                elements={[approvalToolElement]}
                respondents={[]}
            />
        );

        expect(screen.getByText(/no channel that can carry an approval/)).toBeInTheDocument();
    });

    it('adds an APPROVAL_TOOL element when the request-approval switch is turned on', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        wrap(
            <AgentApprovalSettings
                agentId="agent-1"
                channels={approvalChannelsFixture}
                elements={[]}
                respondents={[]}
            />
        );

        await user.click(screen.getByRole('switch', {name: 'Agent may request approval'}));

        expect(addAgentElementMutate).toHaveBeenCalledWith({input: {agentId: 'agent-1', kind: 'APPROVAL_TOOL'}});
    });

    it('deletes the APPROVAL_TOOL element when the request-approval switch is turned off', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        wrap(
            <AgentApprovalSettings
                agentId="agent-1"
                channels={approvalChannelsFixture}
                elements={[approvalToolElement]}
                respondents={[]}
            />
        );

        await user.click(screen.getByRole('switch', {name: 'Agent may request approval'}));

        expect(deleteAgentElementMutate).toHaveBeenCalledWith({id: 'approval-tool-1'});
    });

    it('disables the request-approval switch while a mutation is pending', () => {
        mutationPendingState.isAddPending = true;

        wrap(
            <AgentApprovalSettings
                agentId="agent-1"
                channels={approvalChannelsFixture}
                elements={[]}
                respondents={[]}
            />
        );

        expect(screen.getByRole('switch', {name: 'Agent may request approval'})).toBeDisabled();
    });

    it('adds an APPROVAL_GATE element when the tool-approval switch is turned on', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        wrap(
            <AgentApprovalSettings
                agentId="agent-1"
                channels={approvalChannelsFixture}
                elements={[]}
                respondents={[]}
            />
        );

        await user.click(screen.getByRole('switch', {name: 'Tool approval'}));

        expect(addAgentElementMutate).toHaveBeenCalledWith({input: {agentId: 'agent-1', kind: 'APPROVAL_GATE'}});
    });

    it('deletes the APPROVAL_GATE element when the tool-approval switch is turned off', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        wrap(
            <AgentApprovalSettings
                agentId="agent-1"
                channels={approvalChannelsFixture}
                elements={[approvalGateElement]}
                respondents={[]}
            />
        );

        await user.click(screen.getByRole('switch', {name: 'Tool approval'}));

        expect(deleteAgentElementMutate).toHaveBeenCalledWith({id: 'approval-gate-1'});
    });

    it('shows the expiry input only once the tool-approval switch is on', async () => {
        const {unmount} = wrap(
            <AgentApprovalSettings
                agentId="agent-1"
                channels={approvalChannelsFixture}
                elements={[]}
                respondents={[]}
            />
        );

        expect(screen.queryByLabelText('Approval expires after (days)')).not.toBeInTheDocument();

        unmount();

        wrap(
            <AgentApprovalSettings
                agentId="agent-1"
                channels={approvalChannelsFixture}
                elements={[approvalGateElement]}
                respondents={[]}
            />
        );

        expect(screen.getByLabelText('Approval expires after (days)')).toHaveAttribute('placeholder', '60');
    });

    it('hides the approval channels block when both switches are off', () => {
        wrap(
            <AgentApprovalSettings
                agentId="agent-1"
                channels={approvalChannelsFixture}
                elements={[]}
                respondents={[]}
            />
        );

        expect(screen.queryByRole('button', {name: 'Add channel'})).not.toBeInTheDocument();
        expect(screen.queryByRole('listitem', {name: 'Chat'})).not.toBeInTheDocument();
    });

    it('names the delivery channels when only the tool-approval switch is on', () => {
        wrap(
            <AgentApprovalSettings
                agentId="agent-1"
                channels={approvalChannelsFixture}
                elements={[approvalGateElement]}
                respondents={[]}
            />
        );

        expect(screen.getByText(/delivered to the agent's channels/)).toBeInTheDocument();
    });

    it('saves a whole number of days as the approval expiry when the input loses focus', async () => {
        const user = userEvent.setup();

        wrap(
            <AgentApprovalSettings
                agentId="agent-1"
                channels={approvalChannelsFixture}
                elements={[{...approvalGateElement, parameters: {approvalExpiresIn: 4}}]}
                respondents={[]}
            />
        );

        const expiryInput = screen.getByLabelText('Approval expires after (days)');

        expect(expiryInput).toHaveValue(4);

        await user.clear(expiryInput);
        await user.type(expiryInput, '7.8');
        await user.tab();

        expect(updateAgentElementMutate).toHaveBeenCalledWith({
            input: {id: 'approval-gate-1', parameters: {approvalExpiresIn: 7, approvalExpiresInUnit: 'DAYS'}},
        });
    });

    it.each(['', '   ', '0', '-2'])('leaves the approval expiry unchanged for the input %j', async (value) => {
        const user = userEvent.setup();

        wrap(
            <AgentApprovalSettings
                agentId="agent-1"
                channels={approvalChannelsFixture}
                elements={[approvalGateElement]}
                respondents={[]}
            />
        );

        const expiryInput = screen.getByLabelText('Approval expires after (days)');

        expect(expiryInput).toHaveValue(null);

        await user.click(expiryInput);

        if (value) {
            await user.type(expiryInput, value);
        }

        await user.tab();

        expect(updateAgentElementMutate).not.toHaveBeenCalled();
    });

    it('refreshes the agent after each approval element change', () => {
        wrap(
            <AgentApprovalSettings
                agentId="agent-1"
                channels={approvalChannelsFixture}
                elements={[]}
                respondents={[]}
            />
        );

        mutationOptions.add.onSuccess();
        mutationOptions.update.onSuccess();
        mutationOptions.delete.onSuccess();

        expect(invalidateAgentQueriesMock).toHaveBeenCalledTimes(3);
    });

    it('reports a failed approval element change', () => {
        wrap(
            <AgentApprovalSettings
                agentId="agent-1"
                channels={approvalChannelsFixture}
                elements={[]}
                respondents={[]}
            />
        );

        mutationOptions.add.onError(new Error('Not allowed'));
        mutationOptions.delete.onError('boom');

        expect(toastErrorMock).toHaveBeenCalledWith('Not allowed');
        expect(toastErrorMock).toHaveBeenCalledWith('Failed to save.');
    });

    describe('who can answer', () => {
        const respondents = [
            {activeAccount: true, id: 'ana@example.com', name: 'Ana', place: 'BYTECHEF'},
            // eslint-disable-next-line @typescript-eslint/no-explicit-any
        ] as any;

        const createMcpElement = (writeToolsPermission: string) => ({
            connectionId: 'conn-3',
            id: 'mcp-1',
            kind: 'TOOL',
            parameters: {
                actionName: 'mcpTools',
                componentName: 'mcpClient',
                componentVersion: 1,
                parameters: {toolFilterType: 'permissions', writeToolsPermission},
            },
            position: 0,
            referenceId: null,
        });

        it('shows the field when a switch is on, when an MCP server asks first, and when a list is saved', () => {
            for (const elements of [[approvalToolElement], [approvalGateElement], [createMcpElement('ask')]]) {
                const {unmount} = wrap(
                    <AgentApprovalSettings
                        agentId="agent-1"
                        channels={approvalChannelsFixture}
                        elements={elements}
                        respondents={[]}
                    />
                );

                expect(screen.getByText('respondents field of agent-1 with 0')).toBeInTheDocument();

                unmount();
            }

            wrap(
                <AgentApprovalSettings
                    agentId="agent-1"
                    channels={approvalChannelsFixture}
                    elements={[]}
                    respondents={respondents}
                />
            );

            expect(screen.getByText('respondents field of agent-1 with 1')).toBeInTheDocument();
        });

        it('shows the field when the saved list cannot be read', () => {
            wrap(
                <AgentApprovalSettings
                    agentId="agent-1"
                    channels={approvalChannelsFixture}
                    elements={[]}
                    respondents={[]}
                    respondentsProblem={'UNREADABLE' as AiAgentRespondentsProblem}
                />
            );

            expect(screen.getByText('respondents field of agent-1 with 0 UNREADABLE')).toBeInTheDocument();
        });

        it('keeps the expiry field while the agent changes, and shows the new value after a change elsewhere', () => {
            const createSettings = (approvalExpiresIn: number, externalChangeRevision: number) => (
                <AgentApprovalSettings
                    agentId="agent-1"
                    channels={approvalChannelsFixture}
                    elements={[{...approvalGateElement, parameters: {approvalExpiresIn}}]}
                    externalChangeRevision={externalChangeRevision}
                    respondents={[]}
                />
            );

            const queryClient = new QueryClient();

            const {rerender} = render(createSettings(5, 0), {
                wrapper: ({children}) => <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>,
            });

            rerender(createSettings(9, 1));

            expect(screen.getByLabelText('Approval expires after (days)')).toHaveValue(9);
        });

        it('hides the field when the agent cannot ask and has no list', () => {
            wrap(
                <AgentApprovalSettings
                    agentId="agent-1"
                    channels={approvalChannelsFixture}
                    elements={[createMcpElement('block')]}
                    respondents={[]}
                />
            );

            expect(screen.queryByText(/respondents field/)).not.toBeInTheDocument();
        });

        it.each([
            [
                'with a schedule',
                [{channelType: 'schedule', connectionId: null, id: 's-1', parameters: {}, position: 2}],
            ],
            ['without a schedule', []],
        ])('names the listed people instead of an administrator when there is a list, %s', (_name, channels) => {
            wrap(
                <AgentApprovalSettings
                    agentId="agent-1"
                    channels={[...approvalChannelsFixture, ...channels]}
                    elements={[approvalToolElement]}
                    respondents={respondents}
                />
            );

            expect(
                screen.getByText(
                    "Approvals are delivered to the agent's channels: Chat, Slack. Each listed person also gets " +
                        'every approval under Approval Tasks.'
                )
            ).toBeInTheDocument();
            expect(screen.queryByText(/administrator/)).not.toBeInTheDocument();
        });

        it('says that listed people are asked only over the channels while the Approval Task component is disabled', () => {
            getComponentDefinitionsQuery.mockReturnValue({data: []});

            wrap(
                <AgentApprovalSettings
                    agentId="agent-1"
                    channels={approvalChannelsFixture}
                    elements={[approvalToolElement]}
                    respondents={respondents}
                />
            );

            expect(
                screen.getByText(
                    "Approvals are delivered to the agent's channels: Chat, Slack. An administrator disabled the " +
                        'Approval Task component, so listed people are asked only over these channels. A run fails ' +
                        'when none of them can deliver an approval.'
                )
            ).toBeInTheDocument();
        });

        it('says that approvals fail while the Approval Task component is disabled and no channel can ask', () => {
            getComponentDefinitionsQuery.mockReturnValue({data: []});

            wrap(
                <AgentApprovalSettings
                    agentId="agent-1"
                    channels={[]}
                    elements={[approvalToolElement]}
                    respondents={respondents}
                />
            );

            expect(
                screen.getByText(
                    'This agent has no channel that can carry an approval. An administrator disabled the Approval ' +
                        'Task component, so a run fails when it needs an approval.'
                )
            ).toBeInTheDocument();
        });

        it('does not promise Approval Tasks without a list while the Approval Task component is disabled', () => {
            getComponentDefinitionsQuery.mockReturnValue({data: []});

            wrap(
                <AgentApprovalSettings
                    agentId="agent-1"
                    channels={approvalChannelsFixture}
                    elements={[approvalToolElement]}
                    respondents={[]}
                />
            );

            expect(
                screen.getByText(
                    "Approvals are delivered to the agent's channels: Chat, Slack. An administrator disabled the " +
                        'Approval Task component, so a run fails when none of these channels can deliver an approval.'
                )
            ).toBeInTheDocument();
        });

        it('does not call the Approval Task component disabled before the components are loaded', () => {
            getComponentDefinitionsQuery.mockReturnValue({data: undefined});

            wrap(
                <AgentApprovalSettings
                    agentId="agent-1"
                    channels={approvalChannelsFixture}
                    elements={[approvalToolElement]}
                    respondents={respondents}
                />
            );

            expect(screen.queryByText(/disabled/)).not.toBeInTheDocument();
        });
    });
});

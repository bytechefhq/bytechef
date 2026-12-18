import {AiChatIdContext} from '@/shared/components/ai-chat/aiChatIdContext';
import {aiChatPendingConnectionsStore} from '@/shared/components/ai-chat/stores/useAiChatPendingConnectionsStore';
import {render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({
    append: vi.fn(),
    createdConnectionId: 42,
    isRunning: false,
    listeners: new Set<() => void>(),
}));

vi.mock('@assistant-ui/react', () => {
    const aui = {
        subscribe: (listener: () => void) => {
            hoisted.listeners.add(listener);

            return () => hoisted.listeners.delete(listener);
        },
        thread: {append: hoisted.append, getState: () => ({isRunning: hoisted.isRunning})},
    };

    return {useAui: vi.fn(() => aui)};
});

vi.mock('@/shared/queries/automation/componentDefinitions.queries', () => ({
    useGetComponentDefinitionsQuery: vi.fn(),
}));

// `useGetComponentDefinitionQuery` (singular) opens the dialog pre-selected on the requested
// component. Mocked as a no-op for tests that don't exercise pre-selection.
vi.mock('@/shared/queries/platform/componentDefinitions.queries', () => ({
    useGetComponentDefinitionQuery: vi.fn(() => ({data: undefined})),
}));

vi.mock('@/shared/mutations/automation/connections.mutations', () => ({
    useCreateConnectionMutation: vi.fn(),
}));

vi.mock('@/shared/queries/automation/connections.queries', () => ({
    ConnectionKeys: {
        connectionTags: (id: number) => ['connectionTags', id],
        connections: ['connections'],
    },
    useGetConnectionTagsQuery: vi.fn(),
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: vi.fn(() => 1),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: vi.fn(() => 0),
}));

// Mock useQueryClient so the component can call `invalidateQueries` without a real QueryClientProvider.
vi.mock('@tanstack/react-query', async () => {
    const actual = await vi.importActual<typeof import('@tanstack/react-query')>('@tanstack/react-query');

    return {
        ...actual,
        useQueryClient: vi.fn(() => ({
            invalidateQueries: vi.fn().mockResolvedValue(undefined),
        })),
    };
});

// Mock the dialog so we can trigger onConnectionCreate from a test-only button.
vi.mock('@/shared/components/connection/ConnectionDialog', () => ({
    default: ({
        connection,
        onClose,
        onConnectionCreate,
    }: {
        connection?: {name?: string};
        onClose?: () => void;
        onConnectionCreate?: (id: number, name: string) => void;
    }) => (
        <div data-testid="connection-dialog">
            <span>{`Name: ${connection?.name}`}</span>

            <button onClick={onClose} type="button">
                Close
            </button>

            <button onClick={() => onConnectionCreate?.(hoisted.createdConnectionId, 'Team Slack')} type="button">
                Simulate Create
            </button>
        </div>
    ),
}));

const {useGetComponentDefinitionsQuery} = await import('@/shared/queries/automation/componentDefinitions.queries');
const mockUseGetComponentDefinitionsQuery = vi.mocked(useGetComponentDefinitionsQuery);

const COMPONENT_DEFINITIONS_FIXTURE = [
    {name: 'slack', title: 'Slack'},
    {name: 'gmail', title: 'Gmail'},
];

const DEFAULT_DATA = {
    componentLabel: 'Slack',
    componentName: 'slack',
    kind: 'create-connection' as const,
};

const renderMessage = async (data = DEFAULT_DATA, chatId?: string) => {
    const {default: CreateConnectionMessage} = await import('../CreateConnectionMessage');

    return render(
        <AiChatIdContext.Provider value={chatId}>
            <CreateConnectionMessage data={data} name="create-connection" status={{type: 'complete'}} type="data" />
        </AiChatIdContext.Provider>
    );
};

const createConnectionWhileReplyRuns = async (chatId: string) => {
    hoisted.isRunning = true;

    const renderResult = await renderMessage(DEFAULT_DATA, chatId);

    await userEvent.click(screen.getByRole('button', {name: /connect slack/i}));
    await userEvent.click(await screen.findByRole('button', {name: /simulate create/i}));

    expect(await screen.findByText(/connection ready/i)).toBeInTheDocument();

    return renderResult;
};

const notifyThreadListeners = () => {
    for (const listener of [...hoisted.listeners]) {
        listener();
    }
};

describe('CreateConnectionMessage', () => {
    beforeEach(() => {
        hoisted.append.mockReset();
        hoisted.createdConnectionId = 42;
        hoisted.isRunning = false;
        hoisted.listeners.clear();

        aiChatPendingConnectionsStore.setState({pendingConnections: {}});

        mockUseGetComponentDefinitionsQuery.mockReturnValue({
            data: COMPONENT_DEFINITIONS_FIXTURE,
            isLoading: false,
        } as never);
    });

    it('renders a Connect button with the component label', async () => {
        // The component is intentionally narrowly scoped to "create new connection" — selecting from
        // existing connections is handled by selectConnection (dropdown UX). One unambiguous button
        // replaces the prior select + plus-button layout that conflated the two intents.
        await renderMessage();

        expect(screen.getByRole('button', {name: /connect slack/i})).toBeInTheDocument();
    });

    it('says why it asks for the connection, since the turn ends at the card', async () => {
        await renderMessage();

        expect(screen.getByText('To continue, connect your Slack account.')).toBeInTheDocument();
    });

    it('opens the ConnectionDialog when the Connect button is clicked', async () => {
        await renderMessage();

        await userEvent.click(screen.getByRole('button', {name: /connect slack/i}));

        await waitFor(() => {
            expect(screen.getByTestId('connection-dialog')).toBeInTheDocument();
        });
    });

    it('fills in the connection name the assistant suggested', async () => {
        await renderMessage({...DEFAULT_DATA, suggestedName: 'Support Slack'} as never);

        await userEvent.click(screen.getByRole('button', {name: /connect slack/i}));

        expect(await screen.findByText('Name: Support Slack')).toBeInTheDocument();
    });

    it('closes the ConnectionDialog when onClose is called', async () => {
        await renderMessage();

        await userEvent.click(screen.getByRole('button', {name: /connect slack/i}));

        await waitFor(() => screen.getByTestId('connection-dialog'));

        await userEvent.click(screen.getByRole('button', {name: /^close$/i}));

        await waitFor(() => {
            expect(screen.queryByTestId('connection-dialog')).not.toBeInTheDocument();
        });
    });

    it('renders null while component definitions are loading', async () => {
        // Showing the button before component definitions are available would open a malformed dialog
        // (no pre-selected component). Render nothing until the catalog lands.
        mockUseGetComponentDefinitionsQuery.mockReturnValue({
            data: undefined,
            isLoading: true,
        } as never);

        const {container} = await renderMessage();

        expect(container.firstChild).toBeNull();
    });

    it('renders an error + Retry button when the component-definitions endpoint fails', async () => {
        // Without this surface, a flaky catalog endpoint silently disables the connect flow and the user
        // has no idea the agent's tool call ever fired.
        const refetch = vi.fn();

        mockUseGetComponentDefinitionsQuery.mockReturnValue({
            data: undefined,
            error: new Error('500: catalog down'),
            isError: true,
            isLoading: false,
            refetch,
        } as never);

        await renderMessage();

        expect(screen.getByText(/could not load component definitions/i)).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: /retry/i}));

        expect(refetch).toHaveBeenCalledOnce();
    });

    it('shows a "Connection ready" confirmation after the dialog reports a successful create', async () => {
        // End-to-end happy path: button → dialog → simulate create → confirmation row replaces the button.
        await renderMessage();

        await userEvent.click(screen.getByRole('button', {name: /connect slack/i}));

        await waitFor(() => screen.getByTestId('connection-dialog'));

        await userEvent.click(screen.getByRole('button', {name: /simulate create/i}));

        await waitFor(() => {
            expect(screen.getByText(/connection ready/i)).toBeInTheDocument();
            expect(screen.getByText('Team Slack')).toBeInTheDocument();
        });

        // The Connect button is replaced by the confirmation.
        expect(screen.queryByRole('button', {name: /connect slack/i})).not.toBeInTheDocument();
    });

    it('tells the assistant about the new connection, so the chat continues on its own', async () => {
        await renderMessage();

        await userEvent.click(screen.getByRole('button', {name: /connect slack/i}));

        expect(hoisted.append).not.toHaveBeenCalled();

        await userEvent.click(await screen.findByRole('button', {name: /simulate create/i}));

        await waitFor(() => {
            expect(hoisted.append).toHaveBeenCalledExactlyOnceWith({
                content: [{text: 'User connected: Team Slack (ID: 42)', type: 'text'}],
                role: 'system',
            });
        });
    });

    it('waits for a reply that is still running before it tells the assistant about the connection', async () => {
        hoisted.isRunning = true;

        await renderMessage();

        await userEvent.click(screen.getByRole('button', {name: /connect slack/i}));
        await userEvent.click(await screen.findByRole('button', {name: /simulate create/i}));

        expect(await screen.findByText(/connection ready/i)).toBeInTheDocument();

        notifyThreadListeners();

        expect(hoisted.append).not.toHaveBeenCalled();

        hoisted.isRunning = false;

        notifyThreadListeners();
        notifyThreadListeners();

        expect(hoisted.append).toHaveBeenCalledExactlyOnceWith({
            content: [{text: 'User connected: Team Slack (ID: 42)', type: 'text'}],
            role: 'system',
        });
    });

    it('stays silent when the chat is closed before the running reply ends', async () => {
        hoisted.isRunning = true;

        const {unmount} = await renderMessage();

        await userEvent.click(screen.getByRole('button', {name: /connect slack/i}));
        await userEvent.click(await screen.findByRole('button', {name: /simulate create/i}));

        expect(await screen.findByText(/connection ready/i)).toBeInTheDocument();

        unmount();

        hoisted.isRunning = false;

        notifyThreadListeners();

        expect(hoisted.append).not.toHaveBeenCalled();
    });

    it('tells the assistant about the connection once the user returns to the chat', async () => {
        const {unmount} = await createConnectionWhileReplyRuns('chat-1');

        unmount();

        hoisted.isRunning = false;

        await renderMessage(DEFAULT_DATA, 'chat-1');

        expect(screen.getByText(/connection ready/i)).toBeInTheDocument();
        expect(hoisted.append).toHaveBeenCalledExactlyOnceWith({
            content: [{text: 'User connected: Team Slack (ID: 42)', type: 'text'}],
            role: 'system',
        });
        expect(aiChatPendingConnectionsStore.getState().pendingConnections).toEqual({});
    });

    it('announces the connections of two cards for the same component in one message', async () => {
        const {default: CreateConnectionMessage} = await import('../CreateConnectionMessage');

        hoisted.isRunning = true;

        render(
            <AiChatIdContext.Provider value="chat-1">
                {['card-1', 'card-2'].map((cardId) => (
                    <CreateConnectionMessage
                        data={{...DEFAULT_DATA, cardId}}
                        key={cardId}
                        name="create-connection"
                        status={{type: 'complete'}}
                        type="data"
                    />
                ))}
            </AiChatIdContext.Provider>
        );

        for (const connectionId of [42, 43]) {
            hoisted.createdConnectionId = connectionId;

            await userEvent.click(screen.getAllByRole('button', {name: /connect slack/i})[0]);
            await userEvent.click(await screen.findByRole('button', {name: /simulate create/i}));
            await waitFor(() => expect(screen.queryByRole('button', {name: /simulate create/i})).toBeNull());
        }

        hoisted.isRunning = false;

        notifyThreadListeners();

        expect(hoisted.append).toHaveBeenCalledExactlyOnceWith({
            content: [
                {
                    text: 'User connected: Team Slack (ID: 42)\nUser connected: Team Slack (ID: 43)',
                    type: 'text',
                },
            ],
            role: 'system',
        });
        expect(aiChatPendingConnectionsStore.getState().pendingConnections).toEqual({});
    });

    it('never tells another chat about the connection', async () => {
        const {default: CreateConnectionMessage} = await import('../CreateConnectionMessage');

        const {rerender} = await createConnectionWhileReplyRuns('chat-1');

        rerender(
            <AiChatIdContext.Provider value="chat-2">
                <CreateConnectionMessage
                    data={DEFAULT_DATA}
                    name="create-connection"
                    status={{type: 'complete'}}
                    type="data"
                />
            </AiChatIdContext.Provider>
        );

        hoisted.isRunning = false;

        notifyThreadListeners();

        expect(hoisted.append).not.toHaveBeenCalled();
        expect(screen.getByRole('button', {name: /connect slack/i})).toBeInTheDocument();
    });
});

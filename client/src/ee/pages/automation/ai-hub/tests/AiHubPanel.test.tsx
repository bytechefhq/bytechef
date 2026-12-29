import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import AiHubPanel from '@/ee/pages/automation/ai-hub/AiHubPanel';
import {AiHubChatI} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {openSharedChat} from '@/ee/pages/automation/ai-hub/chats/tests/sharedChatFixture';
import useAiHubSettingsStore from '@/ee/pages/automation/ai-hub/stores/useAiHubSettingsStore';
import {aiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {writeLastUsedModel} from '@/shared/components/ai/model-picker/lastUsedModel';
import {AiHubChatKind, AiHubChatStatus} from '@/shared/middleware/graphql';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

const {
    artifactsCardStateRef,
    launcherSelectMock,
    mockArchivedChatsDataRef,
    mockChatsDataRef,
    modelPickerPropsRef,
    providerCatalogPendingRef,
    providerEnabledRef,
    threadPropsRef,
} = vi.hoisted(() => ({
    artifactsCardStateRef: {current: {available: false, visible: false}},
    launcherSelectMock: vi.fn(),
    mockArchivedChatsDataRef: {current: [] as AiHubChatI[]},
    mockChatsDataRef: {current: [] as AiHubChatI[]},
    modelPickerPropsRef: {
        current: undefined as
            | {
                  onSelectWorkflowChat?: unknown;
                  selectedModel: string | null;
                  selectedProvider: string | null;
                  workflowChats?: unknown;
              }
            | undefined,
    },
    providerCatalogPendingRef: {current: false},
    providerEnabledRef: {current: true},
    threadPropsRef: {current: undefined as {showSuggestions?: boolean} | undefined},
}));

vi.mock('@/shared/components/ai/NoAiProvidersEmptyState', () => ({
    default: ({description}: {description?: string}) => <div data-testid="no-ai-providers">{description}</div>,
}));

vi.mock('@/ee/pages/automation/ai-hub/messages/AiHubThread', () => ({
    default: (props: {showSuggestions?: boolean}) => {
        threadPropsRef.current = props;

        return <div data-testid="ai-hub-thread" />;
    },
}));

vi.mock('@/ee/pages/automation/ai-hub/composer/AiHubChatComposer', () => ({
    default: ({modelPicker}: {modelPicker?: ReactNode}) => <div data-testid="ai-hub-composer">{modelPicker}</div>,
}));

vi.mock('@/ee/pages/automation/ai-hub/artifacts/AiHubArtifactsCard', () => ({
    default: () => null,
}));

vi.mock('@/ee/pages/automation/ai-hub/artifacts/useAiHubArtifactsCard', () => ({
    default: () => ({artifacts: [], ...artifactsCardStateRef.current}),
}));

vi.mock('@/ee/pages/automation/ai-hub/hooks/useAiHubChatLaunchers', () => ({
    default: () => ({
        onSelectWorkflowChat: launcherSelectMock,
        workflowChats: [{label: 'Acme - Support', workflowExecutionId: 'exec-1'}],
    }),
}));

vi.mock('@/shared/components/ai/model-picker/ModelPicker', () => ({
    default: (props: {
        onSelectWorkflowChat?: unknown;
        selectedModel: string | null;
        selectedProvider: string | null;
        workflowChats?: unknown;
    }) => {
        modelPickerPropsRef.current = props;

        return <div data-testid="model-picker" />;
    },
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useAiDefaultModelQuery: () => ({data: undefined}),
    useAiHubChatsQuery: ({status}: {status: string}) => ({
        data: status === 'ARCHIVED' ? mockArchivedChatsDataRef.current : mockChatsDataRef.current,
        isLoading: false,
    }),
    useAiProviderCatalogQuery: () => ({
        data: providerCatalogPendingRef.current
            ? undefined
            : {
                  aiProviderCatalog: [
                      {
                          enabled: providerEnabledRef.current,
                          icon: null,
                          key: 'ai.provider.anthropic',
                          models: [{label: 'Claude Sonnet 4.6', name: 'claude-sonnet-4-6'}],
                          name: 'Anthropic',
                          supportsModelById: false,
                      },
                  ],
              },
        isPending: providerCatalogPendingRef.current,
    }),
    useCancelAiHubRunMutation: () => ({mutate: vi.fn()}),
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: {currentWorkspaceId: number}) => unknown) =>
        selector({currentWorkspaceId: 1}),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: (selector: (state: {currentEnvironmentId: number}) => unknown) =>
        selector({currentEnvironmentId: 1}),
}));

function buildChat(overrides: Partial<AiHubChatI> = {}): AiHubChatI {
    return {
        id: 1,
        isOwner: true,
        kind: AiHubChatKind.Standard,
        lastPreview: null,
        status: AiHubChatStatus.Active,
        threadId: 'thread-1',
        title: null,
        ...overrides,
    };
}

const renderPanel = () =>
    render(
        <QueryClientProvider client={new QueryClient()}>
            <MemoryRouter>
                <TooltipProvider>
                    <AiHubPanel />
                </TooltipProvider>
            </MemoryRouter>
        </QueryClientProvider>
    );

beforeEach(() => {
    aiHubTabsStore.setState({rightPanelOpen: false});
});

afterEach(() => {
    mockArchivedChatsDataRef.current = [];
    mockChatsDataRef.current = [];
    providerCatalogPendingRef.current = false;
    providerEnabledRef.current = true;
    artifactsCardStateRef.current = {available: false, visible: false};
    useAiHubSettingsStore.setState({artifactsCardHidden: false});
    aiHubChatsStore.getState().reset();
});

describe('AiHubPanel', () => {
    it('renders the New Chat fallback title, the thread and the composer', () => {
        const {container} = renderPanel();

        expect(screen.getByText('New Chat')).toBeInTheDocument();
        expect(screen.getByTestId('ai-hub-thread')).toBeInTheDocument();
        expect(screen.getByTestId('ai-hub-composer')).toBeInTheDocument();
        expect(container.querySelector('.size-full')).not.toBeNull();
    });

    it('shows the default instead of a remembered model the catalog no longer offers', () => {
        localStorage.clear();

        writeLastUsedModel(1, 'ai.provider.anthropic', 'claude-nonexistent-9');

        aiHubChatsStore.getState().setOwnChatId(41);
        aiHubChatsStore.getState().setCurrentChatId(41);

        renderPanel();

        expect(modelPickerPropsRef.current).toMatchObject({selectedModel: null, selectedProvider: null});

        localStorage.clear();
    });

    it("shows the chat's explicit pick as is", () => {
        aiHubChatsStore.getState().setOwnChatId(41);
        aiHubChatsStore.getState().setCurrentChatId(41);
        aiHubChatsStore.getState().setChatLlmSelection(41, 'ai.provider.openAi', 'gpt-5');

        renderPanel();

        expect(modelPickerPropsRef.current).toMatchObject({
            selectedModel: 'gpt-5',
            selectedProvider: 'ai.provider.openAi',
        });
    });

    it("renders the chat's title and its model picker", () => {
        mockChatsDataRef.current = [buildChat({id: 41, title: 'Quarterly report'})];
        aiHubChatsStore.getState().setOwnChatId(41);
        aiHubChatsStore.getState().setCurrentChatId(41);

        renderPanel();

        expect(screen.getByRole('heading', {name: 'Quarterly report'})).toBeInTheDocument();
        expect(screen.getByTestId('model-picker')).toBeInTheDocument();
    });

    it('passes the workflow chat launchers to the model picker', () => {
        mockChatsDataRef.current = [buildChat({id: 41, title: 'Some chat'})];
        aiHubChatsStore.getState().setOwnChatId(41);
        aiHubChatsStore.getState().setCurrentChatId(41);

        renderPanel();

        expect(modelPickerPropsRef.current).toMatchObject({
            onSelectWorkflowChat: launcherSelectMock,
            workflowChats: [{label: 'Acme - Support', workflowExecutionId: 'exec-1'}],
        });
    });

    it('keeps the thread readable and shows the no AI provider state instead of the composer when no provider is enabled', () => {
        providerEnabledRef.current = false;

        renderPanel();

        expect(screen.getByTestId('no-ai-providers')).toHaveTextContent('continue this chat');
        expect(screen.getByTestId('ai-hub-thread')).toBeInTheDocument();
        expect(threadPropsRef.current?.showSuggestions).toBe(false);
        expect(screen.queryByTestId('ai-hub-composer')).toBeNull();
        expect(screen.getByText('New Chat')).toBeInTheDocument();
    });

    it('shows neither the composer nor the no AI provider state until the provider catalog has loaded', () => {
        providerCatalogPendingRef.current = true;

        renderPanel();

        expect(screen.getByTestId('ai-hub-thread')).toBeInTheDocument();
        expect(threadPropsRef.current?.showSuggestions).toBe(false);
        expect(screen.queryByTestId('ai-hub-composer')).toBeNull();
        expect(screen.queryByTestId('no-ai-providers')).toBeNull();
        expect(screen.getByTestId('ai-hub-composer-skeleton')).toBeInTheDocument();
    });

    it('shows the composer of a workflow chat before the provider catalog has loaded', () => {
        providerCatalogPendingRef.current = true;
        mockChatsDataRef.current = [buildChat({id: 43, kind: AiHubChatKind.WorkflowChat, title: 'Acme - Support'})];
        aiHubChatsStore.getState().setOwnChatId(43);
        aiHubChatsStore.getState().setCurrentChatId(43);

        renderPanel();

        expect(screen.getByTestId('ai-hub-composer')).toBeInTheDocument();
    });

    it('keeps a workflow chat usable when no provider is enabled', () => {
        providerEnabledRef.current = false;
        mockChatsDataRef.current = [buildChat({id: 42, kind: AiHubChatKind.WorkflowChat, title: 'Acme - Support'})];
        aiHubChatsStore.getState().setOwnChatId(42);
        aiHubChatsStore.getState().setCurrentChatId(42);

        renderPanel();

        expect(screen.queryByTestId('no-ai-providers')).toBeNull();
        expect(screen.getByTestId('ai-hub-composer')).toBeInTheDocument();
    });

    it('hides the model picker and the suggestions in a workflow chat and shows the workflow badge', () => {
        mockChatsDataRef.current = [buildChat({id: 41, kind: AiHubChatKind.WorkflowChat, title: 'Acme - Support'})];
        aiHubChatsStore.getState().setOwnChatId(41);
        aiHubChatsStore.getState().setCurrentChatId(41);
        modelPickerPropsRef.current = undefined;

        renderPanel();

        expect(screen.getByTestId('ai-hub-composer')).toBeInTheDocument();
        expect(screen.queryByTestId('model-picker')).toBeNull();
        expect(screen.getByText('Workflow chat')).toBeInTheDocument();
        expect(threadPropsRef.current?.showSuggestions).toBe(false);
    });

    it('shows no workflow badge and keeps the suggestions in a standard chat', () => {
        mockChatsDataRef.current = [buildChat({id: 41, title: 'Some chat'})];
        aiHubChatsStore.getState().setOwnChatId(41);
        aiHubChatsStore.getState().setCurrentChatId(41);

        renderPanel();

        expect(screen.queryByText('Workflow chat')).toBeNull();
        expect(threadPropsRef.current?.showSuggestions).toBe(true);
    });

    it('opens the resource panel from the header', async () => {
        const user = userEvent.setup();

        renderPanel();

        await user.click(screen.getByRole('button', {name: 'Open resource panel'}));

        expect(aiHubTabsStore.getState().rightPanelOpen).toBe(true);
    });

    it('shows the plain right-panel icon on the open-panel control', () => {
        renderPanel();

        const openButton = screen.getByRole('button', {name: 'Open resource panel'});

        expect(openButton.querySelector('svg.lucide-panel-right')).not.toBeNull();
        expect(openButton.querySelector('svg.lucide-panel-right-open')).toBeNull();
    });

    it('hides the open-panel control while the panel is open', () => {
        aiHubTabsStore.setState({rightPanelOpen: true});

        renderPanel();

        expect(screen.queryByRole('button', {name: 'Open resource panel'})).toBeNull();
    });
});

describe('AiHubPanel header', () => {
    it('has no chat options menu for a chat the caller owns', () => {
        mockChatsDataRef.current = [buildChat({id: 41, title: 'Some chat'})];
        aiHubChatsStore.getState().setOwnChatId(41);
        aiHubChatsStore.getState().setCurrentChatId(41);

        renderPanel();

        expect(screen.getByRole('heading', {name: 'Some chat'})).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Chat options'})).toBeNull();
    });

    it('shows an open archived chat with its title', () => {
        mockArchivedChatsDataRef.current = [
            buildChat({id: 43, status: AiHubChatStatus.Archived, title: 'Archived chat'}),
        ];
        aiHubChatsStore.getState().setOwnChatId(43);
        aiHubChatsStore.getState().setCurrentChatId(43);

        renderPanel();

        expect(screen.getByRole('heading', {name: 'Archived chat'})).toBeInTheDocument();
    });
});

describe('AiHubPanel artifacts toggle', () => {
    it('has no artifacts toggle while the chat has no artifacts', () => {
        renderPanel();

        expect(screen.queryByRole('button', {name: /artifacts/})).toBeNull();
    });

    it('hides the visible artifacts card', async () => {
        artifactsCardStateRef.current = {available: true, visible: true};

        const user = userEvent.setup();

        renderPanel();

        const toggle = screen.getByRole('button', {name: 'Hide artifacts'});

        expect(toggle).toHaveAttribute('aria-pressed', 'true');

        await user.click(toggle);

        expect(useAiHubSettingsStore.getState().artifactsCardHidden).toBe(true);
    });

    it('shows the hidden artifacts card', async () => {
        artifactsCardStateRef.current = {available: true, visible: false};
        useAiHubSettingsStore.setState({artifactsCardHidden: true});

        const user = userEvent.setup();

        renderPanel();

        const toggle = screen.getByRole('button', {name: 'Show artifacts'});

        expect(toggle).toHaveAttribute('aria-pressed', 'false');

        await user.click(toggle);

        expect(useAiHubSettingsStore.getState().artifactsCardHidden).toBe(false);
    });

    it('replaces the composer of a view only chat with a note, even without an AI provider', () => {
        providerEnabledRef.current = false;
        openSharedChat({canParticipate: false, title: 'Lead scoring'});

        renderPanel();

        expect(screen.getByText('Lead scoring')).toBeInTheDocument();
        expect(screen.getByRole('note')).toHaveTextContent(
            'You can view this chat but not send messages. To take part, ask Ana Horvat.'
        );
        expect(screen.queryByTestId('ai-hub-composer')).not.toBeInTheDocument();
        expect(screen.queryByTestId('no-ai-providers')).not.toBeInTheDocument();
        expect(threadPropsRef.current?.showSuggestions).toBe(false);
    });

    it('keeps the composer of a shared chat the user can take part in', () => {
        openSharedChat();

        renderPanel();

        expect(screen.getByTestId('ai-hub-composer')).toBeInTheDocument();
        expect(screen.queryByRole('note')).not.toBeInTheDocument();
    });
});

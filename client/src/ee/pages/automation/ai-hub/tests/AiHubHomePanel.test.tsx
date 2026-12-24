import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import AiHubHomePanel from '@/ee/pages/automation/ai-hub/AiHubHomePanel';
import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {type AiHubWorkflowChatI} from '@/ee/pages/automation/ai-hub/hooks/useAiHubChatLaunchers';
import useAiHubSettingsStore from '@/ee/pages/automation/ai-hub/stores/useAiHubSettingsStore';
import {readLastUsedModel, writeLastUsedModel} from '@/shared/components/ai/model-picker/lastUsedModel';
import {AUTHORITIES} from '@/shared/constants';
import {ReasoningEffort} from '@/shared/middleware/graphql';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {act, render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const {catalogQueryRef, defaultModelQueryRef, launchersRef, modelPickerPropsRef, navigateMock} = vi.hoisted(() => ({
    catalogQueryRef: {
        current: {data: undefined, isPending: false} as {
            data: {aiProviderCatalog: unknown[]} | undefined;
            isPending?: boolean;
        },
    },
    defaultModelQueryRef: {
        current: {data: undefined, isPending: false} as {
            data: {aiDefaultModel: {model: string; provider: string} | null} | undefined;
            isPending: boolean;
        },
    },
    launchersRef: {
        current: {
            onSelectWorkflowChat: vi.fn(),
            workflowChats: [] as AiHubWorkflowChatI[],
        },
    },
    modelPickerPropsRef: {
        current: undefined as
            | {
                  onReasoningEffortChange: (reasoningEffort: string | null) => void;
                  selectedModel: string | null;
                  selectedProvider: string | null;
                  selectedReasoningEffort?: string | null;
              }
            | undefined,
    },
    navigateMock: vi.fn(),
}));

vi.mock('react-router-dom', async (importOriginal) => {
    const actual = await importOriginal<typeof import('react-router-dom')>();

    return {...actual, useNavigate: () => navigateMock};
});

vi.mock('@/ee/pages/automation/ai-hub/composer/AiHubChatComposer', () => ({
    default: ({modelPicker}: {modelPicker?: ReactNode}) => <div data-testid="ai-hub-composer">{modelPicker}</div>,
}));

vi.mock('@/ee/pages/automation/ai-hub/hooks/useAiHubPromptFromLocation', () => ({
    default: vi.fn(),
}));

vi.mock('@/ee/pages/automation/ai-hub/hooks/useAiHubChatLaunchers', () => ({
    default: () => launchersRef.current,
}));

vi.mock('@/ee/pages/automation/ai-hub/messages/AiHubSuggestionChips', () => ({
    default: () => <div data-testid="suggestion-chips" />,
}));

vi.mock('@/shared/components/ai/model-picker/ModelPicker', () => ({
    default: (props: {
        onReasoningEffortChange: (reasoningEffort: string | null) => void;
        selectedModel: string | null;
        selectedProvider: string | null;
        selectedReasoningEffort?: string | null;
    }) => {
        modelPickerPropsRef.current = props;

        return <div data-testid="model-picker" />;
    },
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useAiDefaultModelQuery: () => defaultModelQueryRef.current,
    useAiProviderCatalogQuery: () => catalogQueryRef.current,
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: {currentWorkspaceId: number}) => unknown) =>
        selector({currentWorkspaceId: 1}),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: (selector: (state: {currentEnvironmentId: number}) => unknown) =>
        selector({currentEnvironmentId: 1}),
}));

const ANTHROPIC_CATALOG = [
    {
        enabled: true,
        icon: null,
        key: 'ai.provider.anthropic',
        models: [{label: 'Claude Sonnet 4.6', name: 'claude-sonnet-4-6'}],
        name: 'Anthropic',
        supportsModelById: false,
    },
];

const DISABLED_CATALOG = [{...ANTHROPIC_CATALOG[0], enabled: false}];

const OLLAMA_CATALOG = [
    {
        componentName: 'ollama',
        enabled: true,
        icon: null,
        key: 'ai.provider.ollama',
        models: [{label: 'Qwen3 8B', name: 'qwen3:8b'}],
        name: 'Ollama',
        supportsModelById: true,
    },
];

const signIn = (authorities: string[]) =>
    authenticationStore.setState({account: {activated: true, authorities, login: 'user'}, authenticated: true});

const renderHome = () =>
    render(
        <MemoryRouter>
            <TooltipProvider>
                <AiHubHomePanel />
            </TooltipProvider>
        </MemoryRouter>
    );

describe('AiHubHomePanel', () => {
    beforeEach(() => {
        launchersRef.current = {onSelectWorkflowChat: vi.fn(), workflowChats: []};
        navigateMock.mockReset();

        localStorage.clear();
        useAiHubSettingsStore.setState({firstPage: false, firstPageMessageDismissed: false});

        aiHubChatsStore.getState().reset();
        authenticationStore.getState().reset();

        catalogQueryRef.current = {data: {aiProviderCatalog: ANTHROPIC_CATALOG}};
        modelPickerPropsRef.current = undefined;

        defaultModelQueryRef.current = {
            data: {aiDefaultModel: {model: 'claude', provider: 'anthropic'}},
            isPending: false,
        };
    });

    it('offers to make the AI Hub the first page only when a provider is ready', () => {
        const {unmount} = renderHome();

        expect(screen.getByRole('region', {name: 'First page'})).toBeInTheDocument();

        unmount();

        catalogQueryRef.current = {data: {aiProviderCatalog: DISABLED_CATALOG}, isPending: false};

        renderHome();

        expect(screen.queryByRole('region', {name: 'First page'})).not.toBeInTheDocument();
    });

    it('renders the welcome copy, the composer with its model picker, and the suggestions', () => {
        renderHome();

        expect(screen.getByRole('heading', {name: 'What should we get done?'})).toBeInTheDocument();
        expect(screen.getByTestId('ai-hub-composer')).toBeInTheDocument();
        expect(screen.getByTestId('model-picker')).toBeInTheDocument();
        expect(screen.getByTestId('suggestion-chips')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Hide chats'})).not.toBeInTheDocument();
    });

    it('offers an admin the same Open AI Providers action as the Copilot when no provider is set up', async () => {
        catalogQueryRef.current = {data: {aiProviderCatalog: DISABLED_CATALOG}};

        signIn([AUTHORITIES.ADMIN]);

        const user = userEvent.setup();

        renderHome();

        expect(screen.getByText('No AI provider set up')).toBeInTheDocument();
        expect(screen.queryByTestId('ai-hub-composer')).toBeNull();
        expect(screen.queryByText('Ask an administrator to set up an AI provider.')).toBeNull();
        expect(screen.getByRole('link', {name: 'How to set up AI providers'})).toHaveAttribute(
            'href',
            'https://docs.bytechef.io/platform/settings/ai/ai-providers'
        );

        await user.click(screen.getByRole('button', {name: 'Open AI Providers'}));

        expect(navigateMock).toHaveBeenCalledWith('/settings/ai-providers');
    });

    it('tells a user who is not an admin to ask an administrator when no provider is set up', () => {
        catalogQueryRef.current = {data: {aiProviderCatalog: DISABLED_CATALOG}};

        signIn([AUTHORITIES.USER]);

        renderHome();

        expect(screen.getByText('No AI provider set up')).toBeInTheDocument();
        expect(screen.getByText('Ask an administrator to set up an AI provider.')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Open AI Providers'})).toBeNull();
        expect(screen.queryByTestId('ai-hub-composer')).toBeNull();
    });

    it('shows neither the composer nor the empty state until the catalog has loaded', () => {
        catalogQueryRef.current = {data: undefined, isPending: true};

        const {rerender} = renderHome();

        expect(screen.queryByTestId('ai-hub-composer')).toBeNull();
        expect(screen.queryByTestId('suggestion-chips')).toBeNull();
        expect(screen.queryByText('No AI provider set up')).toBeNull();
        expect(screen.getByTestId('ai-hub-home-skeleton')).toBeInTheDocument();

        catalogQueryRef.current = {data: {aiProviderCatalog: DISABLED_CATALOG}, isPending: false};

        rerender(
            <MemoryRouter>
                <TooltipProvider>
                    <AiHubHomePanel />
                </TooltipProvider>
            </MemoryRouter>
        );

        expect(screen.getByText('No AI provider set up')).toBeInTheDocument();
        expect(screen.queryByTestId('ai-hub-composer')).toBeNull();
    });

    it('tells the user to download a chat model when Ollama is on but has none', () => {
        catalogQueryRef.current = {data: {aiProviderCatalog: OLLAMA_CATALOG}};
        defaultModelQueryRef.current = {data: {aiDefaultModel: null}, isPending: false};

        renderHome();

        expect(screen.getByText('No chat model available')).toBeInTheDocument();
        expect(screen.getByText(/Ollama is turned on, but it has no chat model downloaded/)).toBeInTheDocument();
        expect(screen.queryByTestId('ai-hub-composer')).toBeNull();
    });

    it('shows no composer when the enabled providers offer no chat model', () => {
        defaultModelQueryRef.current = {data: {aiDefaultModel: null}, isPending: false};

        renderHome();

        expect(screen.getByText('No chat model available')).toBeInTheDocument();
        expect(screen.queryByText(/Ollama/)).toBeNull();
        expect(screen.queryByTestId('ai-hub-composer')).toBeNull();
    });

    it('waits for the default model before showing the composer', () => {
        defaultModelQueryRef.current = {data: undefined, isPending: true};

        renderHome();

        expect(screen.getByTestId('ai-hub-home-skeleton')).toBeInTheDocument();
        expect(screen.queryByTestId('ai-hub-composer')).toBeNull();
    });

    it('treats an empty catalog as no provider set up', () => {
        catalogQueryRef.current = {data: {aiProviderCatalog: []}};

        renderHome();

        expect(screen.getByText('No AI provider set up')).toBeInTheDocument();
        expect(screen.queryByTestId('ai-hub-composer')).toBeNull();
    });

    it('lets a user start a workflow chat when no provider is set up', async () => {
        catalogQueryRef.current = {data: {aiProviderCatalog: DISABLED_CATALOG}};
        launchersRef.current = {
            onSelectWorkflowChat: vi.fn(),
            workflowChats: [
                {
                    label: 'Support - Answer tickets',
                    projectName: 'Support',
                    workflowExecutionId: 'w-1',
                    workflowLabel: 'Answer tickets',
                },
            ],
        };

        const user = userEvent.setup();

        renderHome();

        expect(screen.getByText('No AI provider set up')).toBeInTheDocument();
        expect(screen.queryByTestId('ai-hub-composer')).toBeNull();

        await user.click(screen.getByRole('button', {name: 'Support - Answer tickets'}));

        expect(launchersRef.current.onSelectWorkflowChat).toHaveBeenCalledWith('w-1', 'Support - Answer tickets');
        expect(screen.getByRole('heading', {name: 'Or start a workflow chat'})).toBeInTheDocument();
        expect(screen.getByText('Answer tickets')).toBeInTheDocument();
    });

    it('lists no workflow chats when there are none to start', () => {
        catalogQueryRef.current = {data: {aiProviderCatalog: DISABLED_CATALOG}};

        renderHome();

        expect(screen.queryByRole('heading', {name: 'Or start a workflow chat'})).toBeNull();
    });

    describe('model picker', () => {
        it('shows a remembered model the catalog offers', () => {
            writeLastUsedModel(1, 'ai.provider.anthropic', 'claude-sonnet-4-6');

            renderHome();

            expect(modelPickerPropsRef.current).toMatchObject({
                selectedModel: 'claude-sonnet-4-6',
                selectedProvider: 'ai.provider.anthropic',
            });
        });

        it('shows the default instead of a remembered model the catalog no longer offers', () => {
            writeLastUsedModel(1, 'ai.provider.anthropic', 'claude-nonexistent-9');

            renderHome();

            expect(modelPickerPropsRef.current).toMatchObject({selectedModel: null, selectedProvider: null});
        });

        it('shows the default when the catalog fails to load', () => {
            catalogQueryRef.current = {data: undefined, isPending: false};

            writeLastUsedModel(1, 'ai.provider.anthropic', 'claude-sonnet-4-6');

            renderHome();

            expect(modelPickerPropsRef.current).toMatchObject({selectedModel: null, selectedProvider: null});
        });

        it('remembers the effort picked on the default model without pinning that model', () => {
            renderHome();

            act(() => {
                modelPickerPropsRef.current?.onReasoningEffortChange('EXTRA');
            });

            expect(readLastUsedModel(1)).toEqual({model: null, provider: null, reasoningEffort: 'EXTRA'});
        });

        it('shows a remembered effort on the default model', () => {
            writeLastUsedModel(1, null, null, ReasoningEffort.High);

            renderHome();

            expect(modelPickerPropsRef.current).toMatchObject({
                selectedModel: null,
                selectedProvider: null,
                selectedReasoningEffort: 'HIGH',
            });
        });

        it('shows an explicit draft pick as is', () => {
            aiHubChatsStore.getState().setDraftLlmSelection('ai.provider.openAi', 'gpt-5');

            renderHome();

            expect(modelPickerPropsRef.current).toMatchObject({
                selectedModel: 'gpt-5',
                selectedProvider: 'ai.provider.openAi',
            });
        });
    });
});

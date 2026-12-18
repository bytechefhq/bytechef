import {ReasoningEffort} from '@/shared/middleware/graphql';
import {render, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ModelPicker from '../ModelPicker';

const {navigateMock, useAiProviderCatalogQueryMock} = vi.hoisted(() => ({
    navigateMock: vi.fn(),
    useAiProviderCatalogQueryMock: vi.fn(),
}));

vi.mock('react-router-dom', async (importOriginal) => ({
    ...(await importOriginal<typeof import('react-router-dom')>()),
    useNavigate: () => navigateMock,
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useAiProviderCatalogQuery: useAiProviderCatalogQueryMock,
}));

const catalog = [
    {
        enabled: true,
        icon: '<svg>openai</svg>',
        key: 'ai.provider.openAi',
        models: [{label: 'GPT-4o', name: 'gpt-4o'}],
        name: 'Open AI',
        supportsModelById: false,
    },
    {
        enabled: false,
        icon: '<svg>anthropic</svg>',
        key: 'ai.provider.anthropic',
        models: [],
        name: 'Anthropic',
        supportsModelById: true,
    },
];

describe('ModelPicker', () => {
    beforeEach(() => {
        windowResizeObserver();
        navigateMock.mockReset();
        useAiProviderCatalogQueryMock.mockReturnValue({data: {aiProviderCatalog: catalog}});
        localStorage.clear();
    });

    it('lists active and inactive providers', async () => {
        render(<ModelPicker environment={1} onChange={vi.fn()} selectedModel={null} selectedProvider={null} />);

        await userEvent.click(screen.getByLabelText('Select LLM provider and model'));

        expect(screen.getByText('Open AI')).toBeInTheDocument();
        expect(screen.getByText('Anthropic')).toBeInTheDocument();
    });

    it('shows the configured default model in the trigger when nothing is selected', () => {
        render(
            <ModelPicker
                defaultModel="gpt-4o"
                defaultProvider="ai.provider.openAi"
                environment={1}
                onChange={vi.fn()}
                selectedModel={null}
                selectedProvider={null}
            />
        );

        expect(screen.getByText('GPT-4o')).toBeInTheDocument();
        expect(screen.queryByText('Select model')).not.toBeInTheDocument();
    });

    it('falls back to "Select model" when no default and no selection', () => {
        render(<ModelPicker environment={1} onChange={vi.fn()} selectedModel={null} selectedProvider={null} />);

        expect(screen.getByText('Select model')).toBeInTheDocument();
    });

    it('fires the catalog query on the Development environment (id 0)', () => {
        // Environments are 0-based (DEVELOPMENT=0); the query must fire for id 0, not only for ids > 0.
        render(<ModelPicker environment={0} onChange={vi.fn()} selectedModel={null} selectedProvider={null} />);

        expect(useAiProviderCatalogQueryMock).toHaveBeenCalledWith(
            {environment: '0'},
            expect.objectContaining({enabled: true})
        );
    });

    it('shows exact selected provider+model in the trigger, not a default label', () => {
        render(
            <ModelPicker
                environment={1}
                onChange={vi.fn()}
                selectedModel="gpt-4o"
                selectedProvider="ai.provider.openAi"
            />
        );

        expect(screen.getByText('GPT-4o')).toBeInTheDocument();
        expect(screen.queryByText('Workspace default')).not.toBeInTheDocument();
    });

    it('shows the workspace-default sentinel and clears selection to (null, null) on click', async () => {
        const onChange = vi.fn();

        render(
            <ModelPicker
                environment={1}
                onChange={onChange}
                selectedModel={null}
                selectedProvider={null}
                workspaceDefaultLabel="Workspace default"
            />
        );

        expect(screen.getByLabelText('Select LLM provider and model')).toHaveTextContent('Workspace default');

        await userEvent.click(screen.getByLabelText('Select LLM provider and model'));

        await userEvent.click(screen.getByText('Use workspace default'));

        expect(onChange).toHaveBeenCalledWith(null, null);
    });

    it('renders the Personal agents section when personalAgents and onSelectPersonalAgent are passed', async () => {
        render(
            <ModelPicker
                environment={1}
                onChange={vi.fn()}
                onSelectPersonalAgent={vi.fn()}
                personalAgents={[{id: 1, name: 'A', title: 'Agent A'}]}
                selectedModel={null}
                selectedProvider={null}
            />
        );

        await userEvent.click(screen.getByLabelText('Select LLM provider and model'));

        expect(screen.getByText('Personal agents')).toBeInTheDocument();
    });

    it('sorts the models of each provider by their shown name', async () => {
        useAiProviderCatalogQueryMock.mockReturnValue({
            data: {
                aiProviderCatalog: [
                    {
                        enabled: true,
                        icon: '<svg>anthropic</svg>',
                        key: 'ai.provider.anthropic',
                        models: [
                            {label: 'Claude Opus 4.10', name: 'claude-opus-4-10'},
                            {label: 'Claude Haiku 4.5 (latest)', name: 'claude-haiku-4-5'},
                            {label: null, name: 'claude-mythos-5'},
                            {label: 'Claude Haiku 4.5', name: 'claude-haiku-4-5-20251001'},
                            {label: 'Claude Opus 4.6', name: 'claude-opus-4-6'},
                        ],
                        name: 'Anthropic',
                        supportsModelById: false,
                    },
                ],
            },
        });

        render(<ModelPicker environment={1} onChange={vi.fn()} selectedModel={null} selectedProvider={null} />);

        await userEvent.click(screen.getByLabelText('Select LLM provider and model'));
        await userEvent.click(screen.getByText('Anthropic'));

        const modelLabels = screen.getAllByRole('menuitem').map((menuItem) => menuItem.textContent);

        expect(modelLabels.slice(-5)).toEqual([
            'Claude Haiku 4.5',
            'Claude Haiku 4.5 (latest)',
            'Claude Opus 4.6',
            'Claude Opus 4.10',
            'claude-mythos-5',
        ]);
    });

    it('navigates to AI Providers settings for an inactive provider', async () => {
        render(<ModelPicker environment={1} onChange={vi.fn()} selectedModel={null} selectedProvider={null} />);

        await userEvent.click(screen.getByLabelText('Select LLM provider and model'));
        await userEvent.click(screen.getByText('Anthropic'));
        await userEvent.click(screen.getByText('Configure credentials'));

        expect(navigateMock).toHaveBeenCalledWith('/settings/ai-providers');
    });

    it('says so when an enabled provider has no chat models', async () => {
        useAiProviderCatalogQueryMock.mockReturnValue({
            data: {
                aiProviderCatalog: [
                    {
                        enabled: true,
                        icon: null,
                        key: 'ai.provider.ollama',
                        models: [],
                        name: 'Ollama',
                        supportsModelById: true,
                    },
                ],
            },
        });

        render(<ModelPicker environment={1} onChange={vi.fn()} selectedModel={null} selectedProvider={null} />);

        await userEvent.click(screen.getByLabelText('Select LLM provider and model'));
        await userEvent.click(screen.getByText('Ollama'));

        expect(screen.getByText('No chat models installed')).toBeInTheDocument();
        expect(screen.getByText('Choose model by ID')).toBeInTheDocument();
    });

    describe('reasoning effort', () => {
        const reasoningCatalog = [
            {
                enabled: true,
                icon: '<svg>anthropic</svg>',
                key: 'ai.provider.anthropic',
                models: [
                    {
                        label: 'Claude Opus 4.7',
                        name: 'claude-opus-4-7',
                        supportsReasoningEffort: true,
                        supportsReasoningEffortOff: true,
                    },
                    {
                        label: 'Claude Opus 5.5',
                        name: 'claude-opus-5-5',
                        supportsReasoningEffort: true,
                        supportsReasoningEffortOff: false,
                    },
                ],
                name: 'Anthropic',
                reasoningEffortLevels: ['LOW', 'MEDIUM', 'HIGH', 'EXTRA', 'MAX'],
                supportsModelById: false,
            },
            {
                enabled: true,
                icon: '<svg>openai</svg>',
                key: 'ai.provider.openAi',
                models: [
                    {
                        label: 'GPT-4o',
                        name: 'gpt-4o',
                        supportsReasoningEffort: false,
                        supportsReasoningEffortOff: false,
                    },
                    {
                        label: 'GPT-5.6 Sol',
                        name: 'gpt-5.6-sol',
                        supportsReasoningEffort: true,
                        supportsReasoningEffortOff: false,
                    },
                ],
                name: 'Open AI',
                reasoningEffortLevels: ['LOW', 'MEDIUM', 'HIGH', 'EXTRA'],
                supportsModelById: false,
            },
        ];

        const renderPicker = ({
            onChange = vi.fn(),
            onReasoningEffortChange = vi.fn(),
            selectedModel,
            selectedProvider,
            selectedReasoningEffort = null,
        }: {
            onChange?: (provider: string | null, model: string | null) => void;
            onReasoningEffortChange?: (reasoningEffort: ReasoningEffort | null) => void;
            selectedModel: string;
            selectedProvider: string;
            selectedReasoningEffort?: ReasoningEffort | null;
        }) =>
            render(
                <ModelPicker
                    environment={1}
                    onChange={onChange}
                    onReasoningEffortChange={onReasoningEffortChange}
                    selectedModel={selectedModel}
                    selectedProvider={selectedProvider}
                    selectedReasoningEffort={selectedReasoningEffort}
                />
            );

        beforeEach(() => {
            useAiProviderCatalogQueryMock.mockReturnValue({data: {aiProviderCatalog: reasoningCatalog}});
        });

        it('shows effort row for a reasoning model', async () => {
            renderPicker({selectedModel: 'gpt-5.6-sol', selectedProvider: 'ai.provider.openAi'});

            await userEvent.click(screen.getByLabelText('Select LLM provider and model'));

            expect(screen.getByRole('menuitem', {name: 'Effort, Default'})).toBeInTheDocument();
        });

        it('hides effort row for a non-reasoning model', async () => {
            renderPicker({selectedModel: 'gpt-4o', selectedProvider: 'ai.provider.openAi'});

            await userEvent.click(screen.getByLabelText('Select LLM provider and model'));

            expect(screen.queryByText('Effort')).not.toBeInTheDocument();
        });

        it('lists only the provider levels', async () => {
            renderPicker({selectedModel: 'gpt-5.6-sol', selectedProvider: 'ai.provider.openAi'});

            await userEvent.click(screen.getByLabelText('Select LLM provider and model'));
            await userEvent.click(screen.getByText('Effort'));

            expect(
                screen.getByText('Higher effort means more thorough responses, but takes longer and costs more.')
            ).toBeInTheDocument();
            expect(screen.getByRole('menuitem', {name: 'Default'})).toBeInTheDocument();
            expect(screen.getByRole('menuitem', {name: 'Extra'})).toBeInTheDocument();
            expect(screen.queryByRole('menuitem', {name: /^Max/})).not.toBeInTheDocument();
        });

        it('offers Off only on a model that can turn reasoning off', async () => {
            const {unmount} = renderPicker({
                selectedModel: 'claude-opus-4-7',
                selectedProvider: 'ai.provider.anthropic',
            });

            await userEvent.click(screen.getByLabelText('Select LLM provider and model'));
            await userEvent.click(screen.getByText('Effort'));

            expect(screen.getByRole('menuitem', {name: 'Off'})).toBeInTheDocument();

            unmount();

            renderPicker({selectedModel: 'claude-opus-5-5', selectedProvider: 'ai.provider.anthropic'});

            await userEvent.click(screen.getByLabelText('Select LLM provider and model'));
            await userEvent.click(screen.getByText('Effort'));

            expect(screen.queryByRole('menuitem', {name: 'Off'})).not.toBeInTheDocument();
        });

        it('resets Off when switching to a model that cannot turn reasoning off', async () => {
            const onChange = vi.fn();
            const onReasoningEffortChange = vi.fn();

            renderPicker({
                onChange,
                onReasoningEffortChange,
                selectedModel: 'claude-opus-4-7',
                selectedProvider: 'ai.provider.anthropic',
                selectedReasoningEffort: ReasoningEffort.Off,
            });

            await userEvent.click(screen.getByLabelText('Select LLM provider and model'));
            await userEvent.click(screen.getByText('Anthropic'));
            await userEvent.click(screen.getByText('Claude Opus 5.5'));

            expect(onChange).toHaveBeenCalledWith('ai.provider.anthropic', 'claude-opus-5-5');
            expect(onReasoningEffortChange).toHaveBeenCalledWith(null);
        });

        it('marks Medium as recommended', async () => {
            renderPicker({selectedModel: 'claude-opus-5-5', selectedProvider: 'ai.provider.anthropic'});

            await userEvent.click(screen.getByLabelText('Select LLM provider and model'));
            await userEvent.click(screen.getByText('Effort'));

            expect(screen.getByRole('menuitem', {name: 'Medium, Recommended'})).toBeInTheDocument();
            expect(screen.getByRole('menuitem', {name: 'Max, Highest usage'})).toHaveTextContent('MaxHighest usage');
        });

        it('picks a level', async () => {
            const onReasoningEffortChange = vi.fn();

            renderPicker({
                onReasoningEffortChange,
                selectedModel: 'claude-opus-5-5',
                selectedProvider: 'ai.provider.anthropic',
            });

            await userEvent.click(screen.getByLabelText('Select LLM provider and model'));
            await userEvent.click(screen.getByText('Effort'));
            await userEvent.click(screen.getByRole('menuitem', {name: 'High'}));

            expect(onReasoningEffortChange).toHaveBeenCalledWith('HIGH');
        });

        it('resets effort when switching to a provider without that level', async () => {
            const onChange = vi.fn();
            const onReasoningEffortChange = vi.fn();

            renderPicker({
                onChange,
                onReasoningEffortChange,
                selectedModel: 'claude-opus-5-5',
                selectedProvider: 'ai.provider.anthropic',
                selectedReasoningEffort: ReasoningEffort.Max,
            });

            await userEvent.click(screen.getByLabelText('Select LLM provider and model'));
            await userEvent.click(screen.getByText('Open AI'));
            await userEvent.click(screen.getByText('GPT-5.6 Sol'));

            expect(onChange).toHaveBeenCalledWith('ai.provider.openAi', 'gpt-5.6-sol');
            expect(onReasoningEffortChange).toHaveBeenCalledWith(null);
        });

        it('resets effort when returning to a default provider without that level', async () => {
            const onChange = vi.fn();
            const onReasoningEffortChange = vi.fn();

            render(
                <ModelPicker
                    defaultModel="gpt-5.6-sol"
                    defaultProvider="ai.provider.openAi"
                    environment={1}
                    onChange={onChange}
                    onReasoningEffortChange={onReasoningEffortChange}
                    selectedModel="claude-opus-5-5"
                    selectedProvider="ai.provider.anthropic"
                    selectedReasoningEffort={ReasoningEffort.Max}
                    workspaceDefaultLabel="Workspace default"
                />
            );

            await userEvent.click(screen.getByLabelText('Select LLM provider and model'));
            await userEvent.click(screen.getByText('Use workspace default'));

            expect(onChange).toHaveBeenCalledWith(null, null);
            expect(onReasoningEffortChange).toHaveBeenCalledWith(null);
        });

        it('resets Off when picking a default model that cannot turn reasoning off', async () => {
            const onChange = vi.fn();
            const onReasoningEffortChange = vi.fn();

            render(
                <ModelPicker
                    defaultModel="claude-opus-5-5"
                    defaultProvider="ai.provider.anthropic"
                    environment={1}
                    onChange={onChange}
                    onReasoningEffortChange={onReasoningEffortChange}
                    selectedModel="claude-opus-4-7"
                    selectedProvider="ai.provider.anthropic"
                    selectedReasoningEffort={ReasoningEffort.Off}
                    workspaceDefaultLabel="Workspace default"
                />
            );

            await userEvent.click(screen.getByLabelText('Select LLM provider and model'));
            await userEvent.click(screen.getByText('Use workspace default'));

            expect(onChange).toHaveBeenCalledWith(null, null);
            expect(onReasoningEffortChange).toHaveBeenCalledWith(null);
        });

        it('shows Default for an effort the model does not offer', async () => {
            renderPicker({
                selectedModel: 'claude-opus-5-5',
                selectedProvider: 'ai.provider.anthropic',
                selectedReasoningEffort: ReasoningEffort.Off,
            });

            await userEvent.click(screen.getByLabelText('Select LLM provider and model'));

            expect(screen.getByRole('menuitem', {name: 'Effort, Default'})).toBeInTheDocument();
        });

        it('keeps effort when the new provider has that level', async () => {
            const onReasoningEffortChange = vi.fn();

            renderPicker({
                onReasoningEffortChange,
                selectedModel: 'claude-opus-5-5',
                selectedProvider: 'ai.provider.anthropic',
                selectedReasoningEffort: ReasoningEffort.High,
            });

            await userEvent.click(screen.getByLabelText('Select LLM provider and model'));
            await userEvent.click(screen.getByText('Open AI'));
            await userEvent.click(screen.getByText('GPT-5.6 Sol'));

            expect(onReasoningEffortChange).not.toHaveBeenCalled();
        });
    });
});

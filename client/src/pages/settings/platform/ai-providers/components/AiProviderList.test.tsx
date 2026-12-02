import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {AiProvider} from '@/shared/middleware/platform/configuration';
import {createTestQueryClientWrapper} from '@/shared/util/test-utils';
import {fireEvent, render, screen} from '@testing-library/react';
import {ReactNode} from 'react';
import {describe, expect, it, vi} from 'vitest';

import AiProviderList from './AiProviderList';

// ---------------------------------------------------------------------------
// Hoisted mocks
// ---------------------------------------------------------------------------

const {enableAiProviderMutateMock} = vi.hoisted(() => ({
    enableAiProviderMutateMock: vi.fn(),
}));

vi.mock('@/shared/mutations/platform/aiProvider.mutations', () => ({
    useEnableAiProviderMutation: () => ({mutate: enableAiProviderMutateMock}),
}));

vi.mock('react-inlinesvg', () => ({
    default: ({src}: {src: string}) => <img alt="provider icon" src={src} />,
}));

// ---------------------------------------------------------------------------
// Render helper
// ---------------------------------------------------------------------------

const renderWithProviders = (ui: React.ReactElement) => {
    const QueryClientWrapper = createTestQueryClientWrapper();

    const wrapper = ({children}: {children: ReactNode}) => (
        <QueryClientWrapper>
            <TooltipProvider>{children}</TooltipProvider>
        </QueryClientWrapper>
    );

    return render(ui, {wrapper});
};

// ---------------------------------------------------------------------------
// Test data
// ---------------------------------------------------------------------------

const providers: AiProvider[] = [
    {
        apiKey: 'sk-openai',
        enabled: true,
        icon: '/icons/openai.svg',
        id: 1,
        name: 'Open AI',
        supportsEmbeddings: true,
    },
    {
        apiKey: 'sk-anthropic',
        enabled: false,
        icon: '/icons/anthropic.svg',
        id: 2,
        name: 'Anthropic',
        supportsEmbeddings: false,
    },
];

// ---------------------------------------------------------------------------
// Tests
// ---------------------------------------------------------------------------

describe('AiProviderList', () => {
    it('renders the Embeddings badge only for embedding-capable providers', () => {
        renderWithProviders(<AiProviderList aiProviders={providers} environment={1} />);

        expect(screen.getAllByText('Embeddings')).toHaveLength(1);
    });

    it('renders provider names', () => {
        renderWithProviders(<AiProviderList aiProviders={providers} environment={1} />);

        expect(screen.getByText('Open AI')).toBeInTheDocument();
        expect(screen.getByText('Anthropic')).toBeInTheDocument();
    });

    it('shows the Base URL row with the localhost default for Ollama when no URL is set', async () => {
        const ollamaProviders: AiProvider[] = [
            {
                enabled: false,
                icon: '/icons/ollama.svg',
                id: 3,
                name: 'Ollama',
                requiresApiKey: false,
                supportsEmbeddings: true,
            },
        ];

        renderWithProviders(<AiProviderList aiProviders={ollamaProviders} environment={1} />);

        fireEvent.click(screen.getByText('Ollama'));

        expect(await screen.findByText('Base URL:')).toBeInTheDocument();
        expect(screen.getByText('http://localhost:11434')).toBeInTheDocument();
    });

    it('shows the configured Base URL for Ollama', async () => {
        const ollamaProviders: AiProvider[] = [
            {
                enabled: true,
                icon: '/icons/ollama.svg',
                id: 3,
                name: 'Ollama',
                requiresApiKey: false,
                supportsEmbeddings: true,
                url: 'http://remote-host:11434',
            },
        ];

        renderWithProviders(<AiProviderList aiProviders={ollamaProviders} environment={1} />);

        fireEvent.click(screen.getByText('Ollama'));

        expect(await screen.findByText('Base URL:')).toBeInTheDocument();
        expect(screen.getByText('http://remote-host:11434')).toBeInTheDocument();
    });

    it('shows the API Key row for Ollama next to its Base URL', async () => {
        const ollamaProviders: AiProvider[] = [
            {
                apiKey: '****abcd',
                enabled: true,
                icon: '/icons/ollama.svg',
                id: 3,
                name: 'Ollama',
                requiresApiKey: false,
                supportsEmbeddings: true,
            },
        ];

        renderWithProviders(<AiProviderList aiProviders={ollamaProviders} environment={1} />);

        fireEvent.click(screen.getByText('Ollama'));

        expect(await screen.findByText('Base URL:')).toBeInTheDocument();
        expect(screen.getByText('API Key:')).toBeInTheDocument();
        expect(screen.getByText('****abcd')).toBeInTheDocument();
    });

    it('marks the Ollama API Key as not set when none is saved', async () => {
        const ollamaProviders: AiProvider[] = [
            {
                enabled: true,
                icon: '/icons/ollama.svg',
                id: 3,
                name: 'Ollama',
                requiresApiKey: false,
                supportsEmbeddings: true,
            },
        ];

        renderWithProviders(<AiProviderList aiProviders={ollamaProviders} environment={1} />);

        fireEvent.click(screen.getByText('Ollama'));

        expect(await screen.findByText('API Key:')).toBeInTheDocument();
        expect(screen.getByText('Not set')).toBeInTheDocument();
    });

    it('shows the Endpoint row next to the API Key for a provider that requires an endpoint', async () => {
        const azureProviders: AiProvider[] = [
            {
                apiKey: '****wxyz',
                enabled: true,
                icon: '/icons/azure.svg',
                id: 4,
                name: 'Azure Open AI',
                requiresEndpoint: true,
                supportsEmbeddings: true,
                url: 'https://resource.openai.azure.com',
            },
        ];

        renderWithProviders(<AiProviderList aiProviders={azureProviders} environment={1} />);

        fireEvent.click(screen.getByText('Azure Open AI'));

        expect(await screen.findByText('API Key:')).toBeInTheDocument();
        expect(screen.getByText('Endpoint:')).toBeInTheDocument();
        expect(screen.getByText('https://resource.openai.azure.com')).toBeInTheDocument();
    });

    it('does not render the Embeddings badge when no provider supports embeddings', () => {
        const noEmbeddingProviders: AiProvider[] = [
            {
                apiKey: 'sk-anthropic',
                enabled: false,
                icon: '/icons/anthropic.svg',
                id: 2,
                name: 'Anthropic',
                supportsEmbeddings: false,
            },
        ];

        renderWithProviders(<AiProviderList aiProviders={noEmbeddingProviders} environment={1} />);

        expect(screen.queryByText('Embeddings')).not.toBeInTheDocument();
    });

    it('keeps other providers collapsed when a provider switch is toggled', async () => {
        renderWithProviders(<AiProviderList aiProviders={providers} environment={1} />);

        fireEvent.click(screen.getByText('Open AI'));

        expect(await screen.findByText('sk-openai')).toBeInTheDocument();

        fireEvent.click(screen.getByText('Open AI'));

        expect(screen.queryByText('sk-openai')).not.toBeInTheDocument();

        fireEvent.click(screen.getAllByRole('switch')[1]);

        expect(screen.queryByText('sk-openai')).not.toBeInTheDocument();
    });
});

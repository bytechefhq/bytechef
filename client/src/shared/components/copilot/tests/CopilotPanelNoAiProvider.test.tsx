import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {CopilotPanelContent} from '@/shared/components/copilot/CopilotPanelImpl';
import {AUTHORITIES} from '@/shared/constants';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const {catalogQueryRef, navigateMock} = vi.hoisted(() => ({
    catalogQueryRef: {current: {data: undefined} as {data: {aiProviderCatalog: unknown[]} | undefined}},
    navigateMock: vi.fn(),
}));

vi.mock('react-router-dom', async (importOriginal) => {
    const actual = await importOriginal<typeof import('react-router-dom')>();

    return {...actual, useNavigate: () => navigateMock};
});

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useAiDefaultModelQuery: () => ({data: {aiDefaultModel: null}, isPending: false}),
    useAiProviderCatalogQuery: () => catalogQueryRef.current,
}));

vi.mock('@/shared/components/ai/model-picker/ModelPicker', () => ({
    default: () => null,
}));

vi.mock('@/shared/components/copilot/runtime-providers/CopilotRuntimeProvider', () => ({
    CopilotRuntimeProvider: ({children}: {children: ReactNode}) => <>{children}</>,
}));

vi.mock('@/components/assistant-ui/thread', () => ({
    Thread: () => <div data-testid="copilot-composer" />,
}));

const providerCatalog = (enabled: boolean) => ({
    aiProviderCatalog: [
        {
            componentName: 'openAi',
            enabled,
            icon: null,
            key: 'ai.provider.openAi',
            models: [{label: 'GPT-4o', name: 'gpt-4o'}],
            name: 'OpenAI',
            supportsModelById: false,
        },
    ],
});

const signIn = (authorities: string[]) =>
    authenticationStore.setState({account: {activated: true, authorities, login: 'user'}, authenticated: true});

const renderPanel = () =>
    render(
        <MemoryRouter>
            <TooltipProvider>
                <CopilotPanelContent />
            </TooltipProvider>
        </MemoryRouter>
    );

describe('CopilotPanelContent AI provider state', () => {
    beforeEach(() => {
        authenticationStore.getState().reset();
        navigateMock.mockReset();

        catalogQueryRef.current = {data: providerCatalog(false)};
    });

    it('sends an admin to the AI provider settings when no provider is set up', async () => {
        signIn([AUTHORITIES.ADMIN]);

        const user = userEvent.setup();

        renderPanel();

        expect(screen.getByText('No AI provider set up')).toBeInTheDocument();
        expect(screen.queryByTestId('copilot-composer')).toBeNull();
        expect(screen.queryByText('Ask an administrator to set up an AI provider.')).toBeNull();

        await user.click(screen.getByRole('button', {name: 'Open AI Providers'}));

        expect(navigateMock).toHaveBeenCalledWith('/settings/ai-providers');
    });

    it('tells a user who is not an admin to ask an administrator when no provider is set up', () => {
        signIn([AUTHORITIES.USER]);

        renderPanel();

        expect(screen.getByText('No AI provider set up')).toBeInTheDocument();
        expect(screen.getByText('Ask an administrator to set up an AI provider.')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Open AI Providers'})).toBeNull();
        expect(screen.queryByTestId('copilot-composer')).toBeNull();
    });

    it('shows the composer when a provider is set up', () => {
        signIn([AUTHORITIES.USER]);

        catalogQueryRef.current = {data: providerCatalog(true)};

        renderPanel();

        expect(screen.getByTestId('copilot-composer')).toBeInTheDocument();
        expect(screen.queryByText('No AI provider set up')).toBeNull();
    });

    it('shows the composer while the catalog is loading', () => {
        catalogQueryRef.current = {data: undefined};

        renderPanel();

        expect(screen.getByTestId('copilot-composer')).toBeInTheDocument();
    });
});

import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import CopilotComposer from '@/shared/components/copilot/CopilotComposer';
import {CopilotPanelContent} from '@/shared/components/copilot/CopilotPanelImpl';
import {MODE, Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {render, resetAll, screen} from '@/shared/util/test-utils';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {afterEach, describe, expect, it, vi} from 'vitest';

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useAiDefaultModelQuery: () => ({
        data: {aiDefaultModel: {model: 'claude-sonnet', provider: 'ai.provider.anthropic'}},
        isPending: false,
    }),
    useAiProviderCatalogQuery: () => ({data: undefined}),
}));

vi.mock('@/shared/components/copilot/runtime-providers/CopilotRuntimeProvider', () => ({
    CopilotRuntimeProvider: ({children}: {children: ReactNode}) => <>{children}</>,
}));

vi.mock('@/components/assistant-ui/thread', () => ({
    Thread: ({transparent}: {transparent?: boolean}) => (
        <div data-testid="thread" data-transparent={String(!!transparent)} />
    ),
}));

const COMPOSER_CONTEXT = {mode: MODE.BUILD, parameters: {}, source: Source.SKILLS};

const wrapper = ({children}: {children: ReactNode}) => (
    <MemoryRouter>
        <TooltipProvider>{children}</TooltipProvider>
    </MemoryRouter>
);

const panel = () => screen.getByTestId('thread').parentElement?.parentElement;

describe('CopilotComposer', () => {
    afterEach(() => {
        resetAll();
    });

    it('blends into the page without a border or a tinted background', async () => {
        render(
            <CopilotComposer
                composerPlaceholder="Describe it..."
                context={COMPOSER_CONTEXT}
                onClose={vi.fn()}
                suggestions={[]}
            />,
            {wrapper}
        );

        expect(await screen.findByTestId('thread', undefined, {timeout: 5000})).toHaveAttribute(
            'data-transparent',
            'true'
        );
        expect(panel()).toHaveClass('bg-background');
        expect(panel()).not.toHaveClass('border');
        expect(panel()).not.toHaveClass('bg-surface-main');
    });

    it('leaves the Copilot side panel tinted', () => {
        render(<CopilotPanelContent />, {wrapper});

        expect(screen.getByTestId('thread')).toHaveAttribute('data-transparent', 'false');
        expect(panel()).toHaveClass('bg-surface-main');
    });
});

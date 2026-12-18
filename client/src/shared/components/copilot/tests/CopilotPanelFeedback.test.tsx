import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {CopilotPanelContent} from '@/shared/components/copilot/CopilotPanelImpl';
import {MODE, Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import {render, screen} from '@testing-library/react';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useAiDefaultModelQuery: () => ({data: {aiDefaultModel: null}, isPending: false}),
    useAiProviderCatalogQuery: () => ({data: undefined}),
}));

vi.mock('@/shared/components/ai/model-picker/ModelPicker', () => ({default: () => null}));

vi.mock('@/shared/components/copilot/runtime-providers/CopilotRuntimeProvider', () => ({
    CopilotRuntimeProvider: ({children}: {children: ReactNode}) => <>{children}</>,
}));

vi.mock('@/shared/components/ai-chat/messages/AiChatFeedbackButtons', () => ({
    default: ({reportable = true}: {reportable?: boolean}) => (
        <div data-reportable={reportable} data-testid="feedback-buttons" />
    ),
}));

vi.mock('@/components/assistant-ui/thread', () => ({
    Thread: ({assistantMessageActions}: {assistantMessageActions?: ReactNode}) => (
        <div data-testid="thread">{assistantMessageActions}</div>
    ),
}));

const renderPanel = (source: Source, mode?: MODE) => {
    useCopilotStore.setState({context: {mode, parameters: {}, source} as never});

    render(
        <MemoryRouter>
            <TooltipProvider>
                <CopilotPanelContent />
            </TooltipProvider>
        </MemoryRouter>
    );
};

describe('CopilotPanel feedback', () => {
    beforeEach(() => {
        useCopilotStore.setState({messages: []});
    });

    it('offers the rating buttons in the workflow editor', () => {
        renderPanel(Source.WORKFLOW_EDITOR);

        expect(screen.getByTestId('feedback-buttons')).toBeInTheDocument();
    });

    it.each([
        [Source.JSON_SCHEMA_BUILDER, MODE.ASK, 'false'],
        [Source.JSON_SCHEMA_BUILDER, MODE.BUILD, 'true'],
        [Source.SAMPLE_OUTPUT, MODE.ASK, 'false'],
        [Source.SAMPLE_OUTPUT, MODE.BUILD, 'true'],
        [Source.WORKFLOW_EDITOR, MODE.ASK, 'true'],
    ])('rates %s answers in %s mode and offers a problem report: %s', (source, mode, reportable) => {
        renderPanel(source, mode);

        expect(screen.getByTestId('feedback-buttons')).toHaveAttribute('data-reportable', reportable);
    });

    it('offers no rating buttons to connected users', () => {
        renderPanel(Source.WORKFLOW_BUILDER_EMBEDDED);

        expect(screen.getByTestId('thread')).toBeInTheDocument();
        expect(screen.queryByTestId('feedback-buttons')).not.toBeInTheDocument();
    });
});

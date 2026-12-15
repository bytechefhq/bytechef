import {MODE, Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {type FeedbackAdapter, type ThreadMessage, useExternalStoreRuntime} from '@assistant-ui/react';
import {render} from '@testing-library/react';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import {CopilotRuntimeProvider} from '../CopilotRuntimeProvider';

const captureCopilotMessageFeedbackMock = vi.hoisted(() => vi.fn());

vi.mock('@assistant-ui/react', () => ({
    AssistantRuntimeProvider: ({children}: {children: ReactNode}) => <div>{children}</div>,
    AuiConfig: vi.fn(),
    Suggestions: vi.fn(),
    useExternalStoreRuntime: vi.fn(() => ({})),
}));

vi.mock('@/shared/hooks/useAnalytics', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/hooks/useAnalytics')>()),
    useAnalytics: () => ({captureCopilotMessageFeedback: captureCopilotMessageFeedbackMock}),
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useAiProviderCatalogQuery: vi.fn(() => ({data: undefined})),
}));

const MESSAGE = {
    content: [{text: 'secret customer data', type: 'text'}],
    id: 'assistant-1',
} as unknown as ThreadMessage;

const feedbackAdapter = () =>
    (
        vi.mocked(useExternalStoreRuntime).mock.lastCall![0] as unknown as {
            adapters?: {feedback?: FeedbackAdapter};
        }
    ).adapters?.feedback;

const renderProvider = (source: Source) => {
    useCopilotStore.setState({
        context: {mode: MODE.BUILD, parameters: {}, source},
        conversationId: 'conversation-1',
        messages: [],
    });

    render(<CopilotRuntimeProvider>child</CopilotRuntimeProvider>);
};

const setAnalyticsEnabled = (enabled: boolean) =>
    applicationInfoStore.setState({
        analytics: {
            enabled,
            postHog: enabled
                ? {apiKey: 'test-key', host: 'https://posthog.test'}
                : {apiKey: undefined, host: undefined},
        },
    });

describe('CopilotRuntimeProvider message feedback', () => {
    beforeEach(() => {
        captureCopilotMessageFeedbackMock.mockReset();

        setAnalyticsEnabled(true);
    });

    it('sends a rating to analytics with the Copilot and message ids, never the message text', () => {
        renderProvider(Source.WORKFLOW_EDITOR);

        feedbackAdapter()!.submit({message: MESSAGE, type: 'negative'});

        expect(captureCopilotMessageFeedbackMock.mock.calls).toEqual([
            [Source.WORKFLOW_EDITOR, 'assistant-1', 'negative'],
        ]);
    });

    it('sends no rating to analytics when analytics is off', () => {
        setAnalyticsEnabled(false);

        renderProvider(Source.WORKFLOW_EDITOR);

        feedbackAdapter()!.submit({message: MESSAGE, type: 'negative'});

        expect(captureCopilotMessageFeedbackMock).not.toHaveBeenCalled();
    });

    it('takes no ratings from connected users', () => {
        renderProvider(Source.WORKFLOW_BUILDER_EMBEDDED);

        expect(feedbackAdapter()).toBeUndefined();
    });
});

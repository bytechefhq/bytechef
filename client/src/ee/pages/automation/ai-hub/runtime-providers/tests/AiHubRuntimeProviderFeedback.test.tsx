import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {aiHubRunStateStore} from '@/ee/pages/automation/ai-hub/runtime-providers/stores/useAiHubRunStateStore';
import {MODE, aiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {type FeedbackAdapter, type ThreadMessage, useExternalStoreRuntime} from '@assistant-ui/react';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {render, waitFor} from '@testing-library/react';
import posthog from 'posthog-js';
import {ReactNode} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {AiHubRuntimeProvider} from '../AiHubRuntimeProvider';

vi.mock('@assistant-ui/react', () => ({
    AssistantRuntimeProvider: ({children}: {children: ReactNode}) => <div>{children}</div>,
    useExternalStoreRuntime: vi.fn(() => ({thread: {composer: {setText: vi.fn()}}})),
}));

vi.mock('sonner', () => ({
    toast: {error: vi.fn(), info: vi.fn()},
}));

const feedbackAdapter = () =>
    (
        vi.mocked(useExternalStoreRuntime).mock.lastCall![0] as unknown as {
            adapters?: {feedback?: FeedbackAdapter};
        }
    ).adapters?.feedback;

const setAnalyticsEnabled = (enabled: boolean) =>
    applicationInfoStore.setState({
        analytics: {
            enabled,
            postHog: enabled
                ? {apiKey: 'test-key', host: 'https://posthog.test'}
                : {apiKey: undefined, host: undefined},
        },
    });

const renderProvider = () =>
    render(
        <QueryClientProvider client={new QueryClient()}>
            <AiHubRuntimeProvider>{null}</AiHubRuntimeProvider>
        </QueryClientProvider>
    );

describe('AiHubRuntimeProvider message feedback', () => {
    beforeEach(() => {
        useWorkspaceStore.setState({currentWorkspaceId: 1});

        aiHubRunStateStore.getState().reset();
        aiHubChatsStore.getState().reset();
        aiHubStore.setState({chatId: 'thread-1', messages: [], mode: MODE.BUILD});
    });

    afterEach(() => {
        vi.clearAllMocks();
    });

    it('sends a rating to analytics with the thread and message ids, never the message text', async () => {
        setAnalyticsEnabled(true);

        renderProvider();

        feedbackAdapter()!.submit({
            message: {
                content: [{text: 'secret customer data', type: 'text'}],
                id: 'assistant-1',
            } as unknown as ThreadMessage,
            type: 'positive',
        });

        await waitFor(() =>
            expect(posthog.capture).toHaveBeenCalledWith('ai_hub_message_feedback', {
                messageId: 'assistant-1',
                rating: 'positive',
                threadId: 'thread-1',
            })
        );
    });

    it('sends no rating to analytics when analytics is off', async () => {
        setAnalyticsEnabled(false);

        renderProvider();

        feedbackAdapter()!.submit({
            message: {content: [], id: 'assistant-1'} as unknown as ThreadMessage,
            type: 'negative',
        });

        await import('posthog-js');
        await Promise.resolve();
        await new Promise((resolve) => setTimeout(resolve));

        expect(posthog.capture).not.toHaveBeenCalled();
    });
});

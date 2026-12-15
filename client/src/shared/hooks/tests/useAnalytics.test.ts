import {AnalyticsI, isAnalyticsEnabled, useAnalytics} from '@/shared/hooks/useAnalytics';
import {renderHook, waitFor} from '@testing-library/react';
import posthog from 'posthog-js';
import {beforeEach, describe, expect, it, vi} from 'vitest';

describe('useAnalytics', () => {
    beforeEach(() => {
        vi.mocked(posthog.capture).mockClear();
    });

    it.each<[keyof AnalyticsI, string, Record<string, unknown>]>([
        ['captureProjectCreatedFromTemplate', 'project_created', {template: true}],
        ['captureProjectImported', 'project_created', {imported: true}],
        ['captureProjectWorkflowCreatedFromTemplate', 'project_workflow_created', {template: true}],
    ])('%s captures %s with %o', async (methodName, eventName, properties) => {
        const {result} = renderHook(() => useAnalytics());

        (result.current[methodName] as () => void)();

        await waitFor(() => expect(posthog.capture).toHaveBeenCalledWith(eventName, properties));
    });

    it('captures AI Hub message feedback with ids and the rating only', async () => {
        const {result} = renderHook(() => useAnalytics());

        result.current.captureAiHubMessageFeedback('thread-1', 'assistant-1', 'negative');

        await waitFor(() =>
            expect(posthog.capture).toHaveBeenCalledWith('ai_hub_message_feedback', {
                messageId: 'assistant-1',
                rating: 'negative',
                threadId: 'thread-1',
            })
        );
    });

    it('captures Copilot message feedback with ids and the rating only', async () => {
        const {result} = renderHook(() => useAnalytics());

        result.current.captureCopilotMessageFeedback('workflow_editor_build', 'assistant-1', 'positive');

        await waitFor(() =>
            expect(posthog.capture).toHaveBeenCalledWith('copilot_message_feedback', {
                messageId: 'assistant-1',
                rating: 'positive',
                source: 'workflow_editor_build',
            })
        );
    });

    it.each([
        [true, 'key', 'https://posthog.test', true],
        [false, 'key', 'https://posthog.test', false],
        [true, undefined, 'https://posthog.test', false],
        [true, 'key', undefined, false],
    ])('isAnalyticsEnabled(enabled=%s, apiKey=%s, host=%s) is %s', (enabled, apiKey, host, expected) => {
        expect(isAnalyticsEnabled({enabled, postHog: {apiKey, host}})).toBe(expected);
    });
});

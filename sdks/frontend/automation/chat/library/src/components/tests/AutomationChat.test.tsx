import {render, screen} from '@testing-library/react';
import {ReactNode} from 'react';
import {describe, expect, it, vi} from 'vitest';

import {AutomationChat} from '@/components/AutomationChat';
import type {AutomationChatConfig} from '@/types';

vi.mock('@/components/AutomationChatProvider', async () => {
    const {AutomationChatContext} = await import('@/hooks/useAutomationChatConfig');

    return {
        AutomationChatProvider: ({children, config}: {children: ReactNode; config: AutomationChatConfig}) => (
            <AutomationChatContext.Provider
                value={{
                    byteChefOrigin: '',
                    chatMode: config.chatMode ?? false,
                    description: '',
                    suggestions: undefined,
                    title: '',
                    voiceEnabled: false,
                    voiceMode: config.voiceMode ?? false,
                    webhookUrl: config.webhookUrl,
                }}
            >
                {children}
            </AutomationChatContext.Provider>
        ),
    };
});

vi.mock('@/components/assistant-ui/thread', () => ({
    Thread: () => <div data-testid="thread" />,
}));

vi.mock('@/lib/VoiceModeLayout', () => ({
    VoiceModeLayout: () => <div data-testid="voice-mode-layout" />,
}));

describe('AutomationChat', () => {
    it('lets the thread shrink to the container so that long conversations scroll inside it', () => {
        render(<AutomationChat config={{webhookUrl: 'https://bytechef.example.com/webhooks/123/sse'}} />);

        const threadWrapper = screen.getByTestId('thread').parentElement!;

        expect(threadWrapper.classList.contains('flex-1')).toBe(true);
        expect(threadWrapper.classList.contains('min-h-0')).toBe(true);
    });

    it('shows the voice layout instead of the thread in voice mode', () => {
        render(<AutomationChat config={{voiceMode: true, webhookUrl: 'https://bytechef.example.com/webhooks/123'}} />);

        expect(screen.getByTestId('voice-mode-layout')).toBeTruthy();
        expect(screen.queryByTestId('thread')).toBeNull();
    });
});

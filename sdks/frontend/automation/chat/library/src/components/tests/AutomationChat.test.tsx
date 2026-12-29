import {render, screen} from '@testing-library/react';
import {ReactNode} from 'react';
import {describe, expect, it, vi} from 'vitest';

import {AutomationChat} from '@/components/AutomationChat';

vi.mock('@/components/AutomationChatProvider', () => ({
    AutomationChatProvider: ({children}: {children: ReactNode}) => <>{children}</>,
}));

vi.mock('@/components/assistant-ui/thread', () => ({
    Thread: () => <div data-testid="thread" />,
}));

describe('AutomationChat', () => {
    it('lets the thread shrink to the container so that long conversations scroll inside it', () => {
        render(<AutomationChat config={{webhookUrl: 'https://bytechef.example.com/webhooks/123/sse'}} />);

        const threadWrapper = screen.getByTestId('thread').parentElement!;

        expect(threadWrapper.classList.contains('flex-1')).toBe(true);
        expect(threadWrapper.classList.contains('min-h-0')).toBe(true);
    });
});

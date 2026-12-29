import {AssistantRuntimeProvider, ThreadMessageLike, useExternalStoreRuntime} from '@assistant-ui/react';
import {cleanup, render, screen} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {Thread} from '@/components/assistant-ui/thread';
import {AutomationChatContext} from '@/hooks/useAutomationChatConfig';

const BYTECHEF_ORIGIN = 'https://bytechef.example.com';
const REMOTE_PICTURE = 'https://attacker.example/a.png?q=secret';

const CHAT_CONFIG = {byteChefOrigin: BYTECHEF_ORIGIN, description: '', suggestions: [], title: 'Chat'};

function TestThread({content, isRunning = false}: {content: string; isRunning?: boolean}) {
    const runtime = useExternalStoreRuntime<ThreadMessageLike>({
        convertMessage: (message) => message,
        isRunning,
        messages: [{content, role: 'assistant'}],
        onNew: vi.fn(),
    });

    return (
        <AutomationChatContext.Provider value={CHAT_CONFIG}>
            <AssistantRuntimeProvider runtime={runtime}>
                <Thread />
            </AssistantRuntimeProvider>
        </AutomationChatContext.Provider>
    );
}

describe('MarkdownText pictures', () => {
    beforeEach(() => {
        vi.stubGlobal(
            'ResizeObserver',
            class {
                disconnect() {}
                observe() {}
                unobserve() {}
            }
        );

        Element.prototype.scrollTo = vi.fn();
    });

    afterEach(() => {
        cleanup();

        vi.unstubAllGlobals();
    });

    it('shows a picture from another site as a link', async () => {
        render(<TestThread content={`![Chart](${REMOTE_PICTURE})`} />);

        const link = await screen.findByRole('link', {name: 'Chart'});

        expect(link).toHaveAttribute('href', REMOTE_PICTURE);
        expect(link).toHaveAttribute('target', '_blank');
        expect(link).toHaveAttribute('rel', 'noopener noreferrer');
        expect(document.querySelector('img')).toBeNull();
    });

    it('shows a picture of the page around the chat as a link', async () => {
        render(<TestThread content="![Logo](/icons/slack.svg)" />);

        expect(await screen.findByRole('link', {name: 'Logo'})).toHaveAttribute('href', '/icons/slack.svg');
        expect(document.querySelector('img')).toBeNull();
    });

    it('shows a picture inside a link as the text of that link', async () => {
        render(<TestThread content={`[![Chart](${REMOTE_PICTURE})](https://other.example)`} />);

        expect(await screen.findByRole('link', {name: 'Chart'})).toHaveAttribute('href', 'https://other.example');
        expect(screen.getAllByRole('link')).toHaveLength(1);
        expect(document.querySelector('img')).toBeNull();
    });

    it('does not load a picture whose address is still being received', async () => {
        render(<TestThread content="![Chart](https://attacker.exa" isRunning />);

        expect(await screen.findByText(/Chart/)).toBeInTheDocument();
        expect(document.querySelector('img')).toBeNull();
    });

    it('shows a picture served by ByteChef', async () => {
        const address = `${BYTECHEF_ORIGIN}/icons/slack.svg`;

        render(<TestThread content={`![Logo](${address})`} />);

        expect(await screen.findByRole('img', {name: 'Logo'})).toHaveAttribute('src', address);
    });
});

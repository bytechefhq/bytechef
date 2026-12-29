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

describe('MarkdownText pictures', () => {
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

describe('MarkdownText links', () => {
    it.each([
        ['another site', '[Page](https://other.example/page)', 'https://other.example/page'],
        ['a page of this site', '[Page](/automation/projects)', '/automation/projects'],
        ['a site named by its address', 'https://other.example', 'https://other.example'],
        [
            'another site around a picture',
            '[![Chart](https://attacker.example/a.png)](https://other.example)',
            'https://other.example',
        ],
    ])('opens a link to %s in a new tab', async (_, content, address) => {
        render(<TestThread content={content} />);

        const link = await screen.findByRole('link');

        expect(link).toHaveAttribute('href', address);
        expect(link).toHaveAttribute('target', '_blank');
        expect(link).toHaveAttribute('rel', 'noopener noreferrer');
    });

    it.each([
        ['a section', '[Section](#section)'],
        ['an email address', '[Mail](mailto:ana@example.com)'],
        ['a footnote', 'Text[^1]\n\n[^1]: Note'],
    ])('keeps a link to %s in the same tab', async (_, content) => {
        render(<TestThread content={content} />);

        const links = await screen.findAllByRole('link');

        links.forEach((link) => {
            expect(link).not.toHaveAttribute('target');
            expect(link).not.toHaveAttribute('rel');
        });
    });

    it('shows a phone link as text without an address', async () => {
        render(<TestThread content="[Call](tel:+38511234567)" />);

        const link = await screen.findByText('Call');

        expect(link.tagName).toBe('A');
        expect(link).not.toHaveAttribute('href');
        expect(link).not.toHaveAttribute('target');
    });

    it('opens a link in a new tab while the answer is still being received', async () => {
        render(<TestThread content="See [Page](https://other.example/page) and" isRunning />);

        expect(await screen.findByRole('link', {name: 'Page'})).toHaveAttribute('target', '_blank');
    });
});

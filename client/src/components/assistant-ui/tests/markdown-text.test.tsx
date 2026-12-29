import {Thread} from '@/components/assistant-ui/thread';
import {render, screen, windowResizeObserver} from '@/shared/util/test-utils';
import {AssistantRuntimeProvider, ThreadMessageLike, useExternalStoreRuntime} from '@assistant-ui/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

const TestThread = ({content, isRunning = false}: {content: ThreadMessageLike['content']; isRunning?: boolean}) => {
    const runtime = useExternalStoreRuntime<ThreadMessageLike>({
        convertMessage: (message) => message,
        isRunning,
        messages: [{content, role: 'assistant'}],
        onNew: vi.fn(),
    });

    return (
        <AssistantRuntimeProvider runtime={runtime}>
            <Thread />
        </AssistantRuntimeProvider>
    );
};

const REMOTE_PICTURE = 'https://attacker.example/a.png';

beforeEach(() => {
    windowResizeObserver();

    vi.stubGlobal('location', {...window.location, origin: new URL(document.baseURI).origin});
});

afterEach(() => {
    vi.unstubAllGlobals();
});

describe('MarkdownText pictures', () => {
    it('should show a picture from another site as a link', async () => {
        render(<TestThread content="![Chart](https://attacker.example/a.png?q=secret)" />);

        const link = await screen.findByRole('link', {name: 'Chart'});

        expect(link).toHaveAttribute('href', 'https://attacker.example/a.png?q=secret');
        expect(link).toHaveAttribute('target', '_blank');
        expect(link).toHaveAttribute('rel', 'noopener noreferrer');
        expect(screen.queryByRole('img')).not.toBeInTheDocument();
    });

    it('should name the link by the address when the picture has no description', async () => {
        render(<TestThread content={`![](${REMOTE_PICTURE})`} />);

        expect(await screen.findByRole('link', {name: REMOTE_PICTURE})).toHaveAttribute('href', REMOTE_PICTURE);
        expect(document.querySelector('img')).toBeNull();
    });

    it('should show a reference-style picture from another site as a link', async () => {
        render(<TestThread content={`![Chart][1]\n\n[1]: ${REMOTE_PICTURE}`} />);

        expect(await screen.findByRole('link', {name: 'Chart'})).toHaveAttribute('href', REMOTE_PICTURE);
        expect(document.querySelector('img')).toBeNull();
    });

    it('should show a titled picture from another site as a link', async () => {
        render(<TestThread content={`![Chart](${REMOTE_PICTURE} "Sales")`} />);

        expect(await screen.findByRole('link', {name: 'Chart'})).toHaveAttribute('href', REMOTE_PICTURE);
        expect(document.querySelector('img')).toBeNull();
    });

    it('should show a picture served by ByteChef', async () => {
        render(<TestThread content="![Logo](/icons/slack.svg)" />);

        expect(await screen.findByRole('img', {name: 'Logo'})).toHaveAttribute('src', '/icons/slack.svg');
    });

    it('should keep the title of a picture served by ByteChef', async () => {
        render(<TestThread content={'![Logo](/icons/slack.svg "Sales")'} />);

        expect(await screen.findByRole('img', {name: 'Logo'})).toHaveAttribute('title', 'Sales');
    });

    it.each([
        ['inline', `[![Chart](${REMOTE_PICTURE})](https://other.example)`],
        ['reference-style', `[![Chart][1]](https://other.example)\n\n[1]: ${REMOTE_PICTURE}`],
    ])('should show an %s picture inside a link as the text of that link', async (_, content) => {
        render(<TestThread content={content} />);

        expect(await screen.findByRole('link', {name: 'Chart'})).toHaveAttribute('href', 'https://other.example');
        expect(screen.getAllByRole('link')).toHaveLength(1);
        expect(document.querySelector('img')).toBeNull();
    });

    it('should not load a picture whose address is still being received', async () => {
        render(<TestThread content="![Chart](https://attacker.exa" isRunning />);

        expect(await screen.findByText(/Chart/)).toBeInTheDocument();
        expect(document.querySelector('img')).toBeNull();
    });

    it('should show the description of a picture without a usable address', async () => {
        render(<TestThread content="![Dot](data:image/png;base64,AAAA)" />);

        expect(await screen.findByText('Dot')).toBeInTheDocument();
        expect(document.querySelector('img')).toBeNull();
        expect(screen.queryByRole('link')).not.toBeInTheDocument();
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
    ])('should open a link to %s in a new tab', async (_, content, address) => {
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
    ])('should keep a link to %s in the same tab', async (_, content) => {
        render(<TestThread content={content} />);

        const links = await screen.findAllByRole('link');

        links.forEach((link) => {
            expect(link).not.toHaveAttribute('target');
            expect(link).not.toHaveAttribute('rel');
        });
    });

    it('should show a phone link as text without an address', async () => {
        render(<TestThread content="[Call](tel:+38511234567)" />);

        const link = await screen.findByText('Call');

        expect(link.tagName).toBe('A');
        expect(link).not.toHaveAttribute('href');
        expect(link).not.toHaveAttribute('target');
    });

    it('should open a link in a new tab while the answer is still being received', async () => {
        render(<TestThread content="See [Page](https://other.example/page) and" isRunning />);

        expect(await screen.findByRole('link', {name: 'Page'})).toHaveAttribute('target', '_blank');
    });
});

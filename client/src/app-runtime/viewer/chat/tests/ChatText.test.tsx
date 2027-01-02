import {windowResizeObserver} from '@/shared/util/test-utils';
import {fireEvent, render, screen} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import {ChatThread} from '../ChatThread';
import {ChatLinkContext} from '../chatLinkContext';
import {EarlyInputGuardContext} from '../earlyInputGuardContext';
import {OPEN_GUARD} from './openGuard';

const PUBLIC_URL = 'https://bytechef.example.com';

describe('ChatText', () => {
    let onOpenLink: ReturnType<typeof vi.fn<(address: URL) => void>>;

    const show = async (text: string) => {
        const {container} = render(
            <EarlyInputGuardContext.Provider value={OPEN_GUARD}>
                <ChatLinkContext.Provider value={{onOpenLink, publicUrl: PUBLIC_URL}}>
                    <ChatThread
                        instanceId="7"
                        isConnecting={false}
                        isWorking={false}
                        messages={[{endReason: null, id: 'm2', role: 'ASSISTANT', state: 'COMPLETED', text}]}
                    />
                </ChatLinkContext.Provider>
            </EarlyInputGuardContext.Provider>
        );

        await screen.findByText('Answer:');

        return container;
    };

    beforeEach(() => {
        windowResizeObserver();

        onOpenLink = vi.fn();
    });

    it('shows HTML as text', async () => {
        const container = await show('Hi <img src="https://example.com/a.png" onerror="alert(1)"> <b>you</b>');

        expect(container).toHaveTextContent('<img src="https://example.com/a.png" onerror="alert(1)">');
        expect(container.querySelector('img, b')).toBeNull();
    });

    it.each([
        'javascript:alert(1)',
        'data:text/html,hello',
        '/api/account',
        `${window.location.origin}/automation`,
        `${PUBLIC_URL}/automation`,
        'https://user:password@example.com',
    ])('does not link the address %s', async (address) => {
        const container = await show(`Open [this page](${address}) now`);

        expect(container).toHaveTextContent('Open this page now');
        expect(container.querySelector('a, button')).toBeNull();
    });

    it("opens a link through the viewer's question", async () => {
        const container = await show('Open [this page](https://example.com/a) now');

        expect(container.querySelector('a')).toBeNull();

        fireEvent.click(screen.getByRole('link', {name: 'this page'}));

        expect(onOpenLink).toHaveBeenCalledTimes(1);
        expect(onOpenLink.mock.calls[0][0].href).toBe('https://example.com/a');
    });

    it('turns a picture into a link', async () => {
        const container = await show(
            '![A desk](https://example.com/desk.png) ![](https://example.com/b.png) ![Old](x)'
        );

        expect(container.querySelector('img')).toBeNull();
        expect(screen.getByRole('link', {name: 'A desk'})).toBeInTheDocument();
        expect(screen.getByRole('link', {name: '[file]'})).toBeInTheDocument();
        expect(container).toHaveTextContent('Old');
        expect(screen.getAllByRole('link')).toHaveLength(2);
    });

    it('shows tables and code', async () => {
        const container = await show('| No | State |\n|---|---|\n| 1042 | late |\n\n```js\nconst a = 1;\n```');

        expect(screen.getByRole('columnheader', {name: 'State'})).toBeInTheDocument();
        expect(screen.getByRole('cell', {name: '1042'})).toBeInTheDocument();
        expect(container.querySelector('pre code')).toHaveTextContent('const a = 1;');
    });
});

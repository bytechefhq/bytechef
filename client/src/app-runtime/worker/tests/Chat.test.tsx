import {fireEvent, waitFor} from '@testing-library/dom';
import {afterEach, describe, expect, it, vi} from 'vitest';

import {startFrameRuntime} from '../../frame/tests/testFrameRuntime';
import {stopTestRuntime} from './testRuntime';

vi.mock('../../frame/personEvents', () => ({isPersonEvent: () => true}));

const startApp = async (content: string, code = '') => {
    const runtime = await startFrameRuntime(`
        import {useState} from 'react';
        import {Button, Chat, openChat, useChatAnswered} from '@bytechef/app';

        export default function App() {
            const [count, setCount] = useState(0);

            ${code}

            return (
                <main>
                    <Button onClick={() => setCount(count + 1)}>Next</Button>
                    <output>{count}</output>
                    <section>${content}</section>
                </main>
            );
        }
    `);

    return {
        ...runtime,
        getChatMessages: () =>
            runtime.messages.filter(({kind}) => (kind as string) === 'chat' || (kind as string) === 'chatClosed'),
        next: async (count: number) => {
            fireEvent.click(runtime.screen.getByRole('button', {name: 'Next'}));

            await waitFor(() => expect(runtime.root.querySelector('output')).toHaveTextContent(String(count)));
        },
    };
};

const settle = () => new Promise((resolve) => setTimeout(resolve));

describe('Chat', () => {
    afterEach(stopTestRuntime);

    it('asks for a panel on the left by default', async () => {
        const {getChatMessages, getErrors} = await startApp('<Chat agent="helper" />');

        await waitFor(() =>
            expect(getChatMessages()).toEqual([
                {agent: 'helper', kind: 'chat', side: 'left', suggestions: [], version: 1, width: 40},
            ])
        );
        expect(getErrors()).toEqual([]);
    });

    it('draws nothing', async () => {
        const {getChatMessages, root} = await startApp('<Chat agent="helper" />');

        await waitFor(() => expect(getChatMessages()).toHaveLength(1));

        expect(root.querySelector('section')).toBeEmptyDOMElement();
    });

    it('closes the chat when its page goes away', async () => {
        const {getChatMessages, next} = await startApp('{count === 0 && <Chat agent="helper" />}');

        await waitFor(() => expect(getChatMessages()).toHaveLength(1));

        await next(1);

        await waitFor(() => expect(getChatMessages().at(-1)).toEqual({kind: 'chatClosed', version: 1}));
        expect(getChatMessages()).toHaveLength(2);
    });

    it('changes from the chat of one page to that of the next without closing', async () => {
        const {getChatMessages, next} = await startApp(
            '{count === 0 ? <Chat agent="helper" key="a" /> : <Chat agent="seller" key="b" />}'
        );

        await waitFor(() => expect(getChatMessages()).toHaveLength(1));

        await next(1);

        await waitFor(() => expect(getChatMessages()).toHaveLength(2));
        expect(getChatMessages().at(-1)).toMatchObject({agent: 'seller', kind: 'chat'});
    });

    it('does not send again when only the array is new', async () => {
        const {getChatMessages, next} = await startApp(
            `<Chat agent="helper" suggestions={['Which orders are late?']} width={count < 2 ? 30 : 50} />`
        );

        await waitFor(() => expect(getChatMessages()).toHaveLength(1));

        await next(1);
        await settle();

        expect(getChatMessages()).toHaveLength(1);

        await next(2);

        await waitFor(() => expect(getChatMessages()).toHaveLength(2));
        expect(getChatMessages().at(-1)).toMatchObject({suggestions: ['Which orders are late?'], width: 50});
    });

    it.each([
        ['agent={undefined}', "Add 'agent', the key of one of the app's agents."],
        ['agent="Order helper"', `"Order helper" is not the key of an agent, such as 'order-helper'.`],
        ['agent="helper" side="top"', `The side of a chat is 'left', 'right' or 'full', not "top".`],
        ['agent="helper" width={80}', "'width' is a percentage from 25 to 75, not 80."],
        [
            `agent="helper" suggestions={['a', 'b', 'c', 'd', 'e']}`,
            "'suggestions' takes at most 4 texts of up to 200 characters on one line.",
        ],
        ['agent="helper" suggestions="a"', "'suggestions' takes at most 4 texts of up to 200 characters on one line."],
    ])('names the wrong value: %s', async (attributes, message) => {
        const {getChatMessages, getErrors} = await startApp(`<Chat ${attributes} />`);

        await waitFor(() => expect(getErrors()).toEqual([expect.objectContaining({message, where: 'render'})]));
        expect(getChatMessages()).toEqual([]);
    });

    it('shows the last of two chats, reports it and goes back to the first', async () => {
        const {getChatMessages, getErrors, next} = await startApp(
            '<Chat agent="helper" />{count === 0 && <Chat agent="seller" />}'
        );

        await waitFor(() => expect(getChatMessages()).toHaveLength(1));

        expect(getChatMessages()[0]).toMatchObject({agent: 'seller'});
        expect(getErrors()).toEqual([
            expect.objectContaining({message: 'An app can show one chat at a time. The last one is shown.'}),
        ]);

        await next(1);

        await waitFor(() => expect(getChatMessages().at(-1)).toMatchObject({agent: 'helper'}));
    });
});

describe('openChat', () => {
    const click = async ({screen}: Awaited<ReturnType<typeof startApp>>, name: string) =>
        void fireEvent.click(screen.getByRole('button', {name}));

    afterEach(stopTestRuntime);

    it('opens the chat with a draft, also one that the same click shows', async () => {
        const runtime = await startApp(
            `<Button onClick={() => { openChat({draft: 'What happened to 42?'}); setCount(1); }}>Ask</Button>
            {count > 0 && <Chat agent={count === 1 ? 'helper' : 'seller'} side="right" />}`
        );

        await click(runtime, 'Ask');

        await waitFor(() =>
            expect(runtime.getChatMessages()).toEqual([
                expect.objectContaining({
                    agent: 'helper',
                    opening: {count: 1, draft: 'What happened to 42?'},
                    side: 'right',
                }),
            ])
        );

        await runtime.next(2);

        await waitFor(() => expect(runtime.getChatMessages().at(-1)).toMatchObject({agent: 'seller'}));

        expect(runtime.getChatMessages().at(-1)).not.toHaveProperty('opening');
        expect(runtime.getErrors()).toEqual([]);
    });

    it('counts each opening', async () => {
        const runtime = await startApp('<Button onClick={() => openChat()}>Ask</Button><Chat agent="helper" />');

        await click(runtime, 'Ask');
        await waitFor(() => expect(runtime.getChatMessages().at(-1)).toMatchObject({opening: {count: 1}}));

        await click(runtime, 'Ask');
        await waitFor(() => expect(runtime.getChatMessages().at(-1)).toMatchObject({opening: {count: 2}}));
    });

    it('reports a missing chat and a draft that is too long', async () => {
        const runtime = await startApp(
            `<Button onClick={() => openChat()}>Ask</Button>
            <Button onClick={() => openChat({draft: 'x'.repeat(201)})}>Long</Button>`
        );

        await click(runtime, 'Ask');

        await waitFor(
            () =>
                expect(runtime.getErrors()).toEqual([
                    expect.objectContaining({
                        message: 'There is no chat to open. Show a Chat on this page first.',
                    }),
                ]),
            {timeout: 3000}
        );

        await click(runtime, 'Long');

        await waitFor(() =>
            expect(runtime.getErrors().at(-1)).toMatchObject({
                message: 'The draft of a chat is a text of up to 200 characters on one line.',
            })
        );
        expect(runtime.getChatMessages()).toEqual([]);
    });
});

describe('useChatAnswered', () => {
    const CODE = `
        const [answers, setAnswers] = useState('');

        useChatAnswered(() => setAnswers(answers + count));
    `;

    const answered = {kind: 'chatAnswered', version: 1};

    afterEach(stopTestRuntime);

    it('runs the newest function', async () => {
        const {next, receiveMessage, root} = await startApp('{answers}', CODE);

        await next(1);

        receiveMessage(answered);

        await waitFor(() => expect(root.querySelector('section')).toHaveTextContent(/^1$/));

        await next(2);

        receiveMessage(answered);

        await waitFor(() => expect(root.querySelector('section')).toHaveTextContent(/^12$/));
    });

    it('runs nothing after the page is gone', async () => {
        const {getErrors, next, receiveMessage, root} = await startFrameWithPage();

        receiveMessage(answered);

        await waitFor(() => expect(root.querySelector('section')).toHaveTextContent('x'));

        await next();

        receiveMessage(answered);

        await settle();

        expect(root.querySelector('section')).toHaveTextContent(/^x$/);
        expect(getErrors()).toEqual([]);
    });

    it('reports an error of one function and runs the others', async () => {
        const {getErrors, receiveMessage, root} = await startApp(
            '{answers}',
            `useChatAnswered(() => { throw new Error('No table'); }); ${CODE}`
        );

        receiveMessage(answered);

        await waitFor(() => expect(root.querySelector('section')).toHaveTextContent(/^0$/));
        expect(getErrors()).toEqual([expect.objectContaining({message: 'No table', where: 'event'})]);
    });

    async function startFrameWithPage() {
        const runtime = await startFrameRuntime(`
            import {useState} from 'react';
            import {Button, useChatAnswered} from '@bytechef/app';

            function Orders({onAnswered}) {
                useChatAnswered(onAnswered);

                return <p>Orders</p>;
            }

            export default function App() {
                const [answers, setAnswers] = useState('');
                const [isOpen, setIsOpen] = useState(true);

                return (
                    <main>
                        <Button onClick={() => setIsOpen(false)}>Close</Button>
                        {isOpen && <Orders onAnswered={() => setAnswers((current) => current + 'x')} />}
                        <section>{answers}</section>
                    </main>
                );
            }
        `);

        return {
            ...runtime,
            next: async () => {
                fireEvent.click(runtime.screen.getByRole('button', {name: 'Close'}));

                await waitFor(() => expect(runtime.screen.queryByText('Orders')).not.toBeInTheDocument());
            },
        };
    }
});

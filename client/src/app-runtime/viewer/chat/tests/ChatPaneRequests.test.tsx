import {windowResizeObserver} from '@/shared/util/test-utils';
import {act, fireEvent, render, screen, waitFor, within} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import ChatPane from '../ChatPane';
import {EarlyInputGuardContext} from '../earlyInputGuardContext';
import {APPROVAL, CONVERSATION_ID, QUESTION, RUNNING_ANSWER, createFakeChatServer, toProblem} from './fakeChatServer';
import {FakeEventSource} from './fakeEventSource';
import {OPEN_GUARD} from './openGuard';

import type {ChatMessageI, ChatRequestI} from '../../../shared/chat/chatTypes';

const QUESTIONS: ChatRequestI = {
    ...APPROVAL,
    description: null,
    kind: 'QUESTION',
    questions: [
        {
            header: 'Region',
            multiple: false,
            options: [
                {description: 'Europe', label: 'EU'},
                {description: null, label: 'US'},
            ],
            text: 'Which region?',
        },
        {
            header: null,
            multiple: true,
            options: [
                {description: null, label: 'Mail'},
                {description: null, label: 'Phone'},
            ],
            text: 'How?',
        },
    ],
    title: null,
};

const toAnswer = (...requests: ChatRequestI[]): ChatMessageI => ({
    ...RUNNING_ANSWER,
    requests,
    text: 'I looked it up.\n\n',
});

describe('ChatPane requests', () => {
    let server: ReturnType<typeof createFakeChatServer>;

    const open = async (...requests: ChatRequestI[]) => {
        server.openWith([QUESTION, toAnswer(...requests)]);

        render(
            <EarlyInputGuardContext.Provider value={OPEN_GUARD}>
                <ChatPane
                    agentKey="helper"
                    instanceId="7"
                    isPreview={false}
                    isShown
                    onAnswered={vi.fn()}
                    onClose={vi.fn()}
                    onOpenLink={vi.fn()}
                    onSessionEnded={vi.fn()}
                    suggestions={[]}
                />
            </EarlyInputGuardContext.Provider>
        );

        await screen.findByRole('textbox', {name: 'Message'});
        await screen.findByText('I looked it up.');
    };

    const getButton = (name: string) => screen.getByRole('button', {name});

    beforeEach(() => {
        windowResizeObserver();

        server = createFakeChatServer();

        FakeEventSource.instances = [];

        vi.stubGlobal('EventSource', FakeEventSource);
        vi.stubGlobal('fetch', server.fetchMock);
    });

    afterEach(() => vi.unstubAllGlobals());

    it('shows an approval as plain text, announces it and keeps the message box off', async () => {
        await open(APPROVAL);

        const card = screen.getByRole('group', {name: 'Approval'});

        expect(within(card).getByText('Refund the order?')).toBeInTheDocument();
        expect(within(card).getByText('Order 7 for <b>20 EUR</b>')).toBeInTheDocument();
        expect(screen.getByRole('status')).toHaveTextContent('The agent needs your answer.');
        expect(screen.getByRole('textbox', {name: 'Message'})).toHaveAttribute('readonly');
        expect(screen.queryByText('Working')).not.toBeInTheDocument();
        expect(getButton('Attach files')).toBeDisabled();
        expect(getButton('Stop answer')).toBeEnabled();
        expect(getButton('New chat')).toBeEnabled();
        expect(card).not.toHaveFocus();
    });

    it.each([
        ['Approve', true, 'APPROVED' as const, 'Approved: Refund the order?'],
        ['Reject', false, 'REJECTED' as const, 'Rejected: Refund the order?'],
    ])('sends the decision of %s and goes on', async (name, approved, state, text) => {
        await open(APPROVAL);

        server.answers.answer = () => Response.json(toAnswer({...APPROVAL, state}), {status: 202});

        fireEvent.click(getButton(name));

        const closedRequest = await screen.findByText(text);

        expect(server.getAnswers()).toEqual([
            {
                body: {approved},
                url: expect.stringContaining(`/conversations/${CONVERSATION_ID}/requests/r1/answer`),
            },
        ]);
        expect(closedRequest).toHaveFocus();
        expect(screen.getByText('Working')).toBeInTheDocument();
        expect(screen.queryByRole('group')).not.toBeInTheDocument();
        expect(FakeEventSource.instances).toHaveLength(2);
    });

    it('moves the focus to the card when the decision did not arrive', async () => {
        await open(APPROVAL);

        server.answers.answer = () => Response.json({errorCode: 'APP_CHAT_REQUEST_FAILED', status: 409}, {status: 409});

        server.answers.conversation = () =>
            Response.json({id: CONVERSATION_ID, messages: [QUESTION, toAnswer(APPROVAL)]});

        fireEvent.click(getButton('Approve'));

        await waitFor(() => expect(screen.getByRole('group', {name: 'Approval'})).toHaveFocus());

        expect(getButton('Approve')).toBeEnabled();
    });

    it('sends the answers of all questions at once', async () => {
        await open(QUESTIONS);

        server.answers.answer = () => Response.json(toAnswer({...QUESTIONS, state: 'ANSWERED'}), {status: 202});

        expect(getButton('Send answer')).toBeDisabled();

        fireEvent.click(screen.getByRole('radio', {name: /EU/}));
        fireEvent.click(screen.getByRole('checkbox', {name: 'Phone'}));
        fireEvent.click(screen.getByRole('checkbox', {name: 'Mail'}));
        fireEvent.change(screen.getAllByRole('textbox', {name: 'Other answer'})[1], {target: {value: 'Post'}});
        fireEvent.click(getButton('Send answer'));

        await screen.findByText('Answered: Which region?');

        expect(server.getAnswers()[0].body).toEqual({
            answers: [{optionIndexes: [0]}, {optionIndexes: [0, 1], other: 'Post'}],
        });
    });

    it('takes back the choice when another answer is typed', async () => {
        await open(QUESTIONS);

        const radio = screen.getByRole('radio', {name: 'US'});

        fireEvent.click(radio);
        fireEvent.change(screen.getAllByRole('textbox', {name: 'Other answer'})[0], {target: {value: 'Asia'}});

        expect(radio).not.toBeChecked();
    });

    it.each([
        [{decider: 'ADMINISTRATOR' as const}, 'Waiting for an administrator.'],
        [{decider: 'SOMEONE_ELSE_ASKED' as const}, 'Someone else has to approve this. They have been asked.'],
        [
            {decider: 'SOMEONE_ELSE' as const, formUrl: 'https://bytechef.test/form'},
            'Someone else has to approve this. Send them the link.',
        ],
        [{formUrl: 'https://bytechef.test/form', needsForm: true}, 'This needs a form, which opens in a new tab.'],
    ])('shows no buttons for %o', async (difference: Partial<ChatRequestI>, note) => {
        await open({...APPROVAL, ...difference});

        expect(screen.getByRole('group')).toHaveTextContent(note);
        expect(screen.queryByRole('button', {name: 'Approve'})).not.toBeInTheDocument();

        if (difference.formUrl) {
            const openWindow = vi.spyOn(window, 'open').mockReturnValue(null);

            fireEvent.click(screen.getByRole('link', {name: 'Open the form'}));

            expect(openWindow).toHaveBeenCalledWith(difference.formUrl, '_blank', 'noopener,noreferrer');

            openWindow.mockRestore();
        } else {
            expect(screen.queryByRole('link')).not.toBeInTheDocument();
        }
    });

    it('reads the conversation again when the request is no longer open', async () => {
        await open(APPROVAL);

        server.answers.answer = () => toProblem(409, 'APP_CHAT_REQUEST_CLOSED');
        server.answers.conversation = () =>
            Response.json({
                id: CONVERSATION_ID,
                messages: [QUESTION, toAnswer({...APPROVAL, state: 'REJECTED'})],
            });

        fireEvent.click(getButton('Approve'));

        expect(await screen.findByText('Rejected: Refund the order?')).toBeInTheDocument();
        expect(await screen.findByRole('alert')).toHaveTextContent('This request is no longer open.');
    });

    it('lets the person try again when the answer could not be sent', async () => {
        await open(APPROVAL);

        server.answers.answer = () => Promise.reject(new TypeError('offline'));

        fireEvent.click(getButton('Approve'));

        await screen.findByRole('alert');

        await waitFor(() => expect(getButton('Approve')).toBeEnabled());
    });

    it('sends one answer for two presses', async () => {
        await open(APPROVAL);

        server.answers.answer = () => Response.json(toAnswer({...APPROVAL, state: 'APPROVED'}), {status: 202});

        fireEvent.click(getButton('Approve'));
        fireEvent.click(getButton('Reject'));

        await screen.findByText('Approved: Refund the order?');

        expect(server.getAnswers()).toHaveLength(1);
    });

    it('starts a new chat while an answer waits', async () => {
        await open(APPROVAL);

        fireEvent.click(getButton('New chat'));

        await waitFor(() => expect(screen.queryByRole('group')).not.toBeInTheDocument());

        expect(screen.getByRole('textbox', {name: 'Message'})).not.toHaveAttribute('readonly');
    });

    it('says that nobody answered in time', async () => {
        await open(APPROVAL);

        await act(async () =>
            FakeEventSource.last.emit('done', {
                message: {...toAnswer({...APPROVAL, state: 'EXPIRED'}), endReason: 'EXPIRED', state: 'STOPPED'},
            })
        );

        expect(screen.getByText('Expired: Refund the order?')).toBeInTheDocument();
        expect(screen.getAllByText('Stopped: nobody answered in time.')).not.toHaveLength(0);
    });
});

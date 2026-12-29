import {AppendMessage, useExternalStoreRuntime} from '@assistant-ui/react';
import {act, render, waitFor} from '@testing-library/react';
import {ReactNode, useEffect} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {AutomationChatProvider} from '@/components/AutomationChatProvider';
import {ApprovalResolutionContextI, useApprovalResolution} from '@/components/approvalResolutionContext';
import {useAutomationChatConfig} from '@/hooks/useAutomationChatConfig';
import type {UseSSEOptionsType} from '@/hooks/useSSE';
import {useChatStore} from '@/stores/useChatStore';

const {useSSEMock} = vi.hoisted(() => ({
    useSSEMock: vi.fn(),
}));

vi.mock('@/hooks/useSSE', () => ({
    useSSE: useSSEMock,
}));

vi.mock('@assistant-ui/react', () => ({
    AssistantRuntimeProvider: ({children}: {children: ReactNode}) => <div>{children}</div>,
    CompositeAttachmentAdapter: vi.fn(),
    SimpleImageAttachmentAdapter: vi.fn(),
    SimpleTextAttachmentAdapter: vi.fn(),
    Suggestions: vi.fn(),
    useAui: vi.fn(() => ({})),
    useExternalStoreRuntime: vi.fn(() => ({})),
}));

const {useSSE: actualUseSSE} = await vi.importActual<typeof import('@/hooks/useSSE')>('@/hooks/useSSE');

const WEBHOOK_URL = 'https://bytechef.example.com/webhooks/123/sse';

const capturedResolution: {current: ApprovalResolutionContextI | null} = {current: null};

function ApprovalResolutionCapture() {
    const approvalResolution = useApprovalResolution();

    useEffect(() => {
        capturedResolution.current = approvalResolution;
    }, [approvalResolution]);

    return null;
}

function renderProvider() {
    render(
        <AutomationChatProvider config={{webhookUrl: WEBHOOK_URL}}>
            <ApprovalResolutionCapture />
        </AutomationChatProvider>
    );
}

function dispatchApprovalRequest(event: Record<string, unknown>) {
    const options = useSSEMock.mock.lastCall![1] as UseSSEOptionsType;

    act(() => {
        options.eventHandlers!.approval_request(event);
    });
}

describe('AutomationChatProvider approvals', () => {
    const fetchSpy = vi.fn<typeof fetch>();
    const originalFetch = globalThis.fetch;

    beforeEach(() => {
        globalThis.fetch = fetchSpy;

        useSSEMock.mockReturnValue({close: vi.fn(), connectionState: 'CLOSED', data: null, error: null});

        useChatStore.setState({messages: [], pendingApproval: null, resumeUrl: null});
    });

    afterEach(() => {
        globalThis.fetch = originalFetch;
        capturedResolution.current = null;

        vi.clearAllMocks();
    });

    it('builds the resume URL from the resume id and the webhook origin, not from the form URL', () => {
        renderProvider();

        dispatchApprovalRequest({
            formTitle: 'Approve refund',
            formUrl: 'https://forms.example.com/resume/abc',
            resumeId: 'abc',
        });

        expect(useChatStore.getState().pendingApproval).toEqual({
            expiresAt: undefined,
            formDescription: undefined,
            formTitle: 'Approve refund',
            formUrl: 'https://forms.example.com/resume/abc',
            resumeUrl: 'https://bytechef.example.com/job/resume/abc',
        });
    });

    it('uses the resume URL carried by the event when present', () => {
        renderProvider();

        dispatchApprovalRequest({resumeId: 'abc', resumeUrl: 'https://api.example.com/job/resume/abc'});

        expect(useChatStore.getState().pendingApproval?.resumeUrl).toBe('https://api.example.com/job/resume/abc');
    });

    it('keeps the form inputs on the pending approval so the card renders them', () => {
        renderProvider();

        const inputs = [{fieldName: 'amount', fieldType: 9}];

        dispatchApprovalRequest({formTitle: 'Approve refund', inputs, resumeId: 'abc'});

        expect(useChatStore.getState().pendingApproval).toEqual({
            expiresAt: undefined,
            formDescription: undefined,
            formTitle: 'Approve refund',
            inputs,
            resumeUrl: 'https://bytechef.example.com/job/resume/abc',
        });
        expect(useChatStore.getState().messages).toEqual([]);
    });

    it('shows the approval as a message with the form link when a field cannot be rendered in the chat', () => {
        renderProvider();

        dispatchApprovalRequest({
            formTitle: 'Approve refund',
            formUrl: 'https://bytechef.example.com/resume/abc',
            inputs: [{fieldName: 'receipt', fieldType: 4}],
            resumeId: 'abc',
        });

        expect(useChatStore.getState().pendingApproval).toBeNull();
        expect(useChatStore.getState().messages).toEqual([
            {
                content: '**Approve refund**\n\n[Open the approval form](https://bytechef.example.com/resume/abc)',
                role: 'assistant',
            },
        ]);
    });

    it('does not report the decision as recorded when the resume URL answers with an HTML page', async () => {
        renderProvider();

        dispatchApprovalRequest({formTitle: 'Approve refund', resumeId: 'abc'});

        const pendingApproval = useChatStore.getState().pendingApproval!;

        fetchSpy.mockResolvedValue(
            new Response('<html></html>', {headers: {'Content-Type': 'text/html'}, status: 200})
        );

        await expect(capturedResolution.current!.resolveApproval(pendingApproval, {approved: true})).rejects.toThrow(
            'not accepted'
        );

        expect(useChatStore.getState().pendingApproval).toEqual(pendingApproval);
        expect(useChatStore.getState().messages).toEqual([]);
    });

    it('records the decision when the resume URL answers 204', async () => {
        renderProvider();

        dispatchApprovalRequest({formTitle: 'Approve refund', resumeId: 'abc'});

        const pendingApproval = useChatStore.getState().pendingApproval!;

        fetchSpy.mockResolvedValue(new Response(null, {status: 204}));

        await act(async () => {
            await capturedResolution.current!.resolveApproval(pendingApproval, {approved: true});
        });

        expect(fetchSpy).toHaveBeenCalledWith(
            'https://bytechef.example.com/job/resume/abc',
            expect.objectContaining({body: JSON.stringify({approved: true}), method: 'POST'})
        );
        expect(useChatStore.getState().pendingApproval).toBeNull();
        expect(useChatStore.getState().messages).toEqual([
            {content: '**Approve refund** — approved.', role: 'assistant'},
        ]);
    });
});

describe('AutomationChatProvider forms', () => {
    const originalFetch = globalThis.fetch;

    afterEach(() => {
        globalThis.fetch = originalFetch;
        capturedResolution.current = null;

        vi.clearAllMocks();
    });

    it('keeps the request kind and records the answer', async () => {
        const fetchSpy = vi.fn<typeof fetch>().mockResolvedValue(new Response(null, {status: 204}));

        globalThis.fetch = fetchSpy;

        useSSEMock.mockReturnValue({close: vi.fn(), connectionState: 'CLOSED', data: null, error: null});
        useChatStore.setState({messages: [], pendingApproval: null, resumeUrl: null});

        renderProvider();

        dispatchApprovalRequest({formTitle: 'Delivery', requestKind: 'FORM', resumeId: 'abc'});

        const pendingApproval = useChatStore.getState().pendingApproval!;

        expect(pendingApproval.requestKind).toBe('FORM');

        await act(async () => {
            await capturedResolution.current!.resolveApproval(pendingApproval, {reason: 'Snow'});
        });

        expect(useChatStore.getState().messages).toEqual([{content: '**Delivery**: answered.', role: 'assistant'}]);
    });
});

describe('AutomationChatProvider paused runs', () => {
    const WAITING_MESSAGE = 'The workflow is waiting for a response before it can continue.';

    const fetchSpy = vi.fn<typeof fetch>();
    const originalFetch = globalThis.fetch;

    function dispatchEvent(name: string, data: unknown) {
        const options = useSSEMock.mock.lastCall![1] as UseSSEOptionsType;

        act(() => {
            options.eventHandlers![name](data);
        });
    }

    async function sendMessage(text: string) {
        const options = vi.mocked(useExternalStoreRuntime).mock.lastCall![0] as unknown as {
            onNew: (message: AppendMessage) => Promise<void>;
        };

        await act(async () => {
            await options.onNew({content: [{text, type: 'text'}]} as unknown as AppendMessage);
        });
    }

    function getLastMessage() {
        const {messages} = useChatStore.getState();

        return messages[messages.length - 1];
    }

    beforeEach(() => {
        globalThis.fetch = fetchSpy;

        useSSEMock.mockReturnValue({close: vi.fn(), connectionState: 'CONNECTED', data: null, error: null});

        useChatStore.setState({messages: [], pendingApproval: null, resumeUrl: null});
    });

    afterEach(() => {
        globalThis.fetch = originalFetch;
        capturedResolution.current = null;

        vi.clearAllMocks();
    });

    it('says the workflow is waiting when the run pauses before any reply', async () => {
        renderProvider();

        await sendMessage('Refund order 42');

        dispatchEvent('suspended', '');

        expect(getLastMessage()).toEqual({content: WAITING_MESSAGE, role: 'assistant'});

        const runtimeOptions = vi.mocked(useExternalStoreRuntime).mock.lastCall![0];

        expect(runtimeOptions.isRunning).toBe(false);
        expect(useSSEMock.mock.lastCall![0]).toBeNull();
    });

    it('keeps the streamed text when the run pauses after it', async () => {
        renderProvider();

        await sendMessage('Refund order 42');

        dispatchEvent('stream', 'I need an approval first.');
        dispatchEvent('suspended', '');

        expect(getLastMessage()).toEqual({content: 'I need an approval first.', role: 'assistant'});
    });

    it('keeps the question when the run pauses for an answer', async () => {
        renderProvider();

        await sendMessage('Refund order 42');

        dispatchEvent('ask_user_question', {
            questions: [{header: 'Account', multiSelect: false, options: [], question: 'Which account?'}],
            resumeUrl: 'https://bytechef.example.com/job/resume/question',
        });
        dispatchEvent('suspended', '');

        expect(getLastMessage()!.content).toContain('Which account?');
    });

    it('adds no waiting message next to an approval card', async () => {
        renderProvider();

        await sendMessage('Refund order 42');

        dispatchEvent('approval_request', {formTitle: 'Approve refund', resumeId: 'abc'});
        dispatchEvent('suspended', '');

        expect(useChatStore.getState().pendingApproval).not.toBeNull();
        expect(getLastMessage()).toEqual({content: '', role: 'assistant'});
    });

    it('says the workflow is waiting on a later turn while an earlier approval card is still open', async () => {
        renderProvider();

        await sendMessage('Refund order 42');

        dispatchEvent('approval_request', {formTitle: 'Approve refund', resumeId: 'abc'});

        await sendMessage('Refund order 43');

        dispatchEvent('suspended', '');

        expect(getLastMessage()).toEqual({content: WAITING_MESSAGE, role: 'assistant'});
    });

    it('says the workflow is waiting when the run pauses again after an approval', async () => {
        renderProvider();

        dispatchApprovalRequest({formTitle: 'Approve refund', resumeId: 'abc'});

        fetchSpy.mockResolvedValue(
            new Response('event: suspended\ndata: ""\n\n', {
                headers: {'Content-Type': 'text/event-stream'},
                status: 200,
            })
        );

        await act(async () => {
            await capturedResolution.current!.resolveApproval(useChatStore.getState().pendingApproval!, {
                approved: true,
            });
        });

        await waitFor(() => expect(getLastMessage()).toEqual({content: WAITING_MESSAGE, role: 'assistant'}));
    });
});

describe('AutomationChatProvider answers', () => {
    const RESUME_URL = 'https://bytechef.example.com/job/resume/question';

    const fetchSpy = vi.fn<typeof fetch>();
    const originalFetch = globalThis.fetch;

    function getOnNew() {
        const options = vi.mocked(useExternalStoreRuntime).mock.lastCall![0] as unknown as {
            onNew: (message: AppendMessage) => Promise<void>;
        };

        return options.onNew;
    }

    function createTextMessage(text: string) {
        return {content: [{text, type: 'text'}]} as unknown as AppendMessage;
    }

    beforeEach(() => {
        globalThis.fetch = fetchSpy;

        useSSEMock.mockReturnValue({close: vi.fn(), connectionState: 'CLOSED', data: null, error: null});

        useChatStore.setState({messages: [], pendingApproval: null, resumeUrl: RESUME_URL});
    });

    afterEach(() => {
        globalThis.fetch = originalFetch;

        vi.clearAllMocks();
    });

    it('asks for an event stream and streams the resumed agent turn when the chat streams its responses', async () => {
        renderProvider();

        fetchSpy.mockResolvedValue(
            new Response('event: stream\ndata: Blue is a good choice.\n\n', {
                headers: {'Content-Type': 'text/event-stream'},
                status: 200,
            })
        );

        await act(async () => {
            await getOnNew()(createTextMessage('Blue'));
        });

        expect(fetchSpy).toHaveBeenCalledWith(
            RESUME_URL,
            expect.objectContaining({
                body: JSON.stringify({message: 'Blue'}),
                headers: {Accept: 'text/event-stream', 'Content-Type': 'application/json'},
                method: 'POST',
            })
        );

        const {messages, resumeUrl} = useChatStore.getState();

        expect(resumeUrl).toBeNull();
        expect(messages[messages.length - 1]).toEqual({content: 'Blue is a good choice.', role: 'assistant'});
    });

    describe('with text that is valid JSON', () => {
        const PIECES = ['The year ', '2026', ' and the sum ', '1234', ' end.'];

        function createStream(pieces: string[]) {
            return new Response(pieces.map((piece) => `event:stream\ndata:${JSON.stringify(piece)}\n\n`).join(''), {
                headers: {'Content-Type': 'text/event-stream'},
                status: 200,
            });
        }

        function getLastMessage() {
            const {messages} = useChatStore.getState();

            return messages[messages.length - 1];
        }

        it.each([
            ['numbers in a sentence', PIECES, 'The year 2026 and the sum 1234 end.'],
            ['decimals and leading spaces', ['Costs ', '1.50', ' in', ' 2024'], 'Costs 1.50 in 2024'],
            ['true and null', ['It is ', 'true', ', not ', 'null'], 'It is true, not null'],
            ['brackets', ['const list = ', '[]', '; const map = ', '{}', ';'], 'const list = []; const map = {};'],
            ['empty quotes', ['const name = ', '""', ';'], 'const name = "";'],
            ['an escaped line break', ['join(', '"\\n"', ')'], 'join("\\n")'],
            ['a quoted word', ['Answer ', '"yes"', '.'], 'Answer "yes".'],
            ['an answer that is JSON text', ['{"text":"Hello"}'], '{"text":"Hello"}'],
            ['an answer that is nested JSON text', ['{"message":{"id":1}}'], '{"message":{"id":1}}'],
        ])('keeps %s in the answer to a question', async (_, pieces, expected) => {
            renderProvider();

            fetchSpy.mockResolvedValue(createStream(pieces));

            await act(async () => {
                await getOnNew()(createTextMessage('Blue'));
            });

            expect(getLastMessage()).toEqual({content: expected, role: 'assistant'});
        });

        it('keeps numbers in the answer to a message', async () => {
            vi.spyOn(console, 'log').mockImplementation(() => undefined);

            useSSEMock.mockImplementation(actualUseSSE);
            useChatStore.setState({resumeUrl: null});

            renderProvider();

            fetchSpy.mockResolvedValue(createStream(PIECES));

            await act(async () => {
                await getOnNew()(createTextMessage('Which year?'));
            });

            await waitFor(() =>
                expect(getLastMessage()).toEqual({content: 'The year 2026 and the sum 1234 end.', role: 'assistant'})
            );

            vi.mocked(console.log).mockRestore();
            useSSEMock.mockReset();
        });
    });

    it('does not report the answer as submitted when the resume URL answers with an HTML page', async () => {
        renderProvider();

        fetchSpy.mockResolvedValue(
            new Response('<html></html>', {headers: {'Content-Type': 'text/html'}, status: 200})
        );

        await act(async () => {
            await getOnNew()(createTextMessage('Blue'));
        });

        const {messages} = useChatStore.getState();

        expect(messages[messages.length - 1]).toEqual({
            content: 'Failed to submit your answer. Please try again.',
            role: 'assistant',
        });
    });
});

describe('AutomationChatProvider failures', () => {
    const ERROR_MESSAGE = 'Something went wrong. Please try again.';

    const fetchSpy = vi.fn<typeof fetch>();
    const originalFetch = globalThis.fetch;

    function getRuntimeOptions() {
        return vi.mocked(useExternalStoreRuntime).mock.lastCall![0] as unknown as {
            isRunning: boolean;
            onNew: (message: AppendMessage) => Promise<void>;
        };
    }

    function getLastMessage() {
        const {messages} = useChatStore.getState();

        return messages[messages.length - 1];
    }

    async function sendMessage(text: string) {
        await act(async () => {
            await getRuntimeOptions().onNew({content: [{text, type: 'text'}]} as unknown as AppendMessage);
        });
    }

    function dispatchEvent(name: string, data: unknown) {
        const options = useSSEMock.mock.lastCall![1] as UseSSEOptionsType;

        act(() => {
            options.eventHandlers![name](data);
        });
    }

    beforeEach(() => {
        globalThis.fetch = fetchSpy;

        vi.spyOn(console, 'error').mockImplementation(() => undefined);

        useSSEMock.mockReturnValue({close: vi.fn(), connectionState: 'CONNECTED', data: null, error: null});

        useChatStore.setState({messages: [], pendingApproval: null, resumeUrl: null});
    });

    afterEach(() => {
        globalThis.fetch = originalFetch;
        capturedResolution.current = null;

        vi.restoreAllMocks();
        vi.clearAllMocks();
    });

    it('shows a message without the error details when the run fails', async () => {
        renderProvider();

        await sendMessage('Refund order 42');

        dispatchEvent('error', '401: Incorrect API key provided');

        expect(getLastMessage()).toEqual({content: ERROR_MESSAGE, role: 'assistant'});
        expect(getRuntimeOptions().isRunning).toBe(false);
        expect(console.error).toHaveBeenCalledWith(expect.any(String), '401: Incorrect API key provided');
    });

    it('keeps the streamed text when the run fails after it', async () => {
        renderProvider();

        await sendMessage('Refund order 42');

        dispatchEvent('stream', 'Looking up the order.');
        dispatchEvent('error', 'timeout');

        expect(getLastMessage()).toEqual({
            content: `Looking up the order.\n\n${ERROR_MESSAGE}`,
            role: 'assistant',
        });
    });

    it('shows a message when the server cannot be reached', async () => {
        renderProvider();

        useSSEMock.mockReturnValue({
            close: vi.fn(),
            connectionState: 'ERROR',
            data: null,
            error: 'Connection error occurred',
        });

        await sendMessage('Refund order 42');

        expect(getLastMessage()).toEqual({content: ERROR_MESSAGE, role: 'assistant'});
        expect(getRuntimeOptions().isRunning).toBe(false);
    });

    it('shows a message when the resumed run stops streaming after an approval', async () => {
        renderProvider();

        dispatchApprovalRequest({formTitle: 'Approve refund', resumeId: 'abc'});

        const body = new ReadableStream({
            start(controller) {
                controller.error(new Error('connection lost'));
            },
        });

        fetchSpy.mockResolvedValue(new Response(body, {headers: {'Content-Type': 'text/event-stream'}, status: 200}));

        await act(async () => {
            await capturedResolution.current!.resolveApproval(useChatStore.getState().pendingApproval!, {
                approved: true,
            });
        });

        await waitFor(() => expect(getLastMessage()).toEqual({content: ERROR_MESSAGE, role: 'assistant'}));
    });

    it('shows a message when a request without streaming cannot reach the server', async () => {
        render(
            <AutomationChatProvider config={{webhookUrl: 'https://bytechef.example.com/webhooks/123'}}>
                <ApprovalResolutionCapture />
            </AutomationChatProvider>
        );

        fetchSpy.mockRejectedValue(new TypeError('Failed to fetch'));

        await sendMessage('Refund order 42');

        expect(getLastMessage()).toEqual({content: ERROR_MESSAGE, role: 'assistant'});
        expect(getRuntimeOptions().isRunning).toBe(false);
    });
});

describe('AutomationChatProvider ByteChef origin', () => {
    function ByteChefOrigin() {
        const {byteChefOrigin} = useAutomationChatConfig();

        return <output>{byteChefOrigin}</output>;
    }

    it.each([
        [WEBHOOK_URL, 'https://bytechef.example.com'],
        ['/webhooks/123', window.location.origin],
        ['http://[', ''],
    ])('takes the origin of %s', (webhookUrl, byteChefOrigin) => {
        useSSEMock.mockReturnValue({connectionState: 'CLOSED', error: null});

        const {container} = render(
            <AutomationChatProvider config={{webhookUrl}}>
                <ByteChefOrigin />
            </AutomationChatProvider>
        );

        expect(container.querySelector('output')?.textContent).toBe(byteChefOrigin);
    });
});

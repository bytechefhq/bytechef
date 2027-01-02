import {
    CallError,
    SessionEndedError,
    UnreachableError,
    getCsrfHeader,
    getInstanceUrl,
    postJson,
    readError,
} from '../callSender';

export type ChatEndReasonType = 'APPROVAL' | 'PAYMENT_REQUIRED' | 'PERSON' | 'QUESTION' | 'TIME_LIMIT' | 'TOO_LONG';

export interface ChatConversationI {
    id: string;
    messages: ChatMessageI[];
}

export interface ChatSummaryI {
    id: string;
    isRunning: boolean;
    lastMessageDate: string;
    title: string;
}

export interface ChatFileI {
    id: string;
    name: string;
    size: number;
    type: 'CSV' | 'JPEG' | 'PNG' | 'TEXT';
}

export interface ChatFileLimitsI {
    maxCount: number;
    maxPictureSizeBytes: number;
    maxTextSizeBytes: number;
}

export interface ChatI {
    agentLabel: string;
    conversation: ChatConversationI | null;
    files: ChatFileLimitsI;
    maxMessageLength: number;
    remembers: boolean;
}

export interface ChatMessageI {
    endReason: ChatEndReasonType | null;
    files?: ChatFileI[];
    id: string;
    role: 'ASSISTANT' | 'USER';
    state: 'COMPLETED' | 'FAILED' | 'RUNNING' | 'STOPPED';
    text: string;
}

export interface AnswerListenerI {
    onConnection: (isConnected: boolean) => void;
    onError: (error: Error) => void;
    onMessage: (message: ChatMessageI) => void;
}

export type ChatClientType = ReturnType<typeof createChatClient>;

const FAILED_TRIES_BEFORE_READING = 2;
const MAXIMUM_GAPS = 3;
const READING_INTERVAL = 5000;
const READS_BEFORE_LISTENING = 6;
const RETRY_TIMES = [1000, 2000, 4000, 8000, 15_000];
const SILENCE_LIMIT = 45_000;

export function createChatClient(instanceId: string) {
    const instanceUrl = getInstanceUrl(instanceId);

    const getConversationUrl = (conversationId: string) =>
        `${instanceUrl}/conversations/${encodeURIComponent(conversationId)}`;

    const getAgentUrl = (agentKey: string) => `${instanceUrl}/agents/${encodeURIComponent(agentKey)}`;

    const getConversation = (conversationId: string) => getJson<ChatConversationI>(getConversationUrl(conversationId));

    return {
        deleteConversation: async (conversationId: string) => {
            const response = await request(getConversationUrl(conversationId), {
                headers: getCsrfHeader(),
                method: 'DELETE',
            });

            if (!response.ok) {
                throw await readError(response);
            }
        },
        followAnswer: (conversationId: string, answer: ChatMessageI, listener: AnswerListenerI) =>
            followAnswer({
                answer,
                eventsUrl: `${getConversationUrl(conversationId)}/events`,
                listener,
                readAnswer: async () => {
                    const {messages} = await getConversation(conversationId);

                    return messages.find(({id}) => id === answer.id);
                },
            }),
        getChat: (agentKey: string) => getJson<ChatI>(`${getAgentUrl(agentKey)}/chat`),
        getConversation,
        getConversations: (agentKey: string) => getJson<ChatSummaryI[]>(`${getAgentUrl(agentKey)}/conversations`),
        sendMessage: async (
            agentKey: string,
            conversationId: string,
            {fileIds, id, text}: {fileIds: string[]; id: string; text: string}
        ) => {
            const url = `${getAgentUrl(agentKey)}/conversations/${encodeURIComponent(conversationId)}/messages`;

            const response = await postJson(url, JSON.stringify({clientMessageId: id, fileIds, text}));

            return await readJson<ChatMessageI>(response);
        },
        stopAnswer: async (conversationId: string) => {
            const response = await postJson(`${getConversationUrl(conversationId)}/stop`, '{}');

            if (!response.ok) {
                throw await readError(response);
            }
        },
    };
}

interface FollowOptionsI {
    answer: ChatMessageI;
    eventsUrl: string;
    listener: AnswerListenerI;
    readAnswer: () => Promise<ChatMessageI | undefined>;
}

function followAnswer({answer, eventsUrl, listener, readAnswer}: FollowOptionsI) {
    let currentAnswer = answer;
    let eventSource: EventSource | undefined;
    let failedTries = 0;
    let gapCount = 0;
    let hasSnapshot = false;
    let isStopped = false;
    let readCount = 0;
    let retryCount = 0;
    let silenceTimeoutId: ReturnType<typeof setTimeout> | undefined;
    let timeoutId: ReturnType<typeof setTimeout> | undefined;

    const closeStream = () => {
        clearTimeout(silenceTimeoutId);

        eventSource?.close();

        eventSource = undefined;
    };

    const stop = () => {
        isStopped = true;

        clearTimeout(timeoutId);

        closeStream();
    };

    const show = (message: ChatMessageI) => {
        currentAnswer = message;

        if (message.state !== 'RUNNING') {
            stop();
        }

        listener.onMessage(message);
    };

    const isOlder = ({state, text}: ChatMessageI) => state === 'RUNNING' && text.length < currentAnswer.text.length;

    const read = async () => {
        try {
            const message = await readAnswer();

            if (isStopped) {
                return false;
            }

            if (message && !isOlder(message)) {
                show(message);
            }

            return true;
        } catch (error) {
            if (!isStopped && isFinal(error)) {
                stop();

                listener.onError(error as Error);
            }

            return false;
        }
    };

    const keepReading = async () => {
        const isRead = await read();

        if (!isStopped) {
            listener.onConnection(isRead);

            timeoutId = setTimeout(++readCount % READS_BEFORE_LISTENING === 0 ? open : keepReading, READING_INTERVAL);
        }
    };

    const recover = async () => {
        closeStream();

        failedTries = hasSnapshot ? 0 : failedTries + 1;

        if (failedTries >= FAILED_TRIES_BEFORE_READING) {
            await keepReading();

            return;
        }

        listener.onConnection(false);

        await read();

        if (!isStopped) {
            timeoutId = setTimeout(open, RETRY_TIMES[Math.min(retryCount++, RETRY_TIMES.length - 1)]);
        }
    };

    const open = () => {
        hasSnapshot = false;

        const stream = new EventSource(eventsUrl);

        eventSource = stream;

        const listen = (name: string, receive: (data: string) => void) =>
            stream.addEventListener(name, (event) => {
                if (stream !== eventSource) {
                    return;
                }

                watchSilence();

                receive((event as MessageEvent<string>).data);
            });

        const receiveMessage = (data: string) => {
            const {message} = JSON.parse(data) as {message: ChatMessageI};

            if (message.id !== currentAnswer.id) {
                closeStream();

                void keepReading();

                return;
            }

            hasSnapshot = true;

            listener.onConnection(true);

            show(message);
        };

        listen('done', receiveMessage);
        listen('failed', receiveMessage);
        listen('snapshot', receiveMessage);
        listen('text', (data) => receiveText(JSON.parse(data) as {offset: number; text: string}));
        listen('working', () => {
            retryCount = 0;
        });

        stream.onerror = () => {
            if (stream === eventSource) {
                void recover();
            }
        };

        watchSilence();
    };

    const receiveText = ({offset, text}: {offset: number; text: string}) => {
        const {length} = currentAnswer.text;

        if (offset > length) {
            closeStream();

            if (++gapCount > MAXIMUM_GAPS) {
                void keepReading();
            } else {
                open();
            }

            return;
        }

        const newText = text.slice(length - offset);

        if (newText) {
            retryCount = 0;

            show({...currentAnswer, text: currentAnswer.text + newText});
        }
    };

    const watchSilence = () => {
        clearTimeout(silenceTimeoutId);

        silenceTimeoutId = setTimeout(() => void recover(), SILENCE_LIMIT);
    };

    open();

    return stop;
}

async function getJson<T>(url: string) {
    return await readJson<T>(await request(url, {method: 'GET'}));
}

function isFinal(error: unknown) {
    return (
        error instanceof SessionEndedError ||
        (error instanceof CallError && (error.code === 'ACCESS_DENIED' || error.code === 'APP_CONVERSATION_NOT_FOUND'))
    );
}

async function readJson<T>(response: Response) {
    if (!response.ok) {
        throw toUnreachable(await readError(response), response.status);
    }

    try {
        return (await response.json()) as T;
    } catch {
        throw new UnreachableError('The server could not answer the call.');
    }
}

async function request(url: string, init: RequestInit) {
    try {
        return await fetch(url, {credentials: 'same-origin', ...init});
    } catch {
        throw new UnreachableError('The server could not be reached.');
    }
}

function toUnreachable(error: Error, status: number) {
    return error instanceof CallError && !error.code && status >= 500 ? new UnreachableError(error.message) : error;
}

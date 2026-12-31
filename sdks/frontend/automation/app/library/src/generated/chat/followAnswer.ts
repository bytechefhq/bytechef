import {CallError, SessionEndedError} from './callErrors';

import type {AnswerListenerI, ChatMessageI, ChatRequestI} from './chatTypes';

const FAILED_TRIES_BEFORE_READING = 2;
const FINAL_CODES = ['ACCESS_DENIED', 'APP_CONVERSATION_NOT_FOUND', 'APP_DISABLED'];
const FIRST_EVENT_LIMIT = 10_000;
const MAXIMUM_GAPS = 3;
const READING_INTERVAL = 5000;
const READS_BEFORE_LISTENING = 6;
const RETRY_TIMES = [1000, 2000, 4000, 8000, 15_000];
const SILENCE_LIMIT = 45_000;

interface FollowOptionsI {
    answer: ChatMessageI;
    eventsUrl: string;
    listener: AnswerListenerI;
    readAnswer: () => Promise<ChatMessageI | undefined>;
}

export function followAnswer({answer, eventsUrl, listener, readAnswer}: FollowOptionsI) {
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

    const hasOlderText = ({state, text}: ChatMessageI) =>
        state === 'RUNNING' && text.length < currentAnswer.text.length;

    const hasOlderState = ({requests = [], state}: ChatMessageI) =>
        state === 'RUNNING' && hasOlderRequests(requests, currentAnswer.requests ?? []);

    const read = async () => {
        const {requests: requestsBefore} = currentAnswer;

        try {
            const message = await readAnswer();

            if (isStopped) {
                return false;
            }

            const hasSameRequests = currentAnswer.requests === requestsBefore;

            if (message && !hasOlderText(message) && (hasSameRequests || !hasOlderState(message))) {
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

                watchSilence(SILENCE_LIMIT);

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

            if (hasOlderState(message)) {
                void read();
            } else if (!hasOlderText(message)) {
                show(message);
            }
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

        watchSilence(FIRST_EVENT_LIMIT);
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

    const watchSilence = (limit: number) => {
        clearTimeout(silenceTimeoutId);

        silenceTimeoutId = setTimeout(() => void recover(), limit);
    };

    open();

    return stop;
}

function hasOlderRequests(requests: ChatRequestI[], shownRequests: ChatRequestI[]) {
    return shownRequests.some(({id, state}) => {
        const request = requests.find((newRequest) => newRequest.id === id);

        return !request || (state !== 'OPEN' && request.state === 'OPEN');
    });
}

function isFinal(error: unknown) {
    return (
        error instanceof SessionEndedError ||
        (error instanceof CallError && error.code !== undefined && FINAL_CODES.includes(error.code))
    );
}

import type {CallRequestI} from '../worker/protocol';

export interface CallQueueOptionsI {
    concurrency?: number;
    maximumWaiting?: number;
    onOverflow: () => void;
    perSecond?: number;
    send: (call: CallRequestI, signal: AbortSignal) => Promise<unknown>;
}

export interface CallQueueI {
    enqueue: (call: CallRequestI) => Promise<unknown>;
    stop: () => void;
}

interface WaitingCallI {
    call: CallRequestI;
    reject: (error: unknown) => void;
    resolve: (value: unknown) => void;
}

export const STOPPED_MESSAGE = 'The app is stopped.';
const WINDOW_TIME = 1000;

export function createCallQueue({
    concurrency = 4,
    maximumWaiting = 100,
    onOverflow,
    perSecond = 20,
    send,
}: CallQueueOptionsI): CallQueueI {
    const abortController = new AbortController();
    const waitingCalls: WaitingCallI[] = [];

    let isStopped = false;
    let isSummarizing = false;
    let runningCount = 0;
    let startTimes: number[] = [];
    let timeoutId: ReturnType<typeof setTimeout> | undefined;

    const startNext = () => {
        clearTimeout(timeoutId);

        while (!isStopped && runningCount < concurrency) {
            const nextIndex = waitingCalls.findIndex(({call}) => call.method !== 'summarize' || !isSummarizing);

            if (nextIndex < 0) {
                return;
            }

            const now = performance.now();

            startTimes = startTimes.filter((startTime) => now - startTime < WINDOW_TIME);

            if (startTimes.length >= perSecond) {
                timeoutId = setTimeout(startNext, startTimes[0] + WINDOW_TIME - now);

                return;
            }

            startTimes.push(now);

            const [nextCall] = waitingCalls.splice(nextIndex, 1);

            void run(nextCall);
        }
    };

    const run = async ({call, reject, resolve}: WaitingCallI) => {
        const isSummary = call.method === 'summarize';

        runningCount++;
        isSummarizing ||= isSummary;

        try {
            resolve(await send(call, abortController.signal));
        } catch (error) {
            reject(error);
        } finally {
            runningCount--;
            isSummarizing &&= !isSummary;

            startNext();
        }
    };

    const stop = () => {
        isStopped = true;

        abortController.abort();

        clearTimeout(timeoutId);

        waitingCalls.splice(0).forEach(({reject}) => reject(new Error(STOPPED_MESSAGE)));
    };

    return {
        enqueue: (call) => {
            if (isStopped) {
                return Promise.reject(new Error(STOPPED_MESSAGE));
            }

            const result = new Promise((resolve, reject) => waitingCalls.push({call, reject, resolve}));

            startNext();

            if (waitingCalls.length > maximumWaiting) {
                stop();

                onOverflow();
            }

            return result;
        },
        stop,
    };
}

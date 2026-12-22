import {readProblemDetail} from '@/shared/util/problem-detail-utils';
import {useCallback, useEffect, useRef, useState} from 'react';

type EventHandlersType = Record<string, (data: unknown) => void>;

const EVENT_PREFIX = 'event:';
const DATA_PREFIX = 'data:';
const SPACE = ' ';

export type SSERequestType = null | {
    url: string;
    init?: RequestInit;
    onAbandonedStart?: (data: unknown) => void;
};

export type UseSSEOptionsType = {
    eventHandlers?: EventHandlersType;
    onClose?: () => void;

    onRequestAbort?: (request: SSERequestType) => void;

    onRequestError?: (status: number | null, request: SSERequestType, errorCode?: string) => void;

    onRequestSuccess?: (request: SSERequestType) => void;
};

export type UseSSEResultType<T = unknown> = {
    abandonStart: () => boolean;
    data: T | string | null;
    error: string | null;
    errorStatus: number | null;
    connectionState: 'CONNECTING' | 'CONNECTED' | 'ERROR' | 'CLOSED';
    close: () => void;
};

function parseAndDispatchSSE(
    chunk: string,
    onDefaultMessage: (data: unknown) => void,
    customHandlers?: EventHandlersType
) {
    // SSE events are separated by blank lines. Lines can be: event:, data:, id:, retry:
    const events = chunk.split(/\r?\n\r?\n+/);

    for (const event of events) {
        if (!event.trim()) {
            continue;
        }

        const dataLines: string[] = [];
        let eventType = 'message';
        const lines = event.split(/\r?\n/);

        for (const line of lines) {
            if (line.startsWith(EVENT_PREFIX)) {
                let value = line.slice(EVENT_PREFIX.length);

                if (value.startsWith(SPACE)) {
                    value = value.slice(SPACE.length);
                }

                eventType = value;
            } else if (line.startsWith(DATA_PREFIX)) {
                let dataLine = line.slice(DATA_PREFIX.length);

                if (dataLine.startsWith(SPACE)) {
                    dataLine = dataLine.slice(SPACE.length);
                }

                dataLines.push(dataLine);
            }
        }

        let data: unknown = dataLines.join('\n');

        if (typeof data === 'string') {
            try {
                data = JSON.parse(data);
            } catch {
                // ignored
            }
        }

        if (customHandlers && customHandlers[eventType]) {
            try {
                customHandlers[eventType](data);
            } catch (error) {
                console.error('Error in SSE event handler for event type:', eventType, error);
            }
        } else {
            onDefaultMessage(data);
        }
    }
}

export const useSSE = <T = unknown>(request: SSERequestType, options: UseSSEOptionsType = {}): UseSSEResultType<T> => {
    const [data, setData] = useState<T | string | null>(null);
    const [error, setError] = useState<string | null>(null);
    const [errorStatus, setErrorStatus] = useState<number | null>(null);
    const [connectionState, setConnectionState] = useState<'CONNECTING' | 'CONNECTED' | 'ERROR' | 'CLOSED'>('CLOSED');

    const abandonStartRef = useRef<(() => boolean) | null>(null);
    const abortControllerRef = useRef<AbortController | null>(null);
    const handlersRef = useRef<EventHandlersType | undefined>(options.eventHandlers);
    const onCloseRef = useRef<(() => void) | undefined>(options.onClose);
    const onRequestAbortRef = useRef<UseSSEOptionsType['onRequestAbort']>(options.onRequestAbort);
    const onRequestErrorRef = useRef<UseSSEOptionsType['onRequestError']>(options.onRequestError);
    const onRequestSuccessRef = useRef<UseSSEOptionsType['onRequestSuccess']>(options.onRequestSuccess);

    const abandonStart = useCallback(() => abandonStartRef.current?.() ?? false, []);

    const close = () => {
        if (abortControllerRef.current) {
            abortControllerRef.current.abort();
            setConnectionState('CLOSED');
        }
    };

    useEffect(() => {
        handlersRef.current = options.eventHandlers;
        onRequestAbortRef.current = options.onRequestAbort;
        onRequestErrorRef.current = options.onRequestError;
        onRequestSuccessRef.current = options.onRequestSuccess;
    }, [options.eventHandlers, options.onRequestAbort, options.onRequestError, options.onRequestSuccess]);

    useEffect(() => {
        onCloseRef.current = options.onClose;
    }, [options.onClose]);

    useEffect(() => {
        if (!request) {
            return;
        }

        const {init, onAbandonedStart, url} = request;
        const controller = new AbortController();

        let abandoned = false;
        let startPending = !!onAbandonedStart;

        const abandonPendingStart = () => {
            abandoned ||= startPending;

            return startPending;
        };

        const handleAbandonedStart = (data: unknown) => {
            startPending = false;

            controller.abort();

            onAbandonedStart?.(data);
        };

        const handleStart = (data: unknown) => {
            startPending = false;

            handlersRef.current?.start?.(data);
        };

        const dispatch = (chunk: string) => {
            if (!abandoned) {
                parseAndDispatchSSE(
                    chunk,
                    (data) => setData(data as T),
                    startPending ? {...handlersRef.current, start: handleStart} : handlersRef.current
                );
            } else if (startPending) {
                parseAndDispatchSSE(chunk, () => undefined, {start: handleAbandonedStart});
            }
        };

        abandonStartRef.current = abandonPendingStart;
        abortControllerRef.current = controller;

        void (async () => {
            try {
                setError(null);
                setErrorStatus(null);
                setConnectionState('CONNECTING');

                const headers: Record<string, string> = {
                    Accept: 'text/event-stream',
                    ...(init?.headers as Record<string, string>),
                };

                const response = await fetch(url, {
                    body: init?.body,
                    credentials: init?.credentials,
                    headers,
                    method: init?.method ?? (init?.body ? ('POST' as const) : undefined),
                    signal: controller.signal,
                });

                const {body, ok, status} = response;
                const problemDetail = ok ? null : await readProblemDetail(response);

                if (!abandoned && (controller.signal.aborted || abortControllerRef.current !== controller)) {
                    onRequestAbortRef.current?.(request);

                    return;
                }

                if (!ok || !body) {
                    if (!abandoned) {
                        setError(`HTTP ${status}`);
                        setErrorStatus(status);
                        setConnectionState('ERROR');

                        onRequestErrorRef.current?.(status, request, problemDetail?.errorCode);
                    }

                    return;
                }

                if (!abandoned) {
                    setConnectionState('CONNECTED');

                    onRequestSuccessRef.current?.(request);
                }

                const reader = body.getReader();
                const decoder = new TextDecoder('utf-8');
                let buffer = '';

                while (true) {
                    const {done, value} = await reader.read();

                    if (done) {
                        break;
                    }

                    buffer += decoder.decode(value, {stream: true});

                    // Process complete events separated by double newlines; keep trailing partial in the buffer
                    const parts = buffer.split(/\r?\n\r?\n/);

                    buffer = parts.pop() || '';

                    parts.forEach(dispatch);
                }

                if (!abandoned && (controller.signal.aborted || abortControllerRef.current !== controller)) {
                    onRequestAbortRef.current?.(request);

                    return;
                }

                // flush any remaining buffered event
                if (buffer.trim()) {
                    dispatch(buffer);
                }

                if (abandoned) {
                    return;
                }

                setConnectionState('CLOSED');

                onCloseRef.current?.();
            } catch (error) {
                if (abandoned) {
                    return;
                }

                if ((error as Error)?.name === 'AbortError') {
                    onRequestAbortRef.current?.(request);
                } else {
                    setError('Connection error occurred');
                    setConnectionState('ERROR');

                    onRequestErrorRef.current?.(null, request);
                }
            } finally {
                startPending = false;
            }
        })();

        return () => {
            abandonPendingStart();

            if (!abandoned) {
                controller.abort();
            }

            setConnectionState('CLOSED');
        };
    }, [request]);

    return {abandonStart, close, connectionState, data, error, errorStatus};
};

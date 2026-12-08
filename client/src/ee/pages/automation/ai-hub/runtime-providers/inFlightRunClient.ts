import {type AgentSubscriber, EventType} from '@ag-ui/client';

export const RUN_HELD_ELSEWHERE_EVENT_NAME = 'ai-hub-run-held-elsewhere';

const ATTACH_ENDPOINT = (threadId: string, runId?: string) => {
    const endpoint = `/api/platform/internal/ai/chat/ai_hub/${encodeURIComponent(threadId)}/attach`;

    return runId ? `${endpoint}?runId=${encodeURIComponent(runId)}` : endpoint;
};

export interface AttachOptionsI {
    onClose?: (eventsReceived: boolean) => void;
    onHeldElsewhere?: () => void;
    runId?: string;
    subscriber: AgentSubscriber;
    threadId: string;
}

type SubscriberParamsType = Parameters<NonNullable<AgentSubscriber['onRunFinalized']>>[0];

const BASE_SUBSCRIBER_PARAMS = {
    agent: undefined,
    input: undefined,
    messages: [],
    state: {},
} as unknown as SubscriberParamsType;

export function attachToInFlightRun({
    onClose,
    onHeldElsewhere,
    runId,
    subscriber,
    threadId,
}: AttachOptionsI): () => void {
    const eventSource = new EventSource(ATTACH_ENDPOINT(threadId, runId));

    const toolCallBufferById = new Map<string, string>();

    let closed = false;
    let eventsReceived = false;
    let heldElsewhere = false;
    let textMessageBuffer = '';

    const close = () => {
        if (closed) {
            return;
        }

        closed = true;

        eventSource.close();

        if (heldElsewhere) {
            onHeldElsewhere?.();

            return;
        }

        onClose?.(eventsReceived);
    };

    const parseArgs = (buffer: string): Record<string, unknown> => {
        try {
            return buffer.length > 0 ? JSON.parse(buffer) : {};
        } catch {
            return {};
        }
    };

    const dispatchEvent = async (event: Record<string, unknown>): Promise<void> => {
        const params = {...BASE_SUBSCRIBER_PARAMS, event};
        const toolCallId = event.toolCallId as string;

        try {
            switch (event.type) {
                case EventType.TEXT_MESSAGE_START: {
                    textMessageBuffer = '';

                    await subscriber.onTextMessageStartEvent?.(params as never);

                    break;
                }
                case EventType.TEXT_MESSAGE_CONTENT: {
                    const previousBuffer = textMessageBuffer;

                    textMessageBuffer += (event.delta as string | undefined) ?? '';

                    await subscriber.onTextMessageContentEvent?.({
                        ...params,
                        textMessageBuffer: previousBuffer,
                    } as never);

                    break;
                }
                case EventType.TOOL_CALL_START: {
                    toolCallBufferById.set(toolCallId, '');

                    await subscriber.onToolCallStartEvent?.(params as never);

                    break;
                }
                case EventType.TOOL_CALL_ARGS: {
                    toolCallBufferById.set(
                        toolCallId,
                        (toolCallBufferById.get(toolCallId) ?? '') + ((event.delta as string) ?? '')
                    );

                    break;
                }
                case EventType.TOOL_CALL_END: {
                    const finalBuffer = toolCallBufferById.get(toolCallId) ?? '';

                    toolCallBufferById.delete(toolCallId);

                    await subscriber.onToolCallEndEvent?.({...params, toolCallArgs: parseArgs(finalBuffer)} as never);

                    break;
                }
                case EventType.TOOL_CALL_RESULT: {
                    await subscriber.onToolCallResultEvent?.(params as never);

                    break;
                }
                case EventType.RUN_FINISHED: {
                    await subscriber.onRunFinishedEvent?.(params as never);

                    break;
                }
                case EventType.RUN_ERROR: {
                    await subscriber.onRunErrorEvent?.(params as never);

                    break;
                }
                case EventType.CUSTOM: {
                    await subscriber.onCustomEvent?.(params as never);

                    break;
                }
                default:
                    break;
            }
        } catch (handlerError) {
            console.error('[AiHub attach] subscriber handler threw', handlerError);
        }
    };

    eventSource.onmessage = (rawEvent) => {
        const trimmed = typeof rawEvent.data === 'string' ? rawEvent.data.trimStart() : '';

        if (!trimmed) {
            return;
        }

        let parsedEvent: Record<string, unknown>;

        try {
            parsedEvent = JSON.parse(trimmed);
        } catch (error) {
            console.error('[AiHub attach] failed to parse AG-UI event from attach stream', error);

            return;
        }

        if (parsedEvent.type === EventType.CUSTOM && parsedEvent.name === RUN_HELD_ELSEWHERE_EVENT_NAME) {
            heldElsewhere = true;

            close();

            return;
        }

        eventsReceived = true;

        void dispatchEvent(parsedEvent);

        if (parsedEvent.type === EventType.RUN_FINISHED || parsedEvent.type === EventType.RUN_ERROR) {
            close();
        }
    };

    eventSource.onerror = () => {
        close();
    };

    return close;
}

import {
    type CallMessageI,
    type DownloadMessageType,
    type ErrorMessageI,
    PROTOCOL_VERSION,
    type ResultMessageI,
} from '../worker/protocol';

export type BudgetType =
    'callData' | 'calls' | 'elements' | 'layout' | 'messages' | 'operations' | 'text' | 'textNodes' | 'time' | 'work';

export interface BudgetExceededMessageI {
    budget: BudgetType;
    kind: 'budgetExceeded';
    version: number;
}

export interface CallErrorMessageI {
    kind: 'error';
    message: string;
    version: number;
    where: 'call';
}

export interface OpenLinkMessageI {
    address: string;
    kind: 'openLink';
    version: number;
}

export interface PingMessageI {
    kind: 'ping';
    sequence: number;
    version: number;
}

export interface PongMessageI {
    kind: 'pong';
    sequence: number;
    version: number;
}

export interface ReadyMessageI {
    kind: 'ready';
    version: number;
}

export interface RenderedMessageI {
    kind: 'rendered';
    version: number;
}

export interface RenderErrorMessageI {
    kind: 'renderError';
    message: string;
    op: string;
    version: number;
}

export interface StartMessageI {
    code: string;
    kind: 'start';
    version: number;
}

export type RendererMessageType = BudgetExceededMessageI | RenderErrorMessageI;

export type FrameMessageType =
    | CallErrorMessageI
    | CallMessageI
    | DownloadMessageType
    | ErrorMessageI
    | OpenLinkMessageI
    | PongMessageI
    | ReadyMessageI
    | RenderedMessageI
    | RendererMessageType;

export type ViewerMessageType = PingMessageI | ResultMessageI | StartMessageI;

function isMessage(data: unknown, kind: string): data is Record<string, unknown> {
    if (typeof data !== 'object' || data === null) {
        return false;
    }

    const message = data as Record<string, unknown>;

    return message.kind === kind && message.version === PROTOCOL_VERSION;
}

export function isPingMessage(data: unknown): data is PingMessageI {
    return isMessage(data, 'ping') && Number.isSafeInteger(data.sequence);
}

export function isStartMessage(data: unknown): data is StartMessageI {
    return isMessage(data, 'start') && typeof data.code === 'string';
}

import {type CallMessageI, type ErrorMessageI, PROTOCOL_VERSION, type ResultMessageI} from '../worker/protocol';

export type BudgetType =
    'callData' | 'calls' | 'elements' | 'layout' | 'messages' | 'operations' | 'text' | 'textNodes' | 'time' | 'work';

export interface BudgetExceededMessageI {
    budget: BudgetType;
    kind: 'budgetExceeded';
    version: number;
}

export interface ReadyMessageI {
    kind: 'ready';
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

export type FrameMessageType = CallMessageI | ErrorMessageI | ReadyMessageI | RendererMessageType;

export type ViewerMessageType = ResultMessageI | StartMessageI;

export function isStartMessage(data: unknown): data is StartMessageI {
    if (typeof data !== 'object' || data === null) {
        return false;
    }

    const message = data as Partial<StartMessageI>;

    return message.kind === 'start' && message.version === PROTOCOL_VERSION && typeof message.code === 'string';
}

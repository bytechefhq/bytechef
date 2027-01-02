import {PROTOCOL_VERSION} from '../worker/protocol';
import {isRecord} from './frameCalls';

import type {LocateElementMessageI, PointI, RectI, StepType} from '../frame/frameProtocol';

export interface LocatedElementI {
    column?: string;
    line?: number;
    rect?: RectI;
}

export type ElementTargetType = {point: PointI; withLine: boolean} | {step: StepType};

const ANSWER_TIME = 2000;
const COLUMN_PATTERN = /^[A-Za-z_]\w{0,63}$/;
const MAXIMUM_LINE = 1_000_000;

export function createElementQuestions(send: (message: LocateElementMessageI) => void) {
    let lastRequestId = 0;
    let settle: ((element: LocatedElementI | undefined) => void) | undefined;

    const cancel = () => settle?.(undefined);

    return {
        ask: (target: ElementTargetType) => {
            cancel();

            return new Promise<LocatedElementI | undefined>((resolve) => {
                const timeoutId = setTimeout(cancel, ANSWER_TIME);

                settle = (element) => {
                    clearTimeout(timeoutId);

                    settle = undefined;

                    resolve(element);
                };

                send({
                    kind: 'locate',
                    requestId: ++lastRequestId,
                    version: PROTOCOL_VERSION,
                    withLine: true,
                    ...target,
                });
            });
        },
        cancel,
        receive: (message: Record<string, unknown>) => {
            if (message.requestId === lastRequestId) {
                settle?.(readElement(message));
            }
        },
    };
}

function isRect(value: unknown): value is RectI {
    return isRecord(value) && [value.height, value.width, value.x, value.y].every((item) => Number.isFinite(item));
}

function readElement({column, line, rect}: Record<string, unknown>): LocatedElementI {
    const element: LocatedElementI = {};

    if (Number.isSafeInteger(line) && (line as number) >= 1 && (line as number) <= MAXIMUM_LINE) {
        element.line = line as number;

        if (typeof column === 'string' && COLUMN_PATTERN.test(column)) {
            element.column = column;
        }
    }

    if (isRect(rect)) {
        element.rect = {height: rect.height, width: rect.width, x: rect.x, y: rect.y};
    }

    return element;
}

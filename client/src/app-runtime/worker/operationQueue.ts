import {type OperationType, PROTOCOL_VERSION, type UiMessageI} from './protocol';

export const MAXIMUM_OPERATIONS_PER_MESSAGE = 4000;

const BURST_LENGTH = 450;
const MESSAGE_INTERVAL = 30;

const operations: OperationType[] = [];

let acknowledgedSequence = 0;
let isHoldingMessages = false;
let sentAcknowledgedSequence = 0;
let reservedUntil = 0;
let timeoutId: ReturnType<typeof setTimeout> | undefined;

export function acknowledgeEvent(sequence: number) {
    acknowledgedSequence = sequence;
}

export function getAcknowledgedSequence() {
    return acknowledgedSequence;
}

export function holdMessages() {
    isHoldingMessages = true;

    return () => {
        isHoldingMessages = false;

        sendOperations();
    };
}

export function queueOperation(operation: OperationType) {
    operations.push(operation);
}

export function sendOperations() {
    if (isHoldingMessages || timeoutId !== undefined) {
        return;
    }

    if (operations.length === 0 && acknowledgedSequence === sentAcknowledgedSequence) {
        return;
    }

    const waitTime = reservedUntil - BURST_LENGTH - performance.now();

    if (waitTime <= 0) {
        sendMessage();
    } else {
        timeoutId = setTimeout(() => {
            timeoutId = undefined;

            sendMessage();
        }, waitTime);
    }
}

function sendMessage() {
    const sentOperations = operations.splice(0, MAXIMUM_OPERATIONS_PER_MESSAGE);

    if (operations.length === 0) {
        sentAcknowledgedSequence = acknowledgedSequence;
    }

    const message: UiMessageI = {
        acknowledgedSequence: sentAcknowledgedSequence,
        kind: 'ui',
        operations: sentOperations,
        version: PROTOCOL_VERSION,
    };

    self.postMessage(message);

    reservedUntil = Math.max(reservedUntil, performance.now()) + MESSAGE_INTERVAL;

    sendOperations();
}

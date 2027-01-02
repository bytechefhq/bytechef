import {Table} from './components';
import {type LocateMessageI, type LocatedMessageI, PROTOCOL_VERSION} from './protocol';
import {type FiberI, getFiber} from './reconciler';
import {getLine} from './sourceLines';

const CELL_TAGS: unknown[] = ['td', 'th'];

export function locate({nodeId, requestId}: LocateMessageI) {
    const message: LocatedMessageI = {
        ...findPlace(getFiber(nodeId)),
        kind: 'located',
        requestId,
        version: PROTOCOL_VERSION,
    };

    self.postMessage(message);
}

function findPlace(startFiber: FiberI | null | undefined): Pick<LocatedMessageI, 'column' | 'line'> {
    let column: string | undefined;
    let line: number | undefined;

    for (let fiber = startFiber; fiber; fiber = fiber.return) {
        const fiberLine = getLine(fiber.memoizedProps);

        if (fiber.type === Table) {
            return {...(column !== undefined && {column}), line: line ?? fiberLine};
        }

        line ??= fiberLine;

        if (fiberLine === undefined && column === undefined && CELL_TAGS.includes(fiber.type) && fiber.key !== null) {
            column = fiber.key;
        }
    }

    return {line};
}

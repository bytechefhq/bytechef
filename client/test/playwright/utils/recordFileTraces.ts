import {type BrowserContext, expect} from '@playwright/test';

type PlaceType = 'frame' | 'viewer';

interface AddressTraceI {
    isFile: boolean;
    kind: 'address';
    place: PlaceType;
    type: string;
    windowId: string;
}

interface ReportTraceI {
    kind: 'report';
    message: string;
}

interface WorkerMessageTraceI {
    hasBytes: boolean;
    kind: 'workerMessage';
    text: string;
}

type TraceType = AddressTraceI | ReportTraceI | WorkerMessageTraceI;

type RecordingWindowType = Window & {recordFileTrace: (trace: TraceType) => Promise<void>};

export interface FileTracesI {
    addresses: AddressTraceI[];
    expectOnlyAllowedAddresses: () => void;
    reports: string[];
    workerMessages: WorkerMessageTraceI[];
}

const COMPILER_CODE_TYPE = 'text/javascript;charset=utf-8';
const PREPARED_FILE_TYPES = ['application/json', 'text/csv;charset=utf-8', 'text/plain'];
const STORED_FILE_TYPE = 'application/octet-stream';
const WORKER_CODE_TYPE = 'text/javascript';

export async function recordFileTraces(context: BrowserContext): Promise<FileTracesI> {
    const addresses: AddressTraceI[] = [];
    const reports: string[] = [];
    const workerMessages: WorkerMessageTraceI[] = [];

    await context.exposeFunction('recordFileTrace', (trace: TraceType) => {
        if (trace.kind === 'address') {
            addresses.push(trace);
        } else if (trace.kind === 'report') {
            reports.push(trace.message);
        } else {
            workerMessages.push(trace);
        }
    });

    await context.addInitScript(() => {
        const isFrame = window.location.href === 'about:srcdoc';

        if (!isFrame && window.location.pathname !== '/app-viewer.html') {
            return;
        }

        const createAddress = URL.createObjectURL;
        const {recordFileTrace} = window as unknown as RecordingWindowType;
        const windowId = String(Math.random());

        URL.createObjectURL = (content: Blob | MediaSource) => {
            void recordFileTrace({
                isFile: content instanceof File,
                kind: 'address',
                place: isFrame ? 'frame' : 'viewer',
                type: content instanceof Blob ? content.type : 'no blob',
                windowId,
            });

            return createAddress.call(URL, content);
        };

        if (!isFrame) {
            window.addEventListener('message', ({data}) => {
                if (data?.kind === 'renderError') {
                    void recordFileTrace({kind: 'report', message: String(data.message)});
                }
            });

            return;
        }

        const holdsBytes = (value: unknown, seenValues = new Set<unknown>()): boolean => {
            if (typeof value !== 'object' || value === null || seenValues.has(value)) {
                return false;
            }

            seenValues.add(value);

            return (
                value instanceof ArrayBuffer ||
                value instanceof Blob ||
                value instanceof ImageBitmap ||
                ArrayBuffer.isView(value) ||
                Object.values(value).some((part) => holdsBytes(part, seenValues))
            );
        };

        const postMessage = Worker.prototype.postMessage as (this: Worker, ...values: unknown[]) => void;

        Worker.prototype.postMessage = function (this: Worker, ...values: unknown[]) {
            void recordFileTrace({
                hasBytes: holdsBytes(values),
                kind: 'workerMessage',
                text: JSON.stringify(values[0]),
            });

            postMessage.apply(this, values);
        };
    });

    return {
        addresses,
        expectOnlyAllowedAddresses: () => {
            const frameAddresses = addresses.filter(({place}) => place === 'frame');
            const viewerAddresses = addresses.filter(({place}) => place === 'viewer');

            expect(frameAddresses.map(({isFile, type}) => ({isFile, type}))).toEqual(
                frameAddresses.map(() => ({isFile: false, type: WORKER_CODE_TYPE}))
            );

            expect(new Set(frameAddresses.map(({windowId}) => windowId)).size, 'one address for each frame').toBe(
                frameAddresses.length
            );

            for (const {isFile, type} of viewerAddresses) {
                expect(isFile, 'an address of a chosen file in the viewer').toBe(false);

                expect([COMPILER_CODE_TYPE, STORED_FILE_TYPE, ...PREPARED_FILE_TYPES]).toContain(type);
            }
        },
        reports,
        workerMessages,
    };
}

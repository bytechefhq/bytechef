import {waitFor} from '@testing-library/dom';
import {readFileSync} from 'node:fs';
import * as path from 'node:path';
import * as vm from 'node:vm';
import * as ts from 'typescript';
import {expect, vi} from 'vitest';

import {
    type CallMessageI,
    type ErrorMessageI,
    type EventMessageI,
    PROTOCOL_VERSION,
    type UiMessageI,
    type WorkerMessageType,
} from '../protocol';
import {createWorkerSource} from '../workerSource';
import {type TestFrameI, createTestFrame} from './testFrame';

export const TEST_USER = {id: 7, login: 'ana@example.com', name: 'Ana Kovac'};

const RUNTIME_LINES = '\n'.repeat(40);
const WORKER_URL = 'blob:null/app';

let settleRuntime: () => Promise<void>;

export async function stopTestRuntime() {
    await settleRuntime();

    vi.restoreAllMocks();

    document.body.replaceChildren();
}

export function readFixture(name: string) {
    return readFileSync(path.join(import.meta.dirname, 'fixtures', `${name}.tsx.txt`), 'utf8');
}

export function compileApp(source: string) {
    const {outputText} = ts.transpileModule(source, {
        compilerOptions: {
            esModuleInterop: true,
            jsx: ts.JsxEmit.React,
            module: ts.ModuleKind.CommonJS,
            target: ts.ScriptTarget.ES2022,
        },
    });

    return outputText;
}

export async function createTestRuntime(
    answer: (call: CallMessageI) => unknown = () => undefined,
    createFrame: (post: (message: EventMessageI) => void) => TestFrameI = createTestFrame
) {
    vi.resetModules();

    const messages: WorkerMessageType[] = [];
    const heldUiMessages: UiMessageI[] = [];

    let isHoldingUi = false;

    const runtime = await import('../runtime');

    const frame = createFrame((message) => {
        const receivedMessage = structuredClone(message);

        queueMicrotask(() => runtime.receiveMessage(receivedMessage));
    });

    const answerCall = async (call: CallMessageI) => {
        const result = {id: call.id, kind: 'result', version: PROTOCOL_VERSION};

        await Promise.resolve();

        try {
            runtime.receiveMessage({...result, value: await answer(call)});
        } catch (error) {
            runtime.receiveMessage({...result, error: (error as Error).message});
        }
    };

    vi.spyOn(self, 'postMessage').mockImplementation((data: unknown) => {
        const message = structuredClone(data) as WorkerMessageType;

        messages.push(message);

        if (message.kind === 'call') {
            void answerCall(message);
        } else if (message.kind === 'ui' && isHoldingUi) {
            heldUiMessages.push(message);
        } else if (message.kind === 'ui') {
            frame.apply(message);
        }
    });

    const getUiMessages = () => messages.filter((message): message is UiMessageI => message.kind === 'ui');

    settleRuntime = () =>
        waitFor(() =>
            expect(getUiMessages().at(-1)?.acknowledgedSequence || 0).toBeGreaterThanOrEqual(frame.getSequence())
        );

    return {
        getCalls: () => messages.filter((message): message is CallMessageI => message.kind === 'call'),
        getErrors: () => messages.filter((message): message is ErrorMessageI => message.kind === 'error'),
        getNodeCounts: frame.getCounts,
        getUiMessages,
        holdUi: () => {
            isHoldingUi = true;
        },
        messages,
        receiveMessage: runtime.receiveMessage,
        releaseUi: () => {
            isHoldingUi = false;

            for (const message of heldUiMessages.splice(0)) {
                frame.apply(message);
            }
        },
        root: frame.root,
        start: (source: string, hasIcon = false) => {
            window.location.href = WORKER_URL;

            (globalThis as Record<string, unknown>).__start = runtime.startApp;

            vm.runInThisContext(createWorkerSource(RUNTIME_LINES, TEST_USER, compileApp(source), hasIcon), {
                filename: WORKER_URL,
            });
        },
    };
}

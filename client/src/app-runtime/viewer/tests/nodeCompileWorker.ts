import * as path from 'node:path';
import {pathToFileURL} from 'node:url';
import {Worker as NodeWorker} from 'node:worker_threads';

import type {CompileWorkerI} from '../compile';

const COMPILE_SOURCE_URL = pathToFileURL(path.join(import.meta.dirname, '..', 'compileSource.ts')).href;

const WORKER_SCRIPT = `
    const {registerHooks} = require('node:module');
    const {parentPort} = require('node:worker_threads');

    registerHooks({
        resolve: (specifier, context, nextResolve) =>
            nextResolve(specifier === './sourceElements' ? './sourceElements.ts' : specifier, context),
    });

    parentPort.on('message', async (request) => {
        const {compileSource} = await import(${JSON.stringify(COMPILE_SOURCE_URL)});

        parentPort.postMessage(compileSource(request));
    });
`;

export function createNodeCompileWorker(): CompileWorkerI {
    const nodeWorker = new NodeWorker(WORKER_SCRIPT, {eval: true, execArgv: ['--no-warnings']});

    const compileWorker: CompileWorkerI = {
        onerror: null,
        onmessage: null,
        postMessage: (request) => nodeWorker.postMessage(request),
        terminate: () => void nodeWorker.terminate(),
    };

    nodeWorker.on('error', (error) =>
        compileWorker.onerror?.(new ErrorEvent('error', {error, message: error.message}))
    );
    nodeWorker.on('message', (data) => compileWorker.onmessage?.(new MessageEvent('message', {data})));

    return compileWorker;
}

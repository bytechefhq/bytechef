import CompileWorker from './compileWorker?worker&inline';

import type {CompileResultType} from './compileSource';

export interface CompileWorkerI {
    onerror: ((event: ErrorEvent) => void) | null;
    onmessage: ((event: MessageEvent) => void) | null;
    postMessage(source: string): void;
    terminate(): void;
}

export function compileInWorker(
    source: string,
    timeoutMs = 2000,
    createWorker: () => CompileWorkerI = () => new CompileWorker()
): Promise<CompileResultType> {
    return new Promise((resolve) => {
        const worker = createWorker();

        const finish = (result: CompileResultType) => {
            clearTimeout(timeoutId);

            worker.terminate();

            resolve(result);
        };

        const timeoutId = setTimeout(
            () => finish({error: `The source took longer than ${timeoutMs / 1000} seconds to compile.`}),
            timeoutMs
        );

        worker.onerror = (event) => {
            event.preventDefault();

            finish({error: 'The source could not be compiled.'});
        };

        worker.onmessage = ({data}) => finish(data as CompileResultType);

        worker.postMessage(source);
    });
}

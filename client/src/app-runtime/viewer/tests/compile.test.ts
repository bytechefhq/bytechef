import {once} from 'node:events';
import {Script} from 'node:vm';
import {Worker as NodeWorker} from 'node:worker_threads';
import {describe, expect, it, vi} from 'vitest';

import {type CompileWorkerI, compileInWorker} from '../compile';
import {createNodeCompileWorker} from './nodeCompileWorker';

import type {CompiledI} from '../compileSource';

const ENDLESS_WORKER_SCRIPT = `
    const {parentPort} = require('node:worker_threads');

    parentPort.once('message', () => {
        parentPort.postMessage('busy');

        for (;;) {}
    });
`;

describe('compileInWorker', () => {
    it('compiles an app to a script without JSX, types and imports', async () => {
        const source = [
            "import {Page} from '@bytechef/app';",
            'interface RowI {id: number}',
            'export default function App() {',
            '    const row: RowI = {id: 7};',
            '    return <Page title="Requests">{row.id}</Page>;',
            '}',
        ].join('\n');

        const result = await compileInWorker({source, withLines: false}, 2000, createNodeCompileWorker);

        expect(result).toEqual({code: expect.any(String)});

        const {code} = result as {code: string};

        expect(code).toContain("require('@bytechef/app')");
        expect(code).toContain('React.createElement(_app.Page, { title: "Requests"');
        expect(code).toContain('exports.default = App');
        expect(code).not.toContain('RowI');
        expect(code.split('\n').findIndex((line) => line.includes('createElement'))).toBe(4);
    });

    it('reports the line and column of a mismatched closing tag', async () => {
        const source = [
            "import {Page} from '@bytechef/app';",
            'export default function App() {',
            '    return (',
            '        <Page><b>Total</i></Page>',
            '    );',
            '}',
        ].join('\n');

        expect(await compileInWorker({source, withLines: false}, 2000, createNodeCompileWorker)).toEqual({
            column: 23,
            error: 'Expected corresponding JSX closing tag for <b>',
            line: 4,
        });
    });

    it('reports the line and column of other syntax errors', async () => {
        expect(
            await compileInWorker(
                {source: 'export default 1;\nconst total = ;', withLines: false},
                2000,
                createNodeCompileWorker
            )
        ).toEqual({
            column: 15,
            error: 'Unexpected token',
            line: 2,
        });
    });

    it('says in plain words that a source is nested too deeply', async () => {
        const source = `const value = ${'['.repeat(20_000)}${']'.repeat(20_000)};`;

        expect(await compileInWorker({source, withLines: false}, 2000, createNodeCompileWorker)).toEqual({
            error: 'The source has too many parts inside one another to be compiled.',
        });
    });

    it.each([
        ['const rows = 1;\nconst answer = await rows;', 2, 16, /await/],
        ['const rows = [];\n  for await (const row of rows) {}', 2, 7, /./],
        ['const address =\n    import.meta.url;', 2, 5, /import\.meta/],
    ])('refuses what only a module can run: %s', async (source, line, column, message) => {
        expect(await compileInWorker({source, withLines: false}, 2000, createNodeCompileWorker)).toEqual({
            column,
            error: expect.stringMatching(message),
            line,
        });
    });

    it('keeps await in async functions', async () => {
        const source = 'export const load = async () => { for await (const row of await 1) {} };';

        expect(await compileInWorker({source, withLines: false}, 2000, createNodeCompileWorker)).toEqual({
            code: expect.any(String),
        });
    });

    it('keeps <!-- and --> as operators in a classic script and unchanged in values', async () => {
        const source = [
            'let first = 5;',
            'let second = 3;',
            'const smaller = first<!--second',
            'let count = 3;',
            'let steps = 0;',
            'while (count-->0) steps++;',
            "const text = '<!-- a -->';",
            'const template = `<!--${first<!--second}-->`;',
            'const pattern = /<!--.*-->/;',
            'const element = <p title="<!-- b -->">{"<"}!-- c --&gt;</p>;',
            '/*',
            '*/ exports.result = [smaller, second, steps, text, template, pattern.source, element];',
        ].join('\n');

        const {code} = (await compileInWorker({source, withLines: false}, 2000, createNodeCompileWorker)) as CompiledI;

        const result = new Script(`(function (exports, React) {${code}\nreturn exports.result;})`).runInThisContext()(
            {},
            {createElement: (...values: unknown[]) => values}
        );

        expect(result).toEqual([
            false,
            1,
            3,
            '<!-- a -->',
            '<!--false-->',
            '<!--.*-->',
            ['p', {title: '<!-- b -->'}, '<', '!-- c -->'],
        ]);
        expect(code.split('\n')).toHaveLength(source.split('\n').length);
    });

    it('ends a compile that takes too long, also while its worker is busy', async () => {
        const nodeWorker = new NodeWorker(ENDLESS_WORKER_SCRIPT, {eval: true});

        const busy = once(nodeWorker, 'message');
        const exited = once(nodeWorker, 'exit');
        const finish = vi.fn();

        vi.useFakeTimers({toFake: ['clearTimeout', 'setTimeout']});

        try {
            const compiled = compileInWorker({source: '1', withLines: false}, 2000, () => ({
                onerror: null,
                onmessage: null,
                postMessage: (source) => nodeWorker.postMessage(source),
                terminate: () => void nodeWorker.terminate(),
            }));

            void compiled.then(finish);

            expect(await busy).toEqual(['busy']);

            await vi.advanceTimersByTimeAsync(1999);

            expect(finish).not.toHaveBeenCalled();

            await vi.advanceTimersByTimeAsync(1);

            expect(finish).toHaveBeenCalledWith({error: 'The source took longer than 2 seconds to compile.'});

            await exited;
        } finally {
            vi.useRealTimers();

            await nodeWorker.terminate();
        }
    });

    it('terminates the worker when the compile is done or fails', async () => {
        const workers: (CompileWorkerI & {isTerminated: boolean})[] = [];

        const createWorker = () => {
            const worker = {
                isTerminated: false,
                onerror: null as CompileWorkerI['onerror'],
                onmessage: null as CompileWorkerI['onmessage'],
                postMessage: () => undefined,
                terminate: () => {
                    worker.isTerminated = true;
                },
            };

            workers.push(worker);

            return worker;
        };

        const compiled = compileInWorker({source: '1', withLines: false}, 2000, createWorker);

        workers[0].onmessage?.(new MessageEvent('message', {data: {code: 'x'}}));

        expect(await compiled).toEqual({code: 'x'});
        expect(workers[0].isTerminated).toBe(true);

        const failed = compileInWorker({source: '1', withLines: false}, 2000, createWorker);

        workers[1].onerror?.(new ErrorEvent('error', {cancelable: true, message: 'Script error.'}));

        expect(await failed).toEqual({error: 'The source could not be compiled.'});
        expect(workers[1].isTerminated).toBe(true);
    });
});

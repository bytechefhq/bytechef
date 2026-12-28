import {readFileSync} from 'node:fs';
import {relative, resolve} from 'node:path';

import {build, loadConfigFromFile, type Rolldown} from 'vite';
import {beforeAll, describe, expect, it} from 'vitest';

const MAXIMUM_BYTES = 43_000;

const SOURCE = import.meta.dirname;

const FORBIDDEN_LIST = /^const FORBIDDEN = \[([^\]]+)\];$/m;

describe('the entry point for the browser', () => {
    let code: string;
    let imports: string[];
    let modules: string[];

    beforeAll(async () => {
        const configFile = resolve(SOURCE, '../vite.config.ts');
        const loadedConfig = await loadConfigFromFile({command: 'build', mode: 'production'}, configFile);

        const result = await build({
            build: {...loadedConfig!.config.build, write: false},
            configFile: false,
            logLevel: 'silent',
        });

        const [{output}] = result as [Rolldown.RolldownOutput];
        const builtChunks = output.filter((file) => file.type === 'chunk');
        const fileNames = new Set(['files.js']);

        for (const fileName of fileNames) {
            const chunk = builtChunks.find((builtChunk) => builtChunk.fileName === fileName);

            [...(chunk?.imports ?? []), ...(chunk?.dynamicImports ?? [])].forEach((name) => fileNames.add(name));
        }

        const chunks = builtChunks.filter(({fileName}) => fileNames.has(fileName));

        code = chunks.map((chunk) => chunk.code).join('\n');
        imports = [...fileNames].filter((fileName) => !chunks.some((chunk) => chunk.fileName === fileName));
        modules = chunks.flatMap((chunk) => chunk.moduleIds.map((moduleId) => relative(SOURCE, moduleId)));
    }, 60_000);

    it('reaches only the files for the browser and the copied ones', () => {
        expect(modules).toContain('files/uploads.ts');
        expect(modules).toContain('generated/pictures/preparePicture.ts');
        expect(modules.filter((module) => !/^(files\.ts$|files\/|generated\/pictures\/)/.test(module))).toEqual([]);
        expect(imports).toEqual([]);
    });

    it('stays small with everything it loads', () => {
        const bytes = new TextEncoder().encode(code);

        expect(bytes.length).toBeLessThanOrEqual(MAXIMUM_BYTES);
    });

    it('holds none of the texts a client bundle must not have', () => {
        const checks = ['../../test-app/scripts/check-bundle.mjs', '../../create/template/scripts/check-bundle.mjs'];

        for (const check of checks) {
            const [, list = ''] = FORBIDDEN_LIST.exec(readFileSync(resolve(SOURCE, check), 'utf8')) ?? [];
            const texts = [...list.matchAll(/'([^']+)'/g)].map(([, text]) => text!);

            expect(texts).toContain('/api/app/v1');
            expect([...texts, 'BYTECHEF_SESSION_SECRET'].filter((text) => code.includes(text))).toEqual([]);
        }
    });

    it('can be imported on the server, where the pages are drawn first', async () => {
        expect(Object.keys(await import('./files')).sort()).toEqual([
            'FileError',
            'downloadFile',
            'formatFileSize',
            'getBusyFileMessage',
            'getFailedFileMessage',
            'loadPicture',
            'uploadFile',
        ]);
    });

    it('writes the size of a file for a person', async () => {
        const {formatFileSize} = await import('./files');

        expect(formatFileSize(81_234)).toBe('79 KB');
    });
});

import {readFileSync} from 'node:fs';
import {resolve} from 'node:path';

import {beforeAll, describe, expect, it} from 'vitest';

import {buildEntry, SOURCE} from './test/builtEntry';

const MAXIMUM_BYTES = 44_000;

const FORBIDDEN_LIST = /^const FORBIDDEN = \[([^\]]+)\];$/m;

describe('the entry point for the browser', () => {
    let code: string;
    let imports: string[];
    let modules: string[];

    beforeAll(async () => {
        ({code, imports, modules} = await buildEntry('files'));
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

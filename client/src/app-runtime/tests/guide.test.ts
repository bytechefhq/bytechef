import {readFileSync} from 'node:fs';
import * as path from 'node:path';
import {describe, expect, it} from 'vitest';

import * as appModule from '../worker/appModule';

const guide = readFileSync(path.join(import.meta.dirname, '..', 'GUIDE.md'), 'utf8');

const exportNames = Object.keys(appModule).sort();

function findNames(text: string, pattern: RegExp) {
    return [...text.matchAll(pattern)].map((match) => match[1]).sort();
}

describe('guide', () => {
    it('lists every component of the runtime and no other', () => {
        const components = guide.slice(guide.indexOf('## Components'));

        expect(findNames(components, /`([A-Z][A-Za-z]+)(?=[ `])/g)).toEqual(
            exportNames.filter((name) => /^[A-Z]/.test(name))
        );
    });

    it('describes every hook of the runtime and no other', () => {
        expect(findNames(guide, /^`(use[A-Z][A-Za-z]+)\(.*\)` returns/gm)).toEqual(
            exportNames.filter((name) => name.startsWith('use'))
        );
    });
});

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

    it('says what a link and a file accept', () => {
        const words = guide.replace(/\s+/g, ' ');

        expect(words).toContain(
            "A link to ByteChef doesn't open; anything that isn't a full address is shown as text."
        );
        expect(words).toContain('`{text}`, a string such as `JSON.stringify(rows)`, for `.txt` and `.json`');
    });

    it('says how totals differ from rows', () => {
        const words = guide.replace(/\s+/g, ' ');

        expect(words).toContain('Use it for totals; never add up `rows`, which hold one page.');
        expect(words).toContain('`filter` values on a date and time are UTC');
        expect(words).toContain('`measures`: at most five.');
        expect(words).toContain('Without `groupBy` there is one group: `groups[0]?.total`.');
        expect(words).toContain('A `sum` can be text');
        expect(words).toContain('It needs READ on the table (operation `rows`).');
        expect(words).toContain('While a new filter loads, `groups` are the old ones and `isLoading` is true');
        expect(words).toContain('Totals follow a moment after a write.');
    });

    it('says what a chart takes and what it does itself', () => {
        const words = guide.replace(/\s+/g, ' ');

        expect(words).toContain('Pass the whole result of `useSummary` as `summary`, unchanged');
        expect(words).toContain('never the rows of `useTable`');
        expect(words).toContain(
            "`'percent'`, are `data` too: add missing periods and show `isLoading`, `error` and `isTruncated` yourself"
        );
        expect(words).toContain('A pie needs all groups; show a top list as bars.');
        expect(words).toContain('`[]` until you have it');
        expect(words).toContain('`title` is required');
        expect(words).toContain("a currency code like `'EUR'`");
        expect(words).toContain('For a chart per day, or with `splitBy`, set `limit: 500`');
        expect(words).toContain('A chart has no click events.');
        expect(words).toContain('no `img`, `iframe`, `script` or `svg`');
        expect(words).toContain('The chart then adds missing periods');
    });

    it('says how linked rows are read, chosen, written and grouped', () => {
        const words = guide.replace(/\s+/g, ' ');

        for (const phrase of [
            "customer: {id: 3, label: 'smith', values: {city: 'berlin'}}",
            '<LinkSelect tableKey="requests" column="customer"',
            'Write its `id` or the object itself',
            'It works only for a link the app may write (`writable`), also in a filter.',
            'Pass `row.customer` as `value`, not only its id',
            '`{customer: row.customer}`',
            "Rows can't be sorted by a link.",
            '`customer` (the label) and `customerId`',
            'a changed label only after `reload()`',
            'The server can refuse to remove a row',
        ]) {
            expect(words).toContain(phrase);
        }
    });

    it('spends at most 1,600 bytes on linked rows', () => {
        const start = guide.indexOf('A link column holds');
        const end = guide.indexOf('`useSummary(key');

        const componentLine = guide.split('\n').filter((line) => line.includes('`LinkSelect'));

        expect(start).toBeGreaterThan(0);
        expect(new TextEncoder().encode(guide.slice(start, end) + componentLine).length).toBeLessThanOrEqual(1600);
    });
});

import {fireEvent, waitFor} from '@testing-library/dom';
import {readFileSync} from 'node:fs';
import * as path from 'node:path';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {UPLOAD, installTestFileChoice} from '../frame/tests/testFileChoice';
import {startFrameRuntime} from '../frame/tests/testFrameRuntime';
import {installTestPictures} from '../frame/tests/testPictures';
import * as appModule from '../worker/appModule';
import {stopTestRuntime} from '../worker/tests/testRuntime';

vi.mock('../frame/personEvents', () => ({isPersonEvent: () => true}));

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

    it('says who uploads the icon, where it stands and that it can be missing', () => {
        const words = guide.replace(/\s+/g, ' ');

        expect(words).toContain(
            "- `AppIcon {size?: 'small' | 'medium' | 'large'}`: the app's icon, which only people upload, as a logo " +
                'inside the title: `<Page title={<><AppIcon /> Requests</>}>` or `<h2><AppIcon /> Requests</h2>`. ' +
                'Decorative; shows nothing without an icon.'
        );
    });

    describe('icon', () => {
        beforeEach(() => {
            installTestPictures();
        });

        afterEach(async () => {
            await stopTestRuntime();

            vi.unstubAllGlobals();
        });

        it.each([
            ['with', true, 1],
            ['without', false, 0],
        ])('has examples that start %s an icon and add nothing to the name of the title', async (_, hasIcon, count) => {
            const [titleExample] = guide.match(/title=\{<>.*?<\/>\}/)!;
            const [headingExample] = guide.match(/<h2><AppIcon.*?<\/h2>/)!;

            const {getErrors, refusals, root, screen} = await startFrameRuntime(
                `
                import {AppIcon, Page} from '@bytechef/app';

                export default function App() {
                    return <Page ${titleExample}>${headingExample}</Page>;
                }
                `,
                undefined,
                hasIcon
            );

            const titles = screen.getAllByRole('heading', {name: /^Requests$/});

            expect(titles.map(({tagName}) => tagName)).toEqual(['H1', 'H2']);
            expect(titles.map((title) => title.querySelectorAll('.icon').length)).toEqual([count, count]);
            expect(root.querySelectorAll('.icon')).toHaveLength(2 * count);
            expect([...getErrors(), ...refusals]).toEqual([]);
        });
    });

    describe('files', () => {
        const files = guide.slice(guide.indexOf('## Files'), guide.indexOf('## Components'));

        const [exampleCode, listCode] = [...files.matchAll(/(?:^ {4}.*\n|^\n(?= {4}))+/gm)].map(([block]) => block);

        const savedFile = {id: 5, isPicture: true, name: 'desk.jpg', size: 81234, type: 'image/jpeg'};

        it('spends at most 2,200 bytes on files', () => {
            const componentLines = guide
                .split('\n')
                .filter((line) => /^- `(FileButton|FileInput|Picture) /.test(line))
                .join('\n');

            expect(files.length).toBeGreaterThan(1000);
            expect(componentLines.split('\n')).toHaveLength(3);
            expect(new TextEncoder().encode(files + componentLines).length).toBeLessThanOrEqual(2200);
        });

        it('says how files are chosen, shown and saved', () => {
            const words = files.replace(/\s+/g, ' ');

            for (const phrase of [
                "photo: {id: 5, name: 'desk.jpg', size: 81234, type: 'image/jpeg', isPicture: true}",
                'one file or `null`',
                'row.photo?.isPicture && <Picture',
                'Set it to `null` after an insert.',
                'Save rows with files from a `Form`. Write the row with the file before awaiting anything else.',
                'While a file uploads, every `insert` and `update` of its table is rejected',
                'an `update` only if it names the column',
                'always send the column, even as `null`, and show the error',
                'scans belong in a PDF',
                'Filter files only by `null` or `{ne: null}`',
                "your code can't create or read files",
            ]) {
                expect(words).toContain(phrase);
            }
        });

        describe('examples', () => {
            beforeEach(() => {
                vi.spyOn(Document.prototype, 'hasFocus').mockReturnValue(true);
            });

            afterEach(stopTestRuntime);

            it('has an example that saves a row with a photo and shows why it waits', async () => {
                const choice = installTestFileChoice();

                const {answerFile, getCalls, getErrors, refusals, root, screen} = await startFrameRuntime(
                    `
                import {useState} from 'react';
                import {Button, FileInput, Form, useTable} from '@bytechef/app';

                export default ${exampleCode.trim()}
                `,
                    ({method}) => (method === 'list' ? {rows: [], total: 0} : {id: 1})
                );

                const input = root.querySelector<HTMLInputElement>('input[type=file]')!;

                const getInserts = () => getCalls().filter(({method}) => method === 'insert');

                choice.choose(input, new File(['bytes'], 'desk.jpg'));

                await waitFor(() => expect(screen.getByRole('button', {name: 'Cancel'})).toBeInTheDocument());

                fireEvent.click(screen.getByRole('button', {name: 'Save'}));

                expect(input.validationMessage).toBe('Wait until the file for "Photo" is uploaded.');
                expect(getInserts()).toEqual([]);

                answerFile({kind: 'fileUploaded', upload: UPLOAD});

                await waitFor(() => expect(screen.getByRole('button', {name: 'Remove'})).toBeInTheDocument());

                fireEvent.click(screen.getByRole('button', {name: 'Save'}));

                await waitFor(() => expect(input).toBeDisabled());
                await waitFor(() => expect(screen.getByText('Saved')).toBeInTheDocument());

                expect(input).toBeEnabled();

                expect(getInserts()).toEqual([
                    expect.objectContaining({key: 'requests', values: {photo: {uploadId: UPLOAD.uploadId}}}),
                ]);
                expect(screen.getByText('Choose a picture')).toBeInTheDocument();
                expect([...getErrors(), ...refusals]).toEqual([]);
            });

            it('has a line for lists that draws a row with a photo and one without', async () => {
                const rows = [
                    {id: 1, photo: savedFile},
                    {id: 2, photo: null},
                ];

                const {getErrors, refusals, screen} = await startFrameRuntime(`
                import {FileButton, Picture} from '@bytechef/app';

                export default function App() {
                    return <ul>{${JSON.stringify(rows)}.map((row) => <li key={row.id}>${listCode}</li>)}</ul>;
                }
            `);

                const [firstRow, secondRow] = screen.getAllByRole('listitem');

                expect(firstRow.querySelector('.picture-small')).not.toBeNull();
                expect(firstRow.querySelector('button')).toHaveTextContent('Save desk.jpg');
                expect(secondRow).toBeEmptyDOMElement();
                expect([...getErrors(), ...refusals]).toEqual([]);
            });
        });
    });
});

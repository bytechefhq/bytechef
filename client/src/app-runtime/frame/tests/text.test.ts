import {readFileSync} from 'node:fs';
import * as path from 'node:path';
import {afterEach, describe, expect, it} from 'vitest';

import {CLASS_DISPLAYS} from '../displays';
import {createTestRenderer} from './testRenderer';

type TextOperationType = [name: string, ...values: unknown[]];

const LIMIT = 30_000;
const NOTE = 'This text is too long to show.';

function createBlocks(texts: string[], firstId = 1, tag = 'p'): TextOperationType[] {
    return texts.flatMap((text, index): TextOperationType[] => [
        ['create', firstId + 2 * index, tag],
        ['createText', firstId + 2 * index + 1, text],
        ['append', firstId + 2 * index, firstId + 2 * index + 1],
        ['append', 0, firstId + 2 * index],
    ]);
}

function drawTexts(texts: string[], tag?: string) {
    const frame = createTestRenderer();

    frame.draw(createBlocks(texts, 1, tag));

    return {...frame, readTexts: () => [...frame.root.children].map((element) => element.textContent)};
}

function drawParts(texts: string[], style: object = {}, tag = 'span') {
    const frame = createTestRenderer();

    frame.draw([
        ['create', 1, 'div'],
        ['append', 0, 1],
        ...texts.flatMap((text, index): TextOperationType[] => [
            ['create', 2 * index + 2, tag],
            ['attributes', 2 * index + 2, {style}],
            ['createText', 2 * index + 3, text],
            ['append', 2 * index + 2, 2 * index + 3],
            ['append', 1, 2 * index + 2],
        ]),
    ]);

    return {...frame, readTexts: () => [...frame.root.children[0].children].map((element) => element.textContent)};
}

describe('the text of a frame', () => {
    afterEach(() => {
        document.body.replaceChildren();
    });

    const texts: [name: string, text: string][] = [
        ['a token', '0123456789abcdef'.repeat(313)],
        ['emails in one block', Array.from({length: 300}, (_, index) => `ana.kovac${index}@example.com`).join(';')],
        ['a Chinese text', '\u4e2d\u6587'.repeat(12_000)],
        ['an Arabic text', '\u0645\u0631\u062d\u0628\u0627 '.repeat(10_000)],
        ['a Hindi text', '\u0928\u092e\u0938\u094d\u0924\u0947 '.repeat(10_000)],
        ['a Thai text', '\u0e2a\u0e27\u0e31\u0e2a\u0e14\u0e35 '.repeat(10_000)],
        ['Hebrew with digits', '\u05d01'.repeat(5000)],
        ['direction controls', '\u202bab\u202c\u2067cd\u2069\u200f\u200e\u061c'.repeat(200)],
        ['private characters', '\ue000\uf8ff\u{f0000}'.repeat(2000)],
        ['emoji', '\u{1f469}\u200d\u{1f4bb}\u2764\ufe0f'.repeat(2000)],
        ['tabs', 'a\t'.repeat(30_000)],
        ['break characters of the app', 'a\u200bb\u200ac\u00ad'.repeat(2000)],
        ['half characters', 'a\ud83d b\ude00'],
        ['a long text with spaces', 'word '.repeat(40_000)],
    ];

    it.each(texts)('draws %s as the app sent it', (name, text) => {
        const frame = drawTexts([text, text]);

        expect(frame.readTexts().every((shownText) => shownText === text)).toBe(true);
        expect(frame.messages).toEqual([]);
        expect(frame.root.attributes).toHaveLength(0);
    });

    it.each(texts)('holds %s in a field and sends it back', (name, text) => {
        const frame = createTestRenderer();

        const area = frame.drawElement('textarea', {placeholder: text, value: text}) as HTMLTextAreaElement;

        expect(area.value === text).toBe(true);
        expect(area.placeholder === text).toBe(true);
        expect(frame.renderer.readTarget(frame.renderer.findElement(area)!).value === text).toBe(true);
    });

    it('holds a whole value over a screen full of text', () => {
        const frame = drawTexts(Array.from({length: 200}, () => 'text '.repeat(400)));

        expect(frame.drawElement('input', {value: 'b'.repeat(399)}, 1000)).toHaveValue('b'.repeat(399));
        expect(frame.messages).toEqual([]);
    });

    describe('without a space', () => {
        it(`draws ${LIMIT} characters and a note in place of more`, () => {
            const frame = drawTexts(['a'.repeat(LIMIT), 'b'.repeat(LIMIT + 1), 'c']);

            expect(frame.readTexts()).toEqual(['a'.repeat(LIMIT), NOTE, 'c']);
            expect(frame.getErrors()).toHaveLength(1);
            expect(frame.getBudgets()).toEqual([]);
        });

        it('counts over neighboring texts and inline elements', () => {
            const half = 'a'.repeat(LIMIT / 2);

            expect(drawParts([half, half, 'b', 'c d', half]).readTexts()).toEqual([half, half, NOTE, 'c d', half]);
        });

        it('counts in the order of the document, not of the operations', () => {
            const frame = drawParts(['a'.repeat(LIMIT), 'b'.repeat(LIMIT)]);

            frame.draw([
                ['createText', 100, ' '],
                ['insertBefore', 1, 100, 4],
            ]);

            expect(frame.root.textContent).toBe(`${'a'.repeat(LIMIT)} ${'b'.repeat(LIMIT)}`);
        });

        it('starts again after a space, a line break and a block', () => {
            const text = 'a'.repeat(LIMIT - 1);

            expect(drawParts([`${text} `, text]).readTexts()).toEqual([`${text} `, text]);
            expect(drawParts([text, text], {}, 'p').readTexts()).toEqual([text, text]);

            const frame = drawParts([text, text]);

            frame.draw([
                ['create', 100, 'br'],
                ['insertBefore', 1, 100, 4],
            ]);

            expect(frame.root.textContent).toBe(text + text);
        });

        it.each(['contents', 'inline'])('counts over blocks that are shown as %s, also when they change', (display) => {
            const text = 'a'.repeat(LIMIT - 1);

            const frame = drawParts([text, text], {display}, 'div');

            expect(frame.readTexts()).toEqual([text, NOTE]);

            frame.draw([['attributes', 4, {}]]);

            expect(frame.readTexts()).toEqual([text, text]);

            frame.draw([['attributes', 4, {style: {display}}]]);

            expect(frame.readTexts()).toEqual([text, NOTE]);
        });

        const long = 'a'.repeat(LIMIT - 1);

        const drawInParent = (parentAttributes: object, style: object = {}, parentTag = 'div') => {
            const frame = drawParts([long, long], style);

            frame.draw([
                ['create', 100, parentTag],
                ['attributes', 100, parentAttributes],
                ['append', 100, 2],
                ['append', 100, 4],
                ['append', 1, 100],
            ]);

            return {
                ...frame,
                readTexts: () => [...frame.root.querySelectorAll('span')].map((element) => element.textContent),
            };
        };

        it.each(['flex', 'grid', 'inline-flex', 'inline-grid', 'GRID'])(
            'starts again in each inline element of a parent shown as %s, also when that changes',
            (display) => {
                const frame = drawInParent({style: {display}});

                expect(frame.readTexts()).toEqual([long, long]);

                frame.draw([['attributes', 100, {}]]);

                expect(frame.readTexts()).toEqual([long, NOTE]);

                frame.draw([['attributes', 100, {style: {display}}]]);

                expect(frame.readTexts()).toEqual([long, long]);
            }
        );

        it.each(
            'app-backdrop app-card app-checkbox app-columns app-dialog app-field app-page app-row app-stack app-tabs'.split(
                ' '
            )
        )('starts again in each inline element of an %s, also when the class changes', (className) => {
            const frame = drawInParent({className});

            expect(frame.readTexts()).toEqual([long, long]);

            frame.draw([['attributes', 100, {className: 'app-muted'}]]);

            expect(frame.readTexts()).toEqual([long, NOTE]);

            frame.draw([['attributes', 100, {className: `app-muted ${className}`}]]);

            expect(frame.readTexts()).toEqual([long, long]);

            frame.draw([['attributes', 100, {className, style: {display: 'block'}}]]);

            expect(frame.readTexts()).toEqual([long, NOTE]);
        });

        it('starts again in each inline element of the header of a page, card or dialog', () => {
            const frame = drawInParent({}, {}, 'header');

            expect(frame.readTexts()).toEqual([long, NOTE]);

            for (const className of ['app-page', 'app-card', 'app-dialog']) {
                frame.draw([['attributes', 1, {className}]]);

                expect(frame.readTexts()).toEqual([long, long]);

                frame.draw([['attributes', 1, {className: 'app-stack'}]]);

                expect(frame.readTexts()).toEqual([long, NOTE]);
            }
        });

        it.each(['block', 'flex', 'grid', 'inline-block', 'inline-flex', 'inline-grid', 'list-item', 'table-cell'])(
            'starts again in an inline element that is shown as %s, also when that changes',
            (display) => {
                const frame = drawParts([long, long], {display});

                expect(frame.readTexts()).toEqual([long, long]);

                frame.draw([['attributes', 4, {}]]);

                expect(frame.readTexts()).toEqual([long, long]);

                frame.draw([['attributes', 2, {}]]);

                expect(frame.readTexts()).toEqual([long, NOTE]);

                frame.draw([['attributes', 4, {className: 'app-badge'}]]);

                expect(frame.readTexts()).toEqual([long, long]);
            }
        );

        it('decides again when an element moves to another parent', () => {
            const frame = drawInParent({className: 'app-stack'});

            frame.draw([
                ['append', 1, 2],
                ['append', 1, 4],
            ]);

            expect(frame.readTexts()).toEqual([long, NOTE]);

            frame.draw([
                ['append', 100, 2],
                ['append', 100, 4],
            ]);

            expect(frame.readTexts()).toEqual([long, long]);
        });

        it('looks through contents for the parent that lays out its children', () => {
            const frame = drawInParent({style: {display: 'contents'}});

            expect(frame.readTexts()).toEqual([long, NOTE]);

            frame.draw([['attributes', 1, {className: 'app-row'}]]);

            expect(frame.readTexts()).toEqual([long, long]);
        });

        it.each([{hidden: true}, {style: {display: 'none'}}])('counts on behind an element with %o', (attributes) => {
            const frame = drawParts([long, 'b', long]);

            for (const className of ['', 'app-stack']) {
                frame.draw([
                    ['attributes', 1, {className}],
                    ['attributes', 2, {style: {display: 'contents'}}],
                    ['attributes', 4, attributes],
                    ['attributes', 6, {style: {display: 'contents'}}],
                ]);

                expect(frame.readTexts()).toEqual([long, 'b', NOTE]);
            }
        });

        it.each(['flex flex', 'block list-item'])('trusts no display of several words, such as %s', (display) => {
            expect(drawParts([long, long], {display}).readTexts()).toEqual([long, NOTE]);
            expect(drawInParent({className: 'app-stack', style: {display}}).readTexts()).toEqual([long, NOTE]);
        });

        it('counts in details, which never lays out its children itself', () => {
            expect(drawInParent({open: true, style: {display: 'flex'}}, {}, 'details').readTexts()).toEqual([
                long,
                NOTE,
            ]);
        });

        it('knows the display of every class in the order of the stylesheet', () => {
            const stylesheet = readFileSync(path.join(import.meta.dirname, '../frame.css'), 'utf8');

            const displays = [...stylesheet.matchAll(/^\.(app-[a-z-]+) \{[^}]*?\bdisplay: ([a-z-]+)/gm)].map(
                ([, className, display]) => [className, display]
            );

            expect(displays).toEqual(CLASS_DISPLAYS);
            expect(
                stylesheet.replace(/^\.(?:chart|file-field|icon)[^{]*\{[^}]*\}/gm, '').match(/\bdisplay:/g)
            ).toHaveLength(CLASS_DISPLAYS.length + 1);
        });

        it.each(['select', 'textarea'])('never puts the note in the value of an element %s', (tag) => {
            const text = 'a'.repeat(9000);

            const frame = drawParts(
                [text, text, text, text],
                {display: 'inline'},
                tag === 'select' ? 'option' : 'span'
            );

            frame.draw([
                ['create', 100, tag],
                ...[2, 4, 6, 8].map((nodeId): TextOperationType => [
                    'append',
                    100,
                    tag === 'select' ? nodeId : nodeId + 1,
                ]),
                ['append', 1, 100],
            ]);

            expect([...frame.root.querySelector(tag)!.childNodes].map((node) => node.textContent)).toEqual([
                text,
                text,
                text,
                text,
            ]);
        });

        it('counts options outside a list as other texts', () => {
            const text = 'a'.repeat(9000);

            expect(drawParts([text, text, text, text], {display: 'inline'}, 'option').readTexts()).toEqual([
                text,
                text,
                text,
                NOTE,
            ]);
        });

        it('shows the whole text when a replaced one moves into a field', () => {
            const frame = drawTexts(['a'.repeat(LIMIT + 1)]);

            expect(frame.readTexts()).toEqual([NOTE]);

            frame.draw([
                ['create', 10, 'textarea'],
                ['append', 10, 2],
                ['append', 0, 10],
            ]);

            expect(frame.root.querySelector('textarea')).toHaveValue('a'.repeat(LIMIT + 1));
        });

        it('shows every text again as soon as it fits', () => {
            const fullText = 'a'.repeat(LIMIT);

            const others = Array.from({length: 900}, (_, index) => `b${index}`);

            const frame = drawParts([fullText, fullText, fullText, fullText, ...others]);

            expect(frame.readTexts()).toEqual([fullText, NOTE, fullText, NOTE, ...others]);

            frame.draw([
                ['setText', 3, `${fullText} `],
                ['setText', 5, `${fullText} `],
                ['setText', 7, `${fullText} `],
            ]);

            expect(frame.readTexts()).toEqual([
                `${fullText} `,
                `${fullText} `,
                `${fullText} `,
                fullText,
                NOTE,
                ...others.slice(1),
            ]);

            frame.draw([['remove', 8]]);

            expect(frame.readTexts()).toEqual([`${fullText} `, `${fullText} `, `${fullText} `, ...others]);
        });

        it('shows a text that replaces the note', () => {
            const frame = drawTexts(['a'.repeat(LIMIT + 1)]);

            frame.draw([['setText', 2, 'short']]);

            expect(frame.readTexts()).toEqual(['short']);

            frame.draw([['setText', 2, 'b'.repeat(LIMIT + 1)]]);

            expect(frame.readTexts()).toEqual([NOTE]);
        });
    });

    describe('above the limits of the frame', () => {
        it('ends the app at more than 500,000 characters in any script', () => {
            for (const character of ['a ', '\u0627 ', '\u4e2d ']) {
                const frame = drawTexts(Array.from({length: 5}, () => character.repeat(50_000)));

                expect(frame.getBudgets()).toEqual([]);

                frame.draw(createBlocks(['x'], 100));

                expect(frame.getBudgets()).toEqual(['text']);
            }
        });

        it('ends the app at more than 5,000 different characters above U+FFFF', () => {
            const createText = (count: number, first: number) =>
                Array.from({length: count}, (_, index) => `${String.fromCodePoint(first + index)} `).join('');

            const frame = drawTexts([createText(4999, 0x20000), createText(4999, 0x20000)]);

            frame.drawElement('input', {value: '\u{1f600}'}, 100);

            expect(frame.messages).toEqual([]);

            frame.drawElement('input', {value: '\u{1f601}'}, 101);

            expect(frame.getBudgets()).toEqual(['text']);
        });

        it('ends the app at an option with more than 10,000 characters', () => {
            const frame = drawTexts(['a'.repeat(6000)], 'option');

            frame.draw([
                ['create', 10, 'span'],
                ['createText', 11, 'b'.repeat(4000)],
                ['append', 10, 11],
                ['append', 1, 10],
            ]);

            expect(frame.root.textContent).toHaveLength(10_000);
            expect(frame.getBudgets()).toEqual([]);

            frame.draw([['setText', 11, 'b'.repeat(4001)]]);

            expect(frame.getBudgets()).toEqual(['text']);
        });
    });
});

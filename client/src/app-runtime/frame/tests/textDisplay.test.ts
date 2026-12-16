import {afterEach, describe, expect, it} from 'vitest';

import {createTestRenderer} from './testRenderer';

type TextOperationType = [name: string, ...values: unknown[]];

const DIRECTION_BREAK = '\u200a';
const LINE_BREAK = '\u200b';

const longWords = (length: number) => 'word '.repeat(length / 5);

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

function countCharacters(frame: {root: HTMLElement}, pattern: RegExp) {
    return (frame.root.textContent.match(pattern) || []).length;
}

describe('the text of a frame', () => {
    afterEach(() => {
        document.body.replaceChildren();
    });

    describe('in one block', () => {
        it('shows a log of 20,000 characters whole', () => {
            const {getErrors, readTexts} = drawTexts([longWords(20_000)]);

            expect(readTexts()).toEqual([longWords(20_000)]);
            expect(getErrors()).toEqual([]);
        });

        it('cuts a text after 25,000 characters and goes on', () => {
            const frame = drawTexts([longWords(30_000), 'next']);

            expect(frame.readTexts()).toEqual([longWords(25_000), 'next']);
            expect(frame.getErrors()).toHaveLength(1);
            expect(frame.getBudgets()).toEqual([]);
        });

        it('counts neighboring texts and inline elements together, not single texts', () => {
            const frame = createTestRenderer();

            frame.draw([
                ['create', 1, 'div'],
                ['append', 0, 1],
                ['createText', 2, longWords(10_000)],
                ['append', 1, 2],
                ['create', 3, 'strong'],
                ['create', 4, 'span'],
                ['createText', 5, longWords(10_000)],
                ['append', 4, 5],
                ['append', 3, 4],
                ['append', 1, 3],
                ['createText', 6, longWords(10_000)],
                ['append', 1, 6],
                ['create', 7, 'p'],
                ['createText', 8, longWords(10_000)],
                ['append', 7, 8],
                ['append', 1, 7],
            ]);

            expect(frame.root.querySelector('strong')?.textContent).toHaveLength(10_000);
            expect(frame.root.querySelector('p')?.textContent).toHaveLength(10_000);
            expect(frame.root.textContent).toHaveLength(35_000);
        });

        it('counts again when a text changes or an inline element moves in', () => {
            const frame = drawTexts([longWords(20_000), 'x']);

            frame.draw([
                ['create', 11, 'span'],
                ['createText', 12, longWords(20_000)],
                ['append', 11, 12],
                ['append', 3, 11],
            ]);

            expect(frame.root.textContent).toHaveLength(40_001);

            frame.draw([['append', 1, 11]]);

            expect(frame.readTexts().map((text) => text.length)).toEqual([25_000, 1]);

            frame.draw([['setText', 2, 'short']]);

            expect(frame.readTexts()[0]).toHaveLength(20_005);
        });

        it('leaves out a text inside more than 10 inline elements', () => {
            const frame = createTestRenderer();

            const drawNested = (depth: number, firstId: number) =>
                frame.draw([
                    ...Array.from({length: depth}, (_, index): TextOperationType[] => [
                        ['create', firstId + index, 'span'],
                        ['append', index === 0 ? 0 : firstId + index - 1, firstId + index],
                    ]).flat(),
                    ['createText', firstId + depth, `depth ${depth}`],
                    ['append', firstId + depth - 1, firstId + depth],
                ]);

            drawNested(10, 1);
            drawNested(11, 100);

            expect(frame.root.textContent).toBe('depth 10');
            expect(frame.getErrors()).toHaveLength(1);
        });
    });

    describe('without spaces', () => {
        it('lets a text break after every 1,000 characters', () => {
            const {getErrors, readTexts} = drawTexts(['a'.repeat(2500)]);

            expect(
                readTexts()[0]
                    .split(LINE_BREAK)
                    .map((part) => part.length)
            ).toEqual([1000, 1000, 500]);
            expect(getErrors()).toEqual([]);
        });

        it('leaves words, lines and the text of an option as they are', () => {
            const texts = ['one two\nthree', 'a'.repeat(1000), `${'a'.repeat(900)} ${'b'.repeat(900)}`];

            expect(drawTexts(texts).readTexts()).toEqual(texts);
            expect(drawTexts(['a'.repeat(2500)], 'option').readTexts()).toEqual(['a'.repeat(2500)]);
        });

        it('lets texts break between each other when many of them touch', () => {
            const frame = createTestRenderer();

            frame.draw(
                Array.from({length: 1000}, (_, index): TextOperationType[] => [
                    ['createText', index + 1, 'abcdefghij'],
                    ['append', 0, index + 1],
                ]).flat()
            );

            const parts = frame.root.textContent.split(LINE_BREAK).filter(Boolean);

            expect(parts.join('')).toBe('abcdefghij'.repeat(1000));
            expect(Math.max(...parts.map((part) => part.length))).toBeLessThanOrEqual(5000);
        });

        it.each([
            ['Latin and Hebrew', 'a\u05d0'],
            ['Hebrew and digits', '\u05d01'],
        ])('lets %s without spaces break and cuts nothing', (name, pair) => {
            const {getErrors, readTexts} = drawTexts([pair.repeat(500)]);

            const parts = readTexts()[0].split(DIRECTION_BREAK);

            expect(parts.join('')).toBe(pair.repeat(500));
            expect(Math.max(...parts.map((part) => part.length))).toBeLessThanOrEqual(60);
            expect(getErrors()).toEqual([]);
        });

        it('counts digits as soon as something runs from right to left', () => {
            const frame = drawTexts(['1!'.repeat(500)]);

            expect(frame.readTexts()).toEqual(['1!'.repeat(500)]);

            frame.draw([['attributes', 1, {dir: 'rtl'}]]);

            expect(frame.readTexts()[0].split(DIRECTION_BREAK).length).toBeGreaterThan(10);
        });

        it('lets a text with nothing but marks break', () => {
            const parts = drawTexts(['\u0301'.repeat(2000)])
                .readTexts()[0]
                .split(LINE_BREAK);

            expect(Math.max(...parts.map((part) => part.length))).toBeLessThanOrEqual(110);
        });

        it('does not part a character from its marks', () => {
            const text = 'e\u0301'.repeat(500);

            expect(drawTexts([text]).readTexts()[0]).not.toMatch(/\u200b\u0301/);
        });

        it('keeps dates, times and amounts whole', () => {
            const text = '\u05d0 2026-12-16 10:30:15 1,234,567.89 +385/1/234';

            expect(drawTexts([text]).readTexts()).toEqual([text]);
        });
    });

    describe('together', () => {
        it('shows 250,000 characters and cuts what is above', () => {
            const frame = drawTexts(Array.from({length: 11}, () => longWords(24_000)));

            expect(frame.root.textContent).toHaveLength(250_000);
            expect(frame.getBudgets()).toEqual([]);
        });

        it.each([
            ['Chinese', '\u4e2d', 100_000],
            ['Korean', '\ud55c', 100_000],
            ['emoji', '\u{1f600}', 100_000],
            ['Arabic', '\u0627', 25_000],
            ['Hindi', '\u0915', 25_000],
        ])('shows 20,000 characters of %s in one block and only so many together', (name, character, maximum) => {
            const text = character.repeat(20_000 / character.length);

            const frame = drawTexts(Array.from({length: 12}, () => text));

            const count = [...frame.root.textContent.replaceAll(LINE_BREAK, '')].length;

            expect(frame.readTexts()[0].replaceAll(LINE_BREAK, '')).toBe(text);
            expect(count).toBe(maximum);
        });

        it('gives the room of removed texts to new ones in the same message', () => {
            const frame = drawTexts(Array.from({length: 10}, () => longWords(25_000)));

            const texts = Array.from({length: 10}, () => 'next '.repeat(5000));

            frame.draw([
                ...createBlocks(texts.slice(0, 5), 101),
                ...Array.from({length: 10}, (_, index): TextOperationType => ['remove', 2 * index + 1]),
                ...createBlocks(texts.slice(5), 201),
            ]);

            expect(frame.readTexts()).toEqual(texts);
            expect(frame.getErrors()).toEqual([]);
        });

        it('shows a cut text whole once there is room', () => {
            const frame = drawTexts(Array.from({length: 11}, () => longWords(25_000)));

            expect(frame.readTexts()[10]).toBe('');

            frame.draw([['remove', 1]]);

            expect(frame.readTexts()[9]).toBe(longWords(25_000));
        });

        it('counts the values and the placeholders of fields', () => {
            const frame = createTestRenderer();

            frame.draw(
                Array.from({length: 3}, (_, index): TextOperationType[] => [
                    ['create', index + 1, 'textarea'],
                    ['attributes', index + 1, {placeholder: 'p'.repeat(500), value: longWords(99_000)}],
                    ['append', 0, index + 1],
                ]).flat()
            );

            const areas = [...frame.root.querySelectorAll('textarea')];

            expect(areas.map((area) => area.value.length + area.placeholder.length)).toEqual([99_500, 99_500, 51_000]);
        });

        it('changes nothing in the value of a field', () => {
            const value = 'a'.repeat(5000) + '\u05d0a'.repeat(50);

            const frame = createTestRenderer();

            const area = frame.drawElement('textarea', {value}) as HTMLTextAreaElement;

            expect(area.value).toBe(value);
            expect(frame.getErrors()).toEqual([]);
        });
    });

    describe('with special characters', () => {
        it.each([
            ['rare characters', 'Extension B', 0x20000, 1000],
            ['rare characters', 'old scripts', 0x10000, 1000],
            ['private characters', 'the private area', 0xe000, 1000],
        ])('shows at most 1,000 %s of %s', (name, place, firstCode, maximum) => {
            const text = Array.from({length: 3000}, (_, index) => String.fromCodePoint(firstCode + index)).join('');

            const frame = drawTexts([text.slice(0, text.length / 2), text.slice(text.length / 2)]);

            expect(countCharacters(frame, /\ufffd/g)).toBe(3000 - maximum);
            expect(frame.getErrors()).toHaveLength(1);
        });

        it.each([
            ['direction controls', '\u202b', 0],
            ['direction isolates', '\u2067', 0],
            ['direction marks', '\u200f', 100],
            ['variation selectors', '\ufe0f', 1000],
        ])('shows at most so many %s', (name, character, maximum) => {
            const frame = drawTexts([`a ${character}`.repeat(1500)]);

            expect(countCharacters(frame, new RegExp(character, 'g'))).toBe(maximum);
            expect(countCharacters(frame, /a/g)).toBe(1500);
            expect(frame.getErrors()).toHaveLength(1);
        });

        it('cuts texts that change between scripts more than 15,000 times', () => {
            const frame = drawTexts(Array.from({length: 4}, () => 'a \u4e2d '.repeat(5000)));

            expect(countCharacters(frame, /[a\u4e2d]/g)).toBeLessThanOrEqual(15_010);
            expect(frame.getErrors()).toHaveLength(1);
        });

        it('stops breaking words while there is much text in scripts that are shaped', () => {
            const frame = drawTexts(['\u0627\u0628 '.repeat(2400)]);

            expect(frame.root.className).toBe('');

            frame.draw(createBlocks(['\u0627\u0628 '.repeat(200)], 101));

            expect(frame.root.className).toBe('app-whole-words');

            frame.draw([['remove', 101]]);

            expect(frame.root.className).toBe('');
        });

        it('stops breaking words above 100,000 characters', () => {
            const frame = drawTexts(Array.from({length: 4}, () => longWords(25_000)));

            expect(frame.root.className).toBe('');

            frame.draw(createBlocks(['x'], 101));

            expect(frame.root.className).toBe('app-whole-words');
        });

        it('draws tabs above 20,000 as spaces', () => {
            const frame = drawTexts(Array.from({length: 3}, () => 'a\t'.repeat(10_000)));

            expect(countCharacters(frame, /\t/g)).toBe(20_000);
            expect(countCharacters(frame, /a /g)).toBe(10_000);
        });

        it('replaces halves of characters', () => {
            expect(drawTexts(['a\ud800b']).readTexts()).toEqual(['a\ufffdb']);
        });
    });

    it('leaves out texts in more than 200 different fonts', () => {
        const frame = drawTexts(Array.from({length: 300}, () => 'x'));

        expect(frame.root.textContent).toHaveLength(300);

        frame.draw(
            Array.from({length: 300}, (_, index) => [
                'attributes',
                2 * index + 1,
                {style: {fontSize: `${(index + 100) / 10}px`}},
            ])
        );

        expect(frame.root.textContent).toHaveLength(200);
        expect(frame.getErrors()).toHaveLength(1);

        frame.draw(Array.from({length: 300}, (_, index) => ['attributes', 2 * index + 1, {style: {fontSize: 12}}]));

        expect(frame.root.textContent).toHaveLength(300);
    });
});

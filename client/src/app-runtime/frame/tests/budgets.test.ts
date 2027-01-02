import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {MAXIMUMS, createAllowance, createBudgets, createRateLimit} from '../budgets';
import {createTestChart} from '../charts/tests/testCharts';
import {installTestResizeObserver} from '../charts/tests/testResizeObserver';
import {createTestRenderer} from './testRenderer';

import type {BudgetType} from '../frameProtocol';

const STYLE_NAMES = Array.from({length: 60}, (_, index) => `refused${index}`);

describe('budgets', () => {
    beforeEach(() => {
        vi.useFakeTimers({toFake: ['performance']});
    });

    afterEach(() => {
        vi.useRealTimers();

        document.body.replaceChildren();
    });

    it('allows the maximum in any second and nothing above it', () => {
        const limit = createRateLimit(3);

        expect([limit(), limit()]).toEqual([true, true]);

        vi.advanceTimersByTime(900);

        expect([limit(), limit()]).toEqual([true, false]);

        vi.advanceTimersByTime(101);

        expect([limit(), limit()]).toEqual([true, true]);
        expect(limit()).toBe(false);
    });

    it('counts amounts and refuses one that is too large by itself', () => {
        const limit = createRateLimit(10);

        expect(limit(11)).toBe(false);
        expect(limit(4)).toBe(true);
        expect(limit(6)).toBe(true);
        expect(limit(1)).toBe(false);
    });

    it('saves up an allowance while it is not used and never more than the maximum', () => {
        const takeFromAllowance = createAllowance(10, 30);

        expect(takeFromAllowance(30)).toBe(true);
        expect(takeFromAllowance(1)).toBe(false);

        vi.advanceTimersByTime(500);

        expect(takeFromAllowance(5)).toBe(true);
        expect(takeFromAllowance(1)).toBe(false);

        vi.advanceTimersByTime(60_000);

        expect(takeFromAllowance(31)).toBe(false);
        expect(takeFromAllowance(30)).toBe(true);
    });

    it('gives back what is released', () => {
        const exceeded: BudgetType[] = [];

        const budgets = createBudgets((budget) => exceeded.push(budget));

        expect(budgets.reserve('elements', MAXIMUMS.elements)).toBe(true);

        budgets.reserve('elements', -1);

        expect(budgets.reserve('elements', 1)).toBe(true);
        expect(exceeded).toEqual([]);
        expect(budgets.reserve('elements', 1)).toBe(false);
        expect(exceeded).toEqual(['elements']);
    });

    it('reports only the first budget that is exceeded', () => {
        const exceeded: BudgetType[] = [];

        const budgets = createBudgets((budget) => exceeded.push(budget));

        expect(budgets.takeOperations(MAXIMUMS.operations + 1)).toBe(false);
        expect(budgets.reserve('text', MAXIMUMS.text + 1)).toBe(false);
        expect(budgets.work(MAXIMUMS.work + 1)).toBe(false);
        expect(exceeded).toEqual(['operations']);
        expect(budgets.isExceeded()).toBe(true);
    });

    describe('in the renderer', () => {
        const createElements = (count: number, firstId = 1) =>
            Array.from({length: count}, (_, index) => ['create', firstId + index, 'div']);

        it('draws 5,000 operations and ends at 5,001 without applying one of them', () => {
            const frame = createTestRenderer();

            frame.draw([['create', 1, 'p'], ['append', 0, 1], ...Array(4998).fill(['append', 0, 1])]);

            expect(frame.messages).toEqual([]);

            frame.draw([['create', 2, 'b'], ['append', 0, 2], ...Array(4999).fill(['append', 0, 1])]);

            expect(frame.messages).toEqual([{budget: 'operations', kind: 'budgetExceeded', version: 1}]);
            expect(frame.root.querySelector('b')).toBeNull();
        });

        it('does not look at the operations of a list that is too long', () => {
            const frame = createTestRenderer();

            const operations: unknown[] = [];

            operations.length = 4_000_000_000;

            frame.draw(operations);

            expect(frame.getBudgets()).toEqual(['operations']);
        });

        it('holds 5,000 elements and ends at 5,001', () => {
            const frame = createTestRenderer();

            frame.draw(createElements(4000));
            frame.draw(createElements(1000, 4001));

            expect(frame.messages).toEqual([]);

            frame.draw(createElements(1, 5001));

            expect(frame.getBudgets()).toEqual(['elements']);
        });

        it('counts only elements that are still there', () => {
            const frame = createTestRenderer();

            for (let round = 0; round < 4; round++) {
                const firstId = round * 2000 + 1;

                const children = Array.from({length: 1999}, (_, index) => ['append', firstId, firstId + index + 1]);

                frame.draw([...createElements(2000, firstId), ...children, ['append', 0, firstId]]);
                frame.draw([['remove', firstId]]);
            }

            expect(frame.messages).toEqual([]);
            expect(frame.root.childNodes).toHaveLength(0);
        });

        it('bounds text nodes apart from elements', () => {
            const frame = createTestRenderer();

            const createTexts = (count: number, firstId: number) =>
                Array.from({length: count}, (_, index) => ['createText', firstId + index, 'a']);

            frame.draw(createTexts(5000, 1));
            frame.draw(createTexts(5000, 5001));

            expect(frame.messages).toEqual([]);

            frame.draw(createTexts(1, 10_001));

            expect(frame.getBudgets()).toEqual(['textNodes']);
        });

        it('charges the comparison of every option in a controlled list', () => {
            const frame = createTestRenderer();

            frame.draw([
                ['create', 1, 'select'],
                ['attributes', 1, {multiple: true, value: ['missing']}],
                ['append', 0, 1],
            ]);

            for (const firstId of [100, 1100, 2100, 3100]) {
                frame.draw(
                    Array.from({length: 1000}, (_, index) => [
                        ['create', firstId + index, 'option'],
                        ['append', 1, firstId + index],
                    ]).flat()
                );
            }

            for (let count = 0; count < 290 && frame.getBudgets().length === 0; count++) {
                frame.draw([['attributes', 1, {multiple: true, value: [`missing ${count}`]}]]);
            }

            expect(frame.getBudgets()).toEqual(['work']);
        });

        it.each(['value', 'defaultValue'])('charges the text of the options in a list with a %s', (name) => {
            const frame = createTestRenderer();

            frame.draw([
                ['create', 1, 'optgroup'],
                ...Array.from({length: 40}, (_, index) => [
                    ['create', index + 1000, 'option'],
                    ['createText', index + 2000, ' a'.repeat(5000)],
                    ['append', index + 1000, index + 2000],
                    ['append', 1, index + 1000],
                ]).flat(),
            ]);

            for (let count = 0; count < 280 && frame.getBudgets().length === 0; count++) {
                const listId = count + 10;

                frame.draw([
                    ['create', listId, 'select'],
                    ['attributes', listId, {multiple: true, [name]: ['missing']}],
                    ['append', listId, 1],
                    ['append', 0, listId],
                ]);
            }

            expect(frame.getBudgets()).toEqual(['work']);
        });

        it('does not compare a controlled list again when nothing has changed', () => {
            const readOption = vi.spyOn(HTMLOptionElement.prototype, 'value', 'get');

            const frame = createTestRenderer();

            frame.draw([
                ['create', 1, 'select'],
                ['attributes', 1, {multiple: true, value: ['a']}],
                ['create', 2, 'option'],
                ['createText', 3, 'a'],
                ['append', 2, 3],
                ['append', 1, 2],
                ['append', 0, 1],
            ]);

            const readCount = readOption.mock.calls.length;

            for (let count = 0; count < 100; count++) {
                frame.draw([]);
            }

            expect(readCount).toBeGreaterThan(0);
            expect(readOption.mock.calls).toHaveLength(readCount);

            frame.draw([['setText', 3, 'b']]);

            expect(readOption.mock.calls.length).toBeGreaterThan(readCount);

            readOption.mockRestore();
        });

        it.each([
            ['styles', {style: Object.fromEntries(STYLE_NAMES.map((name) => [name, 'x'.repeat(200)]))}],
            ['attributes', Object.fromEntries(STYLE_NAMES.map((name) => [name, 'x'.repeat(200)]))],
            ['long names', {['x'.repeat(100_000)]: 1}],
        ])('charges refused %s before it translates them', (name, attributes) => {
            const frame = createTestRenderer();

            const readKeys = vi.spyOn(Object, 'keys');

            frame.draw([['create', 1, 'p'], ['append', 0, 1], ...Array(4998).fill(['attributes', 1, attributes])]);

            const translationCount = readKeys.mock.calls.length;

            readKeys.mockRestore();

            expect(frame.getBudgets()).toEqual(['work']);
            expect(translationCount).toBeLessThan(4000);
        });

        it('charges the length of the texts it writes', () => {
            const frame = createTestRenderer();

            frame.draw([
                ['createText', 1, ''],
                ['append', 0, 1],
            ]);

            let count = 0;

            while (count < 290 && frame.getBudgets().length === 0) {
                frame.draw([['setText', 1, `${count++} ${'a '.repeat(49_000)}`]]);
            }

            expect(frame.getBudgets()).toEqual(['work']);
            expect(count).toBeLessThan(150);
        });

        it('charges every operation, also one that fails', () => {
            const frame = createTestRenderer();

            for (let count = 0; count < 290 && frame.getBudgets().length === 0; count++) {
                frame.draw(Array(5000).fill(['append', 0, 1]));
            }

            expect(frame.getBudgets()).toEqual(['work']);
        });

        it.each(['value', 'defaultValue'])('charges the length of a list in %s before it walks it', (name) => {
            const frame = createTestRenderer();

            let readCount = 0;

            const list = new Proxy(new Array(4_000_000_000), {
                has: () => {
                    if (++readCount > 10) {
                        throw new Error('The list was walked.');
                    }

                    return false;
                },
            });

            const operations = [
                ['create', 1, 'select'],
                ['attributes', 1, {[name]: list}],
            ];

            frame.renderer.apply({acknowledgedSequence: 0, kind: 'ui', operations, version: 1} as never);

            expect(readCount).toBe(0);
            expect(frame.getBudgets()).toEqual(['work']);
        });

        it('bounds the columns that all parts of grids span together', () => {
            const frame = createTestRenderer();

            frame.draw(
                Array.from({length: 400}, (_, index) => [
                    ['create', index + 1, 'div'],
                    ['attributes', index + 1, {style: {gridColumn: 'span 60'}}],
                    ['append', 0, index + 1],
                ]).flat()
            );

            expect(frame.root.querySelectorAll('[style]')).toHaveLength(333);
            expect(frame.getErrors()).toHaveLength(1);
            expect(frame.getBudgets()).toEqual([]);
        });

        it.each([
            ['attributes', (names: object) => names],
            ['style', (names: object) => ({style: names})],
        ])('walks and charges the names of shared %s once in a message', (name, createValues) => {
            const frame = createTestRenderer();

            let walkCount = 0;

            const names = new Proxy(Object.fromEntries(Array.from({length: 100_000}, (_, index) => [`n${index}`, 1])), {
                ownKeys: (target) => {
                    walkCount++;

                    return Reflect.ownKeys(target);
                },
            });

            const values = createValues(names);

            const operations = [['create', 1, 'p'], ...Array.from({length: 100}, () => ['attributes', 1, values])];

            const apply = () =>
                frame.renderer.apply({acknowledgedSequence: 0, kind: 'ui', operations, version: 1} as never);

            apply();

            expect(walkCount).toBe(1);
            expect(frame.getBudgets()).toEqual([]);

            for (let count = 0; count < 12; count++) {
                apply();
            }

            expect(frame.getBudgets()).toEqual(['work']);
        });

        it('bounds all text together, in nodes, attributes and fields', () => {
            const frame = createTestRenderer();

            const text = 'a'.repeat(100_000);

            frame.draw(Array.from({length: 4}, (_, index) => ['createText', index + 1, text]));
            frame.draw([
                ['create', 20, 'textarea'],
                ['attributes', 20, {value: text.slice(0, 99_000)}],
                ['setText', 1, text],
            ]);

            expect(frame.messages).toEqual([]);

            frame.draw([
                ['create', 21, 'p'],
                ['attributes', 21, {title: 'a'.repeat(1000)}],
                ['createText', 22, 'a'],
            ]);

            expect(frame.getBudgets()).toEqual(['text']);
        });

        it('takes 60 messages a second for as long as the app runs', () => {
            const frame = createTestRenderer();

            for (let second = 0; second < 600; second++) {
                for (let count = 0; count < 60; count++) {
                    frame.draw([]);
                }

                vi.advanceTimersByTime(1000);
            }

            expect(frame.messages).toEqual([]);
        });

        it('ends an app that goes on with 61 messages a second', () => {
            const frame = createTestRenderer();

            let seconds = 0;

            while (seconds < 600 && frame.getBudgets().length === 0) {
                for (let count = 0; count < 61; count++) {
                    frame.draw([]);
                }

                vi.advanceTimersByTime(1000);

                seconds++;
            }

            expect(frame.getBudgets()).toEqual(['messages']);
            expect(seconds).toBeGreaterThan(200);
            expect(seconds).toBeLessThan(310);
        });

        it('takes 300 messages at once after a stall and ends at 301', () => {
            const frame = createTestRenderer();

            for (let count = 0; count < 300; count++) {
                frame.draw([]);
            }

            vi.advanceTimersByTime(3_600_000);

            for (let count = 0; count < 300; count++) {
                frame.draw([]);
            }

            expect(frame.messages).toEqual([]);

            frame.draw([]);

            expect(frame.getBudgets()).toEqual(['messages']);
        });

        it('counts a message that is not valid', () => {
            const frame = createTestRenderer();

            for (let count = 0; count < 301; count++) {
                frame.renderer.apply(null as never);
            }

            expect(frame.getBudgets()).toEqual(['messages']);
        });

        it('ends a burst of 300 expensive messages by another budget', () => {
            const frame = createTestRenderer();

            let count = 0;

            while (count < 300 && frame.getBudgets().length === 0) {
                frame.draw(
                    Array.from({length: 2500}, (_, index) => [
                        ['create', count * 2500 + index + 1, 'div'],
                        ['remove', count * 2500 + index + 1],
                    ]).flat()
                );

                count++;
            }

            expect(frame.getBudgets()).toEqual(['work']);
            expect(count).toBeLessThan(50);
        });

        it('ends the app in the middle of a message when drawing takes too long', () => {
            const frame = createTestRenderer();

            let readCount = 0;

            const now = vi.spyOn(performance, 'now').mockImplementation(() => 100 * readCount++);

            frame.draw(createElements(1000));

            now.mockRestore();

            expect(frame.getBudgets()).toEqual(['time']);
            expect(readCount).toBeLessThan(200);
        });

        it('counts the time of many short messages together', () => {
            const frame = createTestRenderer();

            let time = 0;

            const now = vi.spyOn(performance, 'now').mockImplementation(() => (time += 50));

            for (let count = 0; count < 290; count++) {
                frame.draw([['unknown']]);
            }

            const budgets = frame.getBudgets();

            now.mockRestore();

            expect(budgets).toEqual(['time']);
        });

        it('ends an app after 4 seconds of work without a break', () => {
            const measure = vi.spyOn(Element.prototype, 'getBoundingClientRect').mockImplementation(() => {
                vi.advanceTimersByTime(100);

                return new DOMRect();
            });

            const frame = createTestRenderer();

            let count = 0;

            while (frame.getBudgets().length === 0 && count < 200) {
                frame.draw(createElements(1, ++count));
            }

            measure.mockRestore();

            expect(frame.getBudgets()).toEqual(['time']);
            expect(count).toBe(41);
        });

        it('counts the time of the layout', () => {
            let layoutTime = 800;

            const measure = vi.spyOn(Element.prototype, 'getBoundingClientRect').mockImplementation(() => {
                vi.advanceTimersByTime(layoutTime);

                return new DOMRect();
            });

            const frame = createTestRenderer();

            for (let count = 0; count < 20; count++) {
                frame.draw(createElements(1, count + 1));

                vi.advanceTimersByTime(10_000);
            }

            expect(frame.messages).toEqual([]);

            layoutTime = 400;

            for (let count = 0; count < 20; count++) {
                frame.draw(createElements(1, count + 101));
            }

            expect(frame.getBudgets()).toEqual(['time']);

            measure.mockRestore();
        });

        it('bounds the moving of large parts', () => {
            const frame = createTestRenderer();

            frame.draw([
                ...createElements(2400),
                ...Array.from({length: 2399}, (_, index) => ['append', 1, index + 2]),
                ['append', 0, 1],
            ]);

            const moves = Array(400).fill(['append', 0, 1]);

            frame.draw(moves);

            expect(frame.messages).toEqual([]);

            frame.draw(moves);

            expect(frame.getBudgets()).toEqual(['work']);
        });

        it('bounds the writing of attributes', () => {
            const frame = createTestRenderer();

            const attributes = Object.fromEntries(
                ['aria-label', 'aria-description', 'aria-valuetext', 'aria-placeholder', 'title'].map((name) => [
                    name,
                    'a',
                ])
            );

            frame.draw([['create', 1, 'p']]);

            for (let count = 0; count < 59 && frame.getBudgets().length === 0; count++) {
                frame.draw(Array(5000).fill(['attributes', 1, attributes]));
            }

            expect(frame.getBudgets()).toEqual(['work']);
        });

        describe('for the layout', () => {
            const nest = (depth: number, getAttributes: (level: number) => object, tag = 'div') =>
                Array.from({length: depth}, (_, index) => [
                    ['create', index + 1, tag],
                    ['attributes', index + 1, getAttributes(index)],
                    ['append', index, index + 1],
                ]).flat();

            it.each([
                ['grids', () => ({style: {display: 'grid'}})],
                ['grids in a line', () => ({style: {display: 'inline-grid'}})],
                ['flex boxes', () => ({style: {display: 'flex'}})],
                ['flex boxes in a line', () => ({style: {display: 'inline-flex'}})],
                ['tables and cells', (level: number) => ({style: {display: level % 2 ? 'table-cell' : 'table'}})],
                ['columns', () => ({className: 'app-columns'})],
                ['stacks', () => ({className: 'app-stack'})],
                ['parts that stick', () => ({style: {position: 'sticky'}})],
                ['percentages', () => ({style: {height: '50%'}})],
                ['calculated percentages', () => ({style: {width: 'calc(50% + 3px)'}})],
                ['sizes by content', () => ({style: {maxWidth: 'fit-content'}})],
            ])('ends an app that nests %s 60 deep', (name, getAttributes) => {
                const frame = createTestRenderer();

                frame.draw(nest(60, getAttributes));

                expect(frame.getBudgets()).toEqual(['layout']);
                expect(frame.getErrors()).toEqual([]);
            });

            it.each(['button', 'fieldset', 'header', 'table'])('ends an app that nests the tag %s 60 deep', (tag) => {
                const frame = createTestRenderer();

                frame.draw(nest(60, () => ({}), tag));

                expect(frame.getBudgets()).toEqual(['layout']);
            });

            it('lets plain parts nest 60 deep with thousands of parts in them', () => {
                const frame = createTestRenderer();

                frame.draw(nest(60, () => ({style: {overflow: 'auto', padding: 4}})));
                frame.draw(
                    Array.from({length: 2000}, (_, index) => [
                        ['create', index + 100, 'p'],
                        ['append', 60, index + 100],
                    ]).flat()
                );

                expect(frame.messages).toEqual([]);
            });

            it('counts what the innermost part holds', () => {
                const frame = createTestRenderer();

                frame.draw(nest(5, () => ({style: {display: 'grid'}})));

                expect(frame.messages).toEqual([]);

                frame.draw(
                    Array.from({length: 2000}, (_, index) => [
                        ['create', index + 100, 'p'],
                        ['append', 5, index + 100],
                    ]).flat()
                );

                expect(frame.getBudgets()).toEqual(['layout']);
            });

            it('counts long text as much as many parts', () => {
                const frame = createTestRenderer();

                frame.draw([
                    ...nest(5, () => ({style: {display: 'grid'}})),
                    ['createText', 100, ''],
                    ['append', 5, 100],
                ]);

                expect(frame.messages).toEqual([]);

                frame.draw([['setText', 100, 'a '.repeat(50_000)]]);

                expect(frame.getBudgets()).toEqual(['layout']);
            });

            it('counts again when a style changes and when a part moves', () => {
                const styled = createTestRenderer();

                styled.draw(nest(60, () => ({})));

                expect(styled.messages).toEqual([]);

                styled.draw(
                    Array.from({length: 60}, (_, index) => ['attributes', index + 1, {style: {display: 'grid'}}])
                );

                expect(styled.getBudgets()).toEqual(['layout']);

                const moved = createTestRenderer();

                const branches = Array.from({length: 6}, (_, branch) =>
                    Array.from({length: 3}, (_, level) => [
                        ['create', branch * 3 + level + 1, 'div'],
                        ['attributes', branch * 3 + level + 1, {style: {display: 'grid'}}],
                        ['append', level === 0 ? 0 : branch * 3 + level, branch * 3 + level + 1],
                    ]).flat()
                ).flat();

                moved.draw(branches);

                expect(moved.messages).toEqual([]);

                moved.draw(Array.from({length: 5}, (_, branch) => ['append', branch * 3 + 3, branch * 3 + 4]));

                expect(moved.getBudgets()).toEqual(['layout']);
            });

            it('gives everything back when parts are removed, moved out or drawn plainly', () => {
                const frame = createTestRenderer();

                for (let round = 0; round < 50; round++) {
                    frame.draw([
                        ...nest(6, () => ({style: {display: 'grid'}})),
                        ['createText', 100, 'a '.repeat(100)],
                        ['append', 6, 100],
                        ['append', 0, 4],
                        ['append', 3, 4],
                        ['attributes', 2, {}],
                        ['setText', 100, ''],
                        ['remove', 5],
                        ['remove', 1],
                    ]);
                }

                expect(frame.messages).toEqual([]);

                frame.draw([
                    ...nest(6, () => ({style: {display: 'grid'}})),
                    ...Array.from({length: 10}, (_, index) => [
                        ['create', index + 100, 'p'],
                        ['append', 6, index + 100],
                    ]).flat(),
                ]);

                expect(frame.messages).toEqual([]);
            });
        });

        describe('for charts', () => {
            const TOO_MANY_CHARTS = 'The app shows too many charts at once';

            let sizes: ReturnType<typeof installTestResizeObserver>;

            beforeEach(() => {
                vi.useFakeTimers();

                sizes = installTestResizeObserver(600);
            });

            afterEach(() => {
                vi.restoreAllMocks();
                vi.unstubAllGlobals();
            });

            const describeChart = (categoryCount = 3, seriesCount = 1, title = 'Requests') =>
                JSON.stringify(createTestChart({categoryCount, seriesCount, title}));

            const createCharts = (count: number, chart = describeChart(), firstId = 1, parentId = 0) =>
                Array.from({length: count}, (_, index) => [
                    ['create', firstId + index, 'chart'],
                    ['attributes', firstId + index, {chart}],
                    ['append', parentId, firstId + index],
                ]).flat();

            const countPlots = (root: Element) => root.querySelectorAll('.chart-plot').length;

            it('shows 50 charts and a sentence for the next one, until another one is removed', () => {
                const frame = createTestRenderer();

                frame.draw(createCharts(50));

                expect(frame.messages).toEqual([]);

                frame.draw(createCharts(1, describeChart(4, 1, 'Late'), 51));

                expect(countPlots(frame.root)).toBe(50);
                expect(frame.root.lastElementChild!.textContent).toBe(`Late${TOO_MANY_CHARTS}`);
                expect(frame.getBudgets()).toEqual([]);
                expect(frame.getErrors().map(({message}) => message)).toEqual([`${TOO_MANY_CHARTS}.`]);

                frame.draw([['remove', 7]]);

                expect(countPlots(frame.root)).toBe(50);
                expect(frame.root.lastElementChild!.querySelectorAll('path')).toHaveLength(4);
                expect(frame.root.textContent).not.toContain(TOO_MANY_CHARTS);
            });

            it('shows charts with 10,000 marks and a sentence for the next one, until marks come back', () => {
                const frame = createTestRenderer();

                frame.draw(createCharts(5, describeChart(500, 4)));

                expect(frame.messages).toEqual([]);

                frame.draw(createCharts(1, describeChart(1), 6));

                expect(countPlots(frame.root)).toBe(5);
                expect(frame.root.lastElementChild!.textContent).toContain(TOO_MANY_CHARTS);

                frame.draw([['attributes', 1, {chart: describeChart(499, 4)}]]);

                expect(countPlots(frame.root)).toBe(6);
                expect(frame.getBudgets()).toEqual([]);
            });

            it('reports nothing when places come back later in the same message', () => {
                const frame = createTestRenderer();

                frame.draw(createCharts(5, describeChart(500, 3)));

                const isDrawn = frame.draw([
                    ...createCharts(5, describeChart(500, 3, 'New'), 11),
                    ...[1, 2, 3, 4, 5].map((nodeId) => ['remove', nodeId]),
                ]);

                expect(isDrawn).toBe(true);
                expect(frame.messages).toEqual([]);
                expect(countPlots(frame.root)).toBe(5);
                expect(frame.root.textContent).not.toContain(TOO_MANY_CHARTS);
            });

            it('reports a chart only in the message that brought it', () => {
                const frame = createTestRenderer();

                expect(frame.draw(createCharts(51))).toBe(false);
                expect(frame.getErrors()).toHaveLength(1);

                vi.advanceTimersByTime(61_000);

                expect(frame.draw([['attributes', 1, {chart: describeChart(3, 1, 'Costs')}]])).toBe(true);
                expect(frame.getErrors()).toHaveLength(1);
            });

            it('gives no place to a waiting chart that was removed', () => {
                const frame = createTestRenderer();

                frame.draw(createCharts(60));
                frame.draw([...Array.from({length: 10}, (_, index) => ['remove', index + 51]), ['remove', 1]]);
                frame.draw(createCharts(1, describeChart(), 100));

                expect(countPlots(frame.root)).toBe(50);
            });

            it('keeps no place for a chart that was refused for its marks', () => {
                const frame = createTestRenderer();

                frame.draw(createCharts(5, describeChart(499, 4)));
                frame.draw(createCharts(45, describeChart(500), 10));
                frame.draw(createCharts(20, describeChart(1), 100));

                expect(countPlots(frame.root)).toBe(25);
            });

            it('does not go back to the description that a chart had while it waited', () => {
                const frame = createTestRenderer();

                frame.draw(createCharts(51));
                frame.draw([['remove', 1]]);
                frame.draw([['attributes', 51, {chart: describeChart(4, 1, 'New')}]]);
                frame.draw([['remove', 2]]);

                expect(frame.root.lastElementChild!.querySelector('.chart-title')!.textContent).toBe('New');
                expect(frame.root.lastElementChild!.querySelectorAll('path')).toHaveLength(4);
            });

            it('takes work for each sentence it draws', () => {
                const frame = createTestRenderer();

                const describeSentence = (message: string) => JSON.stringify({message, title: ''});

                frame.draw(createCharts(1000, describeSentence('a')));

                vi.advanceTimersByTime(2000);

                for (let count = 0; count < 60 && frame.getBudgets().length === 0; count++) {
                    frame.draw(
                        Array.from({length: 1000}, (_, index) => [
                            'attributes',
                            index + 1,
                            {chart: describeSentence(count % 2 ? 'a' : 'b')},
                        ])
                    );
                }

                expect(frame.getBudgets()).toEqual(['work']);
            });

            it('takes work for each waiting chart it tries again', () => {
                const frame = createTestRenderer();

                for (const firstId of [1, 1301, 2601]) {
                    frame.draw(createCharts(1300, describeChart(1), firstId));

                    vi.advanceTimersByTime(2000);
                }

                for (let count = 0; count < 290 && frame.getBudgets().length === 0; count++) {
                    frame.draw([['attributes', 1, {chart: describeChart(1, 1, count % 2 ? 'a' : 'b')}]]);
                }

                expect(frame.getBudgets()).toEqual(['work']);
            });

            it('draws no more charts when the time is used up', () => {
                const {createElementNS} = Document.prototype;

                vi.spyOn(Document.prototype, 'createElementNS').mockImplementation(function (
                    this: Document,
                    namespace: string | null,
                    name: string
                ) {
                    if (name === 'svg') {
                        vi.advanceTimersByTime(3000);
                    }

                    return createElementNS.call(this, namespace, name);
                } as typeof createElementNS);

                const frame = createTestRenderer();

                frame.draw(createCharts(5));

                expect(frame.getBudgets()).toEqual(['time']);
                expect(sizes.countDrawings()).toBe(2);
            });

            it('does not try waiting charts again before places come back', () => {
                const frame = createTestRenderer();

                for (const firstId of [1, 1301, 2601]) {
                    frame.draw(createCharts(1300, describeChart(1), firstId));

                    vi.advanceTimersByTime(2000);
                }

                for (let count = 0; count < 290; count++) {
                    frame.draw([]);
                }

                expect(countPlots(frame.root)).toBe(50);
                expect(frame.getBudgets()).toEqual([]);
            });

            it('gives the old marks of a chart back before it takes the new ones', () => {
                const frame = createTestRenderer();

                frame.draw(createCharts(5, describeChart(500, 4)));
                frame.draw([['attributes', 1, {chart: describeChart(500, 4, 'Costs')}]]);

                expect(countPlots(frame.root)).toBe(5);
                expect(frame.messages).toEqual([]);
            });

            it('gives characters, places and marks back when charts are removed', () => {
                const frame = createTestRenderer();

                for (let round = 0; round < 12; round++) {
                    frame.draw(createCharts(5, describeChart(500, 4), round * 10 + 1));

                    expect(countPlots(frame.root)).toBe(5);

                    frame.draw(Array.from({length: 5}, (_, index) => ['remove', round * 10 + index + 1]));

                    vi.advanceTimersByTime(1000);
                }

                expect(frame.messages).toEqual([]);
            });

            it('counts the whole description towards the text', () => {
                const frame = createTestRenderer();

                const chart = describeChart() + ' '.repeat(150_000);

                frame.draw(createCharts(3, chart));

                expect(frame.messages).toEqual([]);

                frame.draw(createCharts(1, chart, 4));

                expect(frame.getBudgets()).toEqual(['text']);
            });

            it('counts rare characters as they are drawn, not as they are written in the description', () => {
                const frame = createTestRenderer();

                const describeRareCharacters = (firstCharacter: number) => {
                    const text = Array.from({length: 100}, (_, index) =>
                        String.fromCodePoint(firstCharacter + index)
                    ).join('');

                    const escapedText = text.replace(/[^]/g, (unit) => `\\u${unit.charCodeAt(0).toString(16)}`);

                    return `{"message":"${escapedText}","title":""}`;
                };

                const sendRareCharacters = (count: number) =>
                    frame.draw(
                        Array.from({length: count}, (_, index) => [
                            'attributes',
                            1,
                            {chart: describeRareCharacters(0x20000 + index * 100)},
                        ])
                    );

                frame.draw(createCharts(1));

                sendRareCharacters(50);

                expect(frame.messages).toEqual([]);

                sendRareCharacters(51);

                expect(frame.getBudgets()).toEqual(['text']);
            });

            it('lets five of the largest charts stand in a card in columns in columns', () => {
                const frame = createTestRenderer();

                const classNames = ['app-page', 'app-stack', 'app-columns', 'app-columns', 'app-card'];

                frame.draw([
                    ...classNames.flatMap((className, index) => [
                        ['create', index + 100, 'div'],
                        ['attributes', index + 100, {className}],
                        ['append', index === 0 ? 0 : index + 99, index + 100],
                    ]),
                    ...createCharts(5, describeChart(500, 4), 1, 104),
                ]);

                expect(countPlots(frame.root)).toBe(5);
                expect(frame.messages).toEqual([]);
            });

            it('counts the marks of charts for the layout and gives them back', () => {
                const nestGrids = () =>
                    Array.from({length: 5}, (_, index) => [
                        ['create', index + 100, 'div'],
                        ['attributes', index + 100, {className: 'app-columns'}],
                        ['append', index === 0 ? 0 : index + 99, index + 100],
                    ]).flat();

                const frame = createTestRenderer();

                frame.draw([...nestGrids(), ...createCharts(5, describeChart(3), 1, 104)]);

                expect(frame.messages).toEqual([]);

                for (let round = 0; round < 5; round++) {
                    frame.draw([['attributes', 1, {chart: describeChart(500, 4)}]]);
                    frame.draw([['attributes', 1, {chart: describeChart(3)}]]);
                }

                frame.draw([['attributes', 1, {chart: describeChart(500, 1)}]]);

                expect(frame.messages).toEqual([]);

                frame.draw([
                    ['attributes', 1, {chart: describeChart(500, 4)}],
                    ['attributes', 2, {chart: describeChart(500, 4)}],
                ]);

                expect(frame.getBudgets()).toEqual(['layout']);
            });

            it.each([
                ['ends an app that sends 60 large descriptions within a second', 1000 / 60, ['work']],
                ['lets an app send a large description every second', 1000, []],
            ])('%s', (_, pause, budgets) => {
                const frame = createTestRenderer();

                frame.draw(createCharts(1, describeChart(500, 4)));

                for (let count = 0; count < 60; count++) {
                    vi.advanceTimersByTime(pause);

                    frame.draw([['attributes', 1, {chart: describeChart(500, 4, `Title ${count}`)}]]);
                }

                expect(frame.getBudgets()).toEqual(budgets);
            });

            it('draws nothing after the app has ended', () => {
                const frame = createTestRenderer();

                frame.draw(createCharts(2));

                sizes.setAllWidths(300);

                frame.draw(Array(5001).fill([]));

                expect(frame.getBudgets()).toEqual(['operations']);

                vi.advanceTimersByTime(1000);

                sizes.setAllWidths(900);

                vi.advanceTimersByTime(1000);

                expect(sizes.countDrawings()).toBe(2);
                expect(sizes.countObserved()).toBe(0);
                expect(vi.getTimerCount()).toBe(0);
            });

            it('draws nothing after the app was ended from outside', () => {
                const frame = createTestRenderer();

                frame.draw(createCharts(1));

                sizes.setAllWidths(300);

                frame.renderer.end();

                vi.advanceTimersByTime(1000);

                expect(sizes.countDrawings()).toBe(1);
                expect(vi.getTimerCount()).toBe(0);
            });

            it('draws each chart once after 60 changes of the width within a second', () => {
                const frame = createTestRenderer();

                frame.draw(createCharts(5, describeChart(500, 4)));

                for (let count = 0; count < 60; count++) {
                    vi.advanceTimersByTime(1000 / 60);

                    sizes.setAllWidths(300 + count);
                }

                vi.advanceTimersByTime(5000);

                expect(sizes.countDrawings()).toBe(10);
                expect(frame.messages).toEqual([]);

                frame.draw(createCharts(1, describeChart(1), 6));

                expect(frame.root.lastElementChild!.textContent).toContain(TOO_MANY_CHARTS);
                expect(frame.getBudgets()).toEqual([]);
            });

            it.each([
                ['every message', 1000 / 60],
                ['every 150 ms', 150],
            ])('draws no more than the allowance when an app switches the width in %s', (_, pause) => {
                const frame = createTestRenderer();

                frame.draw(createCharts(5, describeChart(500, 4)));

                const drawingCount = sizes.countDrawings();

                for (let time = 0; time < 5000; time += pause) {
                    frame.draw([]);

                    sizes.setAllWidths(sizes.countDrawings() % 2 ? 400 : 401 + (time % 50));

                    vi.advanceTimersByTime(pause);
                }

                expect((sizes.countDrawings() - drawingCount) * 2050).toBeLessThanOrEqual(20_000 + 5 * 20_000);
                expect(frame.getBudgets()).toEqual([]);
            });

            it('takes no work to draw at a new width', () => {
                const sendDescriptions = (maximumCount: number) => {
                    const frame = createTestRenderer();

                    frame.draw(createCharts(1, describeChart(500, 4)));

                    let count = 0;

                    while (count < maximumCount && frame.getBudgets().length === 0) {
                        frame.draw([['attributes', 1, {chart: describeChart(500, 4, `Title ${100 + count++}`)}]]);
                    }

                    return {count, frame};
                };

                const {count} = sendDescriptions(100);

                expect(count).toBeLessThan(60);

                const {frame} = sendDescriptions(count - 1);

                const drawingCount = sizes.countDrawings();

                sizes.setAllWidths(300);

                vi.advanceTimersByTime(100);

                expect(sizes.countDrawings()).toBe(drawingCount + 1);

                frame.draw([]);

                expect(frame.messages).toEqual([]);
            });

            it('draws hidden charts at once when they are shown, as far as the allowance goes', () => {
                sizes.setAllWidths(0);

                const frame = createTestRenderer();

                frame.draw(createCharts(5, describeChart(500, 4)));

                expect(sizes.countDrawings()).toBe(0);

                sizes.setAllWidths(600);

                expect(sizes.countDrawings()).toBe(5);
                expect(frame.messages).toEqual([]);
            });
        });

        it('reports once and applies nothing more', () => {
            const frame = createTestRenderer();

            frame.draw(Array(5001).fill(['append', 0, 1]));
            frame.draw(Array(5001).fill(['append', 0, 1]));
            frame.drawElement('p');
            frame.draw([['unknown']]);

            expect(frame.messages).toHaveLength(1);
            expect(frame.root).toBeEmptyDOMElement();
        });
    });
});

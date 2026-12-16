import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {MAXIMUMS, createBudgets, createRateLimit} from '../budgets';
import {createTestRenderer} from './testRenderer';

import type {BudgetType} from '../frameProtocol';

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

        it('charges the comparison of every option in controlled lists', () => {
            const frame = createTestRenderer();

            frame.draw(
                Array.from({length: 60}, (_, index) => [
                    ['create', index + 1, 'select'],
                    ['attributes', index + 1, {multiple: true, value: ['missing']}],
                    ['append', index, index + 1],
                ]).flat()
            );

            frame.draw(
                Array.from({length: 2000}, (_, index) => [
                    ['create', index + 100, 'option'],
                    ['append', 60, index + 100],
                ]).flat()
            );

            for (let count = 0; count < 20; count++) {
                frame.draw([]);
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

        it('takes 60 messages a second and ends at 61', () => {
            const frame = createTestRenderer();

            for (let second = 0; second < 2; second++) {
                for (let count = 0; count < 60; count++) {
                    frame.draw([]);
                }

                vi.advanceTimersByTime(1001);
            }

            for (let count = 0; count < 60; count++) {
                frame.draw([]);
            }

            expect(frame.messages).toEqual([]);

            frame.draw([]);

            expect(frame.getBudgets()).toEqual(['messages']);
        });

        it('counts a message that is not valid', () => {
            const frame = createTestRenderer();

            for (let count = 0; count < 61; count++) {
                frame.renderer.apply(null as never);
            }

            expect(frame.getBudgets()).toEqual(['messages']);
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

import {beforeEach, describe, expect, it, vi} from 'vitest';

describe('takeColors', () => {
    let holdColors: (typeof import('../chartColors'))['holdColors'];
    let takeColors: (typeof import('../chartColors'))['takeColors'];

    const takeManyColors = (count: number) => {
        for (let index = 0; index < count; index++) {
            takeColors('customer', [`Customer ${index}`]);
        }
    };

    beforeEach(async () => {
        vi.resetModules();

        ({holdColors, takeColors} = await import('../chartColors'));
    });

    it('gives new values the lowest free numbers', () => {
        expect(takeColors('status', ['open', 'closed', 'late'])).toEqual([0, 1, 2]);
    });

    it('keeps the color of a value that was away', () => {
        takeColors('status', ['open', 'closed', 'late']);

        expect(takeColors('status', ['closed', 'late'])).toEqual([1, 2]);
        expect(takeColors('status', ['late', 'open', 'closed'])).toEqual([2, 0, 1]);
    });

    it('gives a new value a number that no known value of the chart has', () => {
        takeColors('status', ['open', 'closed']);

        expect(takeColors('status', ['new', 'open', 'closed'])).toEqual([2, 0, 1]);
        expect(takeColors('status', ['other', 'closed'])).toEqual([0, 1]);
    });

    it('gives the second of two values with one number a free one for this chart only', () => {
        takeColors('status', ['open', 'closed']);
        takeColors('status', ['late', 'closed']);

        expect(takeColors('status', ['open', 'late', 'closed'])).toEqual([0, 2, 1]);
        expect(takeColors('status', ['late', 'open', 'closed'])).toEqual([0, 2, 1]);
        expect(takeColors('status', ['open'])).toEqual([0]);
        expect(takeColors('status', ['late'])).toEqual([0]);
    });

    it('gives a value that is there twice two numbers, the same ones every time', () => {
        expect(takeColors('customer', ['Acme', 'Acme', 'Bob'])).toEqual([0, 1, 2]);
        expect(takeColors('customer', ['Acme', 'Acme', 'Bob'])).toEqual([0, 1, 2]);
    });

    it('keeps the values of two columns apart', () => {
        takeColors('status', ['open', 'closed']);

        expect(takeColors('priority', ['closed', 'open'])).toEqual([0, 1]);
    });

    it('gives eight values eight numbers', () => {
        takeColors('status', ['a', 'b', 'c']);

        const colors = takeColors('status', ['h', 'g', 'f', 'e', 'd', 'c', 'b', 'a']);

        expect([...colors].sort()).toEqual([0, 1, 2, 3, 4, 5, 6, 7]);
    });

    it('remembers 1,000 values and forgets the one that was away the longest', () => {
        takeColors('status', ['open', 'closed']);
        takeManyColors(998);

        expect(takeColors('status', ['closed'])).toEqual([1]);

        takeManyColors(999);

        expect(takeColors('status', ['closed'])).toEqual([1]);

        takeManyColors(1000);

        expect(takeColors('status', ['closed'])).toEqual([0]);
    });

    it('forgets no color of a chart on the page', () => {
        const releaseFirst = holdColors('status', ['open', 'closed']);
        const releaseSecond = holdColors('status', ['closed']);

        takeColors('status', ['open', 'closed']);
        takeManyColors(1500);

        expect(takeColors('status', ['closed'])).toEqual([1]);

        releaseFirst();
        takeManyColors(1500);

        expect(takeColors('status', ['closed'])).toEqual([1]);

        releaseSecond();
        takeManyColors(1500);

        expect(takeColors('status', ['closed'])).toEqual([0]);
    });
});

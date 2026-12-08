import {afterEach, describe, expect, it, vi} from 'vitest';

import {runListViewTransition, shouldAnimateList} from '../listViewTransition';

const addRows = (count: number) => {
    for (let index = 0; index < count; index++) {
        const row = document.createElement('li');

        row.setAttribute('data-connection-row', '');

        document.body.appendChild(row);
    }
};

describe('runListViewTransition', () => {
    afterEach(() => {
        document.body.innerHTML = '';

        Reflect.deleteProperty(document, 'startViewTransition');
    });

    it('applies the update directly when the browser has no view transitions', () => {
        const update = vi.fn();

        runListViewTransition(update);

        expect(update).toHaveBeenCalledTimes(1);
        expect(shouldAnimateList()).toBe(false);
    });

    it('applies the update inside a view transition when the browser supports it', () => {
        const startViewTransition = vi.fn((callback: () => void) => callback());
        const update = vi.fn();

        Object.defineProperty(document, 'startViewTransition', {configurable: true, value: startViewTransition});

        addRows(3);

        runListViewTransition(update);

        expect(startViewTransition).toHaveBeenCalledTimes(1);
        expect(update).toHaveBeenCalledTimes(1);
    });

    it('skips the transition for a list too long to snapshot', () => {
        const startViewTransition = vi.fn((callback: () => void) => callback());
        const update = vi.fn();

        Object.defineProperty(document, 'startViewTransition', {configurable: true, value: startViewTransition});

        addRows(61);

        runListViewTransition(update);

        expect(startViewTransition).not.toHaveBeenCalled();
        expect(update).toHaveBeenCalledTimes(1);
    });

    it('skips the transition when the change can show more rows than it can snapshot, however few are on screen', () => {
        const startViewTransition = vi.fn((callback: () => void) => callback());
        const update = vi.fn();

        Object.defineProperty(document, 'startViewTransition', {configurable: true, value: startViewTransition});

        addRows(3);

        runListViewTransition(update, 800);

        expect(startViewTransition).not.toHaveBeenCalled();
        expect(update).toHaveBeenCalledTimes(1);
        expect(shouldAnimateList(60)).toBe(true);
    });
});

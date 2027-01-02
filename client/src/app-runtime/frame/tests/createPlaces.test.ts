import {describe, expect, it, vi} from 'vitest';

import {createPlaces} from '../files/createPlaces';

import type {ElementNodeI} from '../nodes';

const createNode = (nodeId: number) => ({nodeId}) as unknown as ElementNodeI;

describe('createPlaces', () => {
    it('reports once for each time that new elements have to wait', () => {
        const reportFull = vi.fn();
        const show = vi.fn();

        let freePlaces = 0;

        const places = createPlaces<string>({reportFull, show, takePlace: () => freePlaces-- > 0});

        const [first, second] = [createNode(1), createNode(2)];

        expect(places.take(first, 'a')).toBe(false);

        places.showWaiting();
        places.showWaiting();

        expect(places.take(first, 'b')).toBe(false);

        places.showWaiting();

        expect(reportFull).toHaveBeenCalledTimes(1);

        expect(places.take(second, 'c')).toBe(false);

        places.showWaiting();

        expect(reportFull).toHaveBeenCalledTimes(2);

        freePlaces = 1;

        places.showWaiting();

        expect(show.mock.calls).toEqual([[first, 'b']]);
        expect(reportFull).toHaveBeenCalledTimes(2);
    });
});

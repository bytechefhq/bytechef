import {describe, expect, it} from 'vitest';

import {
    type ListSortI,
    type SortDirectionType,
    compareOptionalDates,
    getNextSort,
    parseListFilter,
    parseSort,
} from '../listSort';

type SortKeyType = 'modified' | 'name';

const SORT_KEYS: SortKeyType[] = ['name', 'modified'];

const DEFAULT_DIRECTIONS: Record<SortKeyType, SortDirectionType> = {modified: 'desc', name: 'asc'};

const DEFAULT_SORT: ListSortI<SortKeyType> = {direction: 'asc', key: 'name'};

describe('getNextSort', () => {
    it('reverses the active key', () => {
        expect(getNextSort({direction: 'asc', key: 'name'}, 'name', DEFAULT_DIRECTIONS)).toEqual({
            direction: 'desc',
            key: 'name',
        });
    });

    it('starts another key in its default direction', () => {
        expect(getNextSort({direction: 'asc', key: 'name'}, 'modified', DEFAULT_DIRECTIONS)).toEqual({
            direction: 'desc',
            key: 'modified',
        });
    });
});

describe('parseSort', () => {
    it('keeps the default key when only the direction is given', () => {
        expect(parseSort(null, 'desc', SORT_KEYS, DEFAULT_SORT, DEFAULT_DIRECTIONS)).toEqual({
            direction: 'desc',
            key: 'name',
        });
    });

    it('falls back to the default key and its direction for an unknown key', () => {
        expect(parseSort('bogus', null, SORT_KEYS, DEFAULT_SORT, DEFAULT_DIRECTIONS)).toEqual(DEFAULT_SORT);
    });

    it('uses the key default direction when the direction is missing', () => {
        expect(parseSort('modified', null, SORT_KEYS, DEFAULT_SORT, DEFAULT_DIRECTIONS)).toEqual({
            direction: 'desc',
            key: 'modified',
        });
    });
});

describe('compareOptionalDates', () => {
    const earlier = new Date('2026-01-01');
    const later = new Date('2026-02-01');

    it('orders by date in the given direction', () => {
        expect(compareOptionalDates(earlier, later, 'asc')).toBeLessThan(0);
        expect(compareOptionalDates(earlier, later, 'desc')).toBeGreaterThan(0);
    });

    it('keeps a missing date last in both directions', () => {
        expect(compareOptionalDates(undefined, later, 'asc')).toBeGreaterThan(0);
        expect(compareOptionalDates(undefined, later, 'desc')).toBeGreaterThan(0);
        expect(compareOptionalDates(undefined, undefined, 'desc')).toBe(0);
    });
});

describe('parseListFilter', () => {
    it('returns a known filter', () => {
        expect(parseListFilter('published', ['all', 'published'], 'all')).toBe('published');
    });

    it('returns the fallback for an unknown or missing filter', () => {
        expect(parseListFilter('bogus', ['all', 'published'], 'all')).toBe('all');
        expect(parseListFilter(null, ['all', 'published'], 'all')).toBe('all');
    });
});

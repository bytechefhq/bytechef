import {type ActionCommandI, type CommandChildrenI, type CommandType} from '@/shared/command-bar/types';
import {DEFAULT_MIN_QUERY_LENGTH, useResolvedChildren} from '@/shared/command-bar/useResolvedChildren';
import {act, renderHook} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

const RESOLVE_DEBOUNCE_MS = 300;

const command = (id: string): ActionCommandI => ({actions: [{to: `/${id}`, type: 'navigate'}], id, title: id});

interface DeferredI<T> {
    promise: Promise<T>;
    reject: (reason: unknown) => void;
    resolve: (value: T) => void;
}

function createDeferred<T>(): DeferredI<T> {
    let resolve!: (value: T) => void;
    let reject!: (reason: unknown) => void;

    const promise = new Promise<T>((resolvePromise, rejectPromise) => {
        resolve = resolvePromise;
        reject = rejectPromise;
    });

    return {promise, reject, resolve};
}

async function flush(milliseconds = 0) {
    await act(async () => {
        await vi.advanceTimersByTimeAsync(milliseconds);
    });
}

describe('useResolvedChildren', () => {
    beforeEach(() => {
        vi.useFakeTimers();
    });

    afterEach(() => {
        vi.useRealTimers();

        vi.restoreAllMocks();
    });

    it('resolves nothing when there is no parent command', () => {
        const {result} = renderHook(() => useResolvedChildren(undefined, 'abc'));

        expect(result.current).toEqual({
            children: [],
            failed: false,
            isBelowMinimum: true,
            isLoading: false,
            minQueryLength: DEFAULT_MIN_QUERY_LENGTH,
            resolvedQuery: '',
        });
    });

    it('reports the minimum length and does not resolve while the query is shorter', () => {
        const children: CommandChildrenI = {minQueryLength: 3, placeholder: 'Search...', resolve: vi.fn()};

        const {result} = renderHook(() => useResolvedChildren(children, 'ab'));

        expect(result.current.isBelowMinimum).toBe(true);
        expect(result.current.minQueryLength).toBe(3);
        expect(children.resolve).not.toHaveBeenCalled();
    });

    it('reports loading until the children resolve', async () => {
        const deferred = createDeferred<CommandType[]>();

        const children: CommandChildrenI = {placeholder: 'Search...', resolve: () => deferred.promise};

        const {result} = renderHook(() => useResolvedChildren(children, 'abc'));

        expect(result.current.isLoading).toBe(true);

        deferred.resolve([command('a')]);

        await flush();

        expect(result.current.isLoading).toBe(false);
        expect(result.current.children.map((child) => child.id)).toEqual(['a']);
    });

    it('resolves immediately when minQueryLength is zero', async () => {
        const children: CommandChildrenI = {
            minQueryLength: 0,
            placeholder: 'Search...',
            resolve: async () => [command('a')],
        };

        const {result} = renderHook(() => useResolvedChildren(children, ''));

        await flush();

        expect(result.current.children).toHaveLength(1);
    });

    it('coalesces fast typing into one resolve after the debounce', async () => {
        const resolve = vi.fn(async (query: string) => [command(query)]);

        const children: CommandChildrenI = {placeholder: 'Search...', resolve};

        const {rerender, result} = renderHook(({query}) => useResolvedChildren(children, query), {
            initialProps: {query: 'ab'},
        });

        await flush();

        rerender({query: 'abc'});
        await flush(100);
        rerender({query: 'abcd'});
        await flush(100);
        rerender({query: 'abcde'});
        await flush(RESOLVE_DEBOUNCE_MS);

        expect(resolve.mock.calls.map(([query]) => query)).toEqual(['ab', 'abcde']);
        expect(result.current.children.map((child) => child.id)).toEqual(['abcde']);
    });

    it('applies an empty query immediately instead of waiting out the debounce', async () => {
        const resolve = vi.fn(async (query: string) => [command(query || 'root')]);

        const children: CommandChildrenI = {minQueryLength: 0, placeholder: 'Search...', resolve};

        const {rerender} = renderHook(({query}) => useResolvedChildren(children, query), {
            initialProps: {query: 'abc'},
        });

        rerender({query: ''});

        await flush();

        expect(resolve.mock.calls.map(([query]) => query)).toContain('');
    });

    it('aborts the previous resolve when the query changes', async () => {
        const abortedQueries: string[] = [];

        const children: CommandChildrenI = {
            placeholder: 'Search...',
            resolve: async (query, signal) => {
                signal.addEventListener('abort', () => abortedQueries.push(query));

                return [command(query)];
            },
        };

        const {rerender} = renderHook(({query}) => useResolvedChildren(children, query), {
            initialProps: {query: 'abc'},
        });

        rerender({query: 'abcd'});

        await flush(RESOLVE_DEBOUNCE_MS);

        expect(abortedQueries).toEqual(['abc']);
    });

    it('reports a failed resolve and logs it', async () => {
        const error = vi.spyOn(console, 'error').mockImplementation(() => {});

        const children: CommandChildrenI = {
            placeholder: 'Search...',
            resolve: async () => {
                throw new Error('network down');
            },
        };

        const {result} = renderHook(() => useResolvedChildren(children, 'abc'));

        await flush();

        expect(result.current.failed).toBe(true);
        expect(result.current.isLoading).toBe(false);
        expect(result.current.children).toEqual([]);
        expect(error).toHaveBeenCalledWith(expect.stringContaining('abc'), expect.any(Error));
    });

    it('drops the previous parent results when the parent command changes', async () => {
        const nextDeferred = createDeferred<CommandType[]>();

        const workflows: CommandChildrenI = {placeholder: 'Search...', resolve: async () => [command('workflow')]};
        const projects: CommandChildrenI = {placeholder: 'Search...', resolve: () => nextDeferred.promise};

        const {rerender, result} = renderHook(({children}) => useResolvedChildren(children, 'abc'), {
            initialProps: {children: workflows},
        });

        await flush();

        expect(result.current.children.map((child) => child.id)).toEqual(['workflow']);

        rerender({children: projects});

        expect(result.current.children).toEqual([]);
        expect(result.current.isLoading).toBe(true);

        nextDeferred.resolve([command('project')]);

        await flush();

        expect(result.current.children.map((child) => child.id)).toEqual(['project']);
    });

    it('discards a stale resolve that settles after a newer one has already landed', async () => {
        const staleDeferred = createDeferred<CommandType[]>();

        const children: CommandChildrenI = {
            minQueryLength: 0,
            placeholder: 'Search...',
            resolve: async (query) => (query === 'abc' ? staleDeferred.promise : [command(query)]),
        };

        const {rerender, result} = renderHook(({query}) => useResolvedChildren(children, query), {
            initialProps: {query: 'abc'},
        });

        await flush(RESOLVE_DEBOUNCE_MS);

        rerender({query: 'abcd'});

        await flush(RESOLVE_DEBOUNCE_MS);

        expect(result.current.children.map((child) => child.id)).toEqual(['abcd']);

        staleDeferred.resolve([command('abc')]);

        await flush();

        expect(result.current.children.map((child) => child.id)).toEqual(['abcd']);
    });

    it('discards a stale failing resolve that settles after a newer one has already landed', async () => {
        const error = vi.spyOn(console, 'error').mockImplementation(() => {});

        const staleDeferred = createDeferred<CommandType[]>();

        const children: CommandChildrenI = {
            minQueryLength: 0,
            placeholder: 'Search...',
            resolve: async (query) => (query === 'abc' ? staleDeferred.promise : [command(query)]),
        };

        const {rerender, result} = renderHook(({query}) => useResolvedChildren(children, query), {
            initialProps: {query: 'abc'},
        });

        await flush(RESOLVE_DEBOUNCE_MS);

        rerender({query: 'abcd'});

        await flush(RESOLVE_DEBOUNCE_MS);

        staleDeferred.promise.catch(() => {});
        staleDeferred.reject(new Error('stale request failed'));

        await flush();

        expect(result.current.children.map((child) => child.id)).toEqual(['abcd']);
        expect(result.current.failed).toBe(false);
        expect(error).not.toHaveBeenCalled();
    });
});

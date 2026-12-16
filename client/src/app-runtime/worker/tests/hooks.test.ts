import {act, renderHook} from '@testing-library/react';
import {StrictMode} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import type {CallMessageI} from '../protocol';

const PAGE = {rows: [{id: 1, item: 'Chair'}], total: 1};

describe('hooks', () => {
    let calls: CallMessageI[];
    let hooks: typeof import('../hooks');
    let settleCall: (typeof import('../calls'))['settleCall'];

    const getCalls = (method: string) => calls.filter((call) => call.method === method);

    const answer = async (call: CallMessageI, value: unknown) => {
        await act(async () => settleCall({id: call.id, kind: 'result', value, version: 1}));
    };

    const refuse = async (call: CallMessageI, error: string) => {
        await act(async () => settleCall({error, id: call.id, kind: 'result', version: 1}));
    };

    const advance = async (milliseconds: number) => {
        await act(async () => {
            await vi.advanceTimersByTimeAsync(milliseconds);
        });
    };

    beforeEach(async () => {
        vi.resetModules();

        calls = [];

        vi.spyOn(self, 'postMessage').mockImplementation((message: unknown) => {
            calls.push(structuredClone(message) as CallMessageI);
        });

        hooks = await import('../hooks');

        ({settleCall} = await import('../calls'));
    });

    afterEach(() => {
        vi.useRealTimers();
        vi.restoreAllMocks();
    });

    describe('useTable', () => {
        it('loads the rows', async () => {
            const {result} = renderHook(() => hooks.useTable('requests'));

            expect(result.current).toMatchObject({error: null, isLoading: true, rows: [], total: 0});
            expect(calls).toEqual([
                {id: expect.any(Number), key: 'requests', kind: 'call', method: 'list', query: {}, version: 1},
            ]);

            await answer(calls[0], PAGE);

            expect(result.current).toMatchObject({...PAGE, error: null, isLoading: false});
        });

        it('posts an insert, resolves with the result and loads the rows once', async () => {
            const {result} = renderHook(() => hooks.useTable('requests'));

            await answer(calls[0], PAGE);

            const inserted = vi.fn();

            act(() => {
                void result.current.insert({item: 'x'}).then(inserted);
            });

            expect(calls[1]).toEqual({
                id: expect.any(Number),
                key: 'requests',
                kind: 'call',
                method: 'insert',
                values: {item: 'x'},
                version: 1,
            });

            await answer(calls[1], {id: 2, item: 'x'});

            expect(inserted).not.toHaveBeenCalled();
            expect(getCalls('list')).toHaveLength(2);

            const rows = [...PAGE.rows, {id: 2, item: 'x'}];

            await answer(calls[2], {rows, total: 2});

            expect(inserted).toHaveBeenCalledWith({id: 2, item: 'x'});
            expect(result.current.rows).toEqual(rows);
            expect(calls).toHaveLength(3);
        });

        it.each([7, '9007199254740993'])('passes the row id %s back as received', async (rowId) => {
            const {result} = renderHook(() => hooks.useTable('requests'));

            await answer(calls[0], {rows: [{id: rowId}], total: 1});

            act(() => {
                void result.current.update(result.current.rows[0].id, {item: 'y'});
                void result.current.remove(result.current.rows[0].id);
            });

            expect(calls[1]).toMatchObject({key: 'requests', method: 'update', rowId, values: {item: 'y'}});
            expect(calls[2]).toMatchObject({key: 'requests', method: 'delete', rowId});
        });

        it('keeps a number that came as text', async () => {
            const {result} = renderHook(() => hooks.useTable('requests'));

            await answer(calls[0], {
                rows: [
                    {amount: '1234567890.123456789', id: 1},
                    {amount: 12, id: 2},
                ],
                total: 2,
            });

            expect(result.current.rows.map(({amount}) => amount)).toEqual(['1234567890.123456789', 12]);
        });

        it('rejects a refused write and neither reloads nor touches the rows', async () => {
            const {result} = renderHook(() => hooks.useTable('requests'));

            await answer(calls[0], PAGE);

            let refusal: Promise<unknown>;

            act(() => {
                refusal = expect(result.current.insert({status: 'x'})).rejects.toThrow('The app may not write it');
            });

            await refuse(calls[1], 'The app may not write it');
            await refusal!;

            expect(calls).toHaveLength(2);
            expect(result.current).toMatchObject({...PAGE, error: null});
        });

        it('keeps the rows and gives the error when a reload fails', async () => {
            const {result} = renderHook(() => hooks.useTable('requests'));

            await answer(calls[0], PAGE);

            act(() => {
                void result.current.reload();
            });

            await refuse(calls[1], 'The call failed');

            expect(result.current.error).toBeInstanceOf(Error);
            expect(result.current.error!.message).toBe('The call failed');
            expect(result.current).toMatchObject({...PAGE, isLoading: false});

            act(() => {
                void result.current.reload();
            });

            await answer(calls[2], PAGE);

            expect(result.current.error).toBeNull();
        });

        it('gives an error for an answer that is not a page of rows', async () => {
            const {result} = renderHook(() => hooks.useTable('requests'));

            await answer(calls[0], {rows: 'none'});

            expect(result.current).toMatchObject({isLoading: false, rows: []});
            expect(result.current.error!.message).toBe('The server sent an answer the app cannot read.');
        });

        it('ignores the answer to an older question', async () => {
            const {rerender, result} = renderHook(({status}) => hooks.useTable('requests', {filter: {status}}), {
                initialProps: {status: 'Waiting'},
            });

            rerender({status: 'Approved'});

            expect(calls).toHaveLength(2);

            const approvedRows = [{id: 2, status: 'Approved'}];

            await answer(calls[1], {rows: approvedRows, total: 1});
            await answer(calls[0], {rows: [{id: 1, status: 'Waiting'}], total: 1});

            expect(result.current.rows).toEqual(approvedRows);
        });

        it('reloads with the filter of now when a write ends after the filter changed', async () => {
            const {rerender, result} = renderHook(({status}) => hooks.useTable('requests', {filter: {status}}), {
                initialProps: {status: 'Waiting'},
            });

            act(() => {
                void result.current.remove(1);
            });

            rerender({status: 'Approved'});

            await answer(getCalls('delete')[0], {});

            expect(getCalls('list').map(({query}) => query!.conditions![0][0].value)).toEqual([
                'Waiting',
                'Approved',
                'Approved',
            ]);
        });

        it('loads with the filter of now when an older reload is called', async () => {
            const {rerender, result} = renderHook(({status}) => hooks.useTable('requests', {filter: {status}}), {
                initialProps: {status: 'Waiting'},
            });

            const {reload} = result.current;

            rerender({status: 'Approved'});

            act(() => {
                void reload();
            });

            expect(calls.at(-1)!.query!.conditions![0][0].value).toBe('Approved');

            await answer(calls.at(-1)!, PAGE);

            expect(result.current.rows).toEqual(PAGE.rows);
        });

        it('asks once while the options stay the same', () => {
            const {rerender, result} = renderHook(() =>
                hooks.useTable('requests', {filter: {status: 'Waiting'}, sort: {column: 'id', direction: 'desc'}})
            );

            const {insert, reload, remove, update} = result.current;

            rerender();

            expect(calls).toHaveLength(1);
            expect(result.current).toMatchObject({insert, reload, remove, update});
        });

        it('does nothing more after it is removed', async () => {
            const {result, unmount} = renderHook(() => hooks.useTable('requests'));

            const removed = vi.fn();

            act(() => {
                void result.current.remove(1).then(removed);
            });

            unmount();

            await answer(calls[0], PAGE);
            await answer(calls[1], {});

            expect(removed).toHaveBeenCalled();
            expect(result.current.isLoading).toBe(true);
            expect(calls).toHaveLength(2);
        });

        it('works in strict mode', async () => {
            const {result} = renderHook(() => hooks.useTable('requests'), {wrapper: StrictMode});

            await answer(calls.at(-1)!, PAGE);

            act(() => {
                void result.current.remove(1);
            });

            const listCount = getCalls('list').length;

            await answer(getCalls('delete')[0], {});

            expect(result.current.rows).toEqual(PAGE.rows);
            expect(getCalls('list')).toHaveLength(listCount + 1);
        });

        it('translates filter, sort, limit and offset', () => {
            renderHook(() =>
                hooks.useTable('requests', {
                    filter: {
                        amount: {gt: 1, gte: 2, lt: 10, lte: '9007199254740993'},
                        item: {contains: 'lap'},
                        owner: {ne: 'Ana'},
                        status: 'Waiting',
                        urgent: false,
                    },
                    limit: 20,
                    offset: 40,
                    sort: {column: 'amount', direction: 'desc'},
                })
            );

            expect(calls[0].query).toEqual({
                conditions: [
                    [
                        {column: 'amount', operation: 'GREATER', value: 1},
                        {column: 'amount', operation: 'GREATER_EQUALS', value: 2},
                        {column: 'amount', operation: 'LESS', value: 10},
                        {column: 'amount', operation: 'LESS_EQUALS', value: '9007199254740993'},
                        {column: 'item', operation: 'CONTAINS_IGNORE_CASE', value: 'lap'},
                        {column: 'owner', operation: 'NOT_EQUALS', value: 'Ana'},
                        {column: 'status', operation: 'EQUALS', value: 'Waiting'},
                        {column: 'urgent', operation: 'EQUALS', value: false},
                    ],
                ],
                limit: 20,
                offset: 40,
                sorts: [{column: 'amount', direction: 'DESC'}],
            });
        });

        it('asks for empty values and leaves out conditions without a value', () => {
            renderHook(() =>
                hooks.useTable('requests', {
                    filter: {
                        amount: {gte: '', lt: undefined},
                        assignee: null,
                        closedAt: {ne: null},
                        item: {contains: ' '},
                        note: '',
                        status: undefined,
                    },
                    sort: {column: 'id'},
                })
            );

            expect(calls[0].query).toEqual({
                conditions: [
                    [
                        {column: 'assignee', operation: 'EMPTY'},
                        {column: 'closedAt', operation: 'NOT_EMPTY'},
                        {column: 'note', operation: 'EMPTY'},
                    ],
                ],
                sorts: [{column: 'id', direction: 'ASC'}],
            });
        });

        it('gives an error for a filter operation that does not exist', async () => {
            const {result} = renderHook(() => hooks.useTable('requests', {filter: {item: {like: 'lap'}}}));

            await act(async () => undefined);

            expect(result.current.error!.message).toBe("Unknown filter operation 'like' for the column 'item'.");
            expect(calls).toEqual([]);
        });
    });

    describe('useWorkflow', () => {
        const RUN = {errorMessage: null, result: null, runId: 'run-1', workflowKey: 'approve'};

        it('runs a workflow and resolves with its output', async () => {
            const {result} = renderHook(() => hooks.useWorkflow('approve'));

            let output: Promise<unknown>;

            act(() => {
                output = result.current.run({amount: 12});
            });

            expect(result.current).toMatchObject({data: null, error: null, isRunning: true});
            expect(calls).toEqual([
                {
                    id: expect.any(Number),
                    input: {amount: 12},
                    key: 'approve',
                    kind: 'call',
                    method: 'runWorkflow',
                    version: 1,
                },
            ]);

            await answer(calls[0], {...RUN, result: {approved: true}, status: 'COMPLETED'});

            await expect(output!).resolves.toEqual({approved: true});
            expect(result.current).toMatchObject({data: {approved: true}, error: null, isRunning: false});
        });

        it('resolves as waiting when a person has to decide', async () => {
            const {result} = renderHook(() => hooks.useWorkflow('approve'));

            let output: Promise<unknown>;

            act(() => {
                output = result.current.run();
            });

            expect(calls[0].input).toEqual({});

            await answer(calls[0], {...RUN, status: 'APPROVAL_REQUIRED'});

            await expect(output!).resolves.toEqual({runId: 'run-1', status: 'WAITING'});
            expect(result.current.data).toEqual({runId: 'run-1', status: 'WAITING'});
        });

        it.each([
            ['the message of a failed run', {...RUN, errorMessage: 'No customer', status: 'FAILED'}, 'No customer'],
            ['a failed run without a message', {...RUN, status: 'FAILED'}, 'The workflow failed.'],
            ['a cancelled run', {...RUN, status: 'CANCELLED'}, 'The workflow was cancelled.'],
            ['an unknown status', {...RUN, status: 'LOST'}, 'The server sent an answer the app cannot read.'],
            ['no run at all', null, 'The server sent an answer the app cannot read.'],
        ])('rejects with %s', async (name, value, message) => {
            const {result} = renderHook(() => hooks.useWorkflow('approve'));

            let refusal: Promise<unknown>;

            act(() => {
                refusal = expect(result.current.run()).rejects.toThrow(message);
            });

            await answer(calls[0], value);
            await refusal!;

            expect(result.current.error!.message).toBe(message);
            expect(result.current).toMatchObject({data: null, isRunning: false});
        });

        it('asks for a run that goes on after a second, then less and less often', async () => {
            vi.useFakeTimers();

            const {result} = renderHook(() => hooks.useWorkflow('approve'));

            let output: Promise<unknown>;

            act(() => {
                output = result.current.run();
            });

            await answer(calls[0], {...RUN, status: 'RUNNING'});

            const waits = [];

            for (let count = 1; count <= 8; count++) {
                let wait = 0;

                while (getCalls('getRun').length < count) {
                    await advance(100);

                    wait += 100;
                }

                waits.push(wait);

                expect(calls.at(-1)).toEqual({
                    id: expect.any(Number),
                    kind: 'call',
                    method: 'getRun',
                    runId: 'run-1',
                    version: 1,
                });

                await answer(calls.at(-1)!, {...RUN, status: 'RUNNING'});
            }

            expect(waits[0]).toBe(1000);
            expect(waits).toEqual([...waits].sort((first, second) => first - second));
            expect(waits[1]).toBeGreaterThan(waits[0]);
            expect(waits.at(-1)).toBe(10_000);

            await advance(10_000);
            await answer(calls.at(-1)!, {...RUN, result: 'done', status: 'COMPLETED'});

            await expect(output!).resolves.toBe('done');
            expect(result.current.isRunning).toBe(false);

            const callCount = calls.length;

            await advance(60_000);

            expect(calls).toHaveLength(callCount);
        });

        it.each(['between two questions', 'while a question is open'])(
            'stops asking when it is removed %s',
            async (moment) => {
                vi.useFakeTimers();

                const {result, unmount} = renderHook(() => hooks.useWorkflow('approve'));

                const settled = vi.fn();

                act(() => {
                    void result.current.run().then(settled, settled);
                });

                await answer(calls[0], {...RUN, status: 'RUNNING'});

                if (moment === 'between two questions') {
                    unmount();
                } else {
                    await advance(1000);

                    unmount();

                    await answer(calls.at(-1)!, {...RUN, status: 'RUNNING'});
                }

                const callCount = calls.length;

                await advance(60_000);

                expect(calls).toHaveLength(callCount);
                expect(vi.getTimerCount()).toBe(0);
                expect(settled).not.toHaveBeenCalled();
            }
        );

        it('shows the newest of two runs and settles both', async () => {
            const {result} = renderHook(() => hooks.useWorkflow('approve'));

            let outputs: Promise<unknown[]>;

            act(() => {
                outputs = Promise.all([result.current.run({amount: 1}), result.current.run({amount: 2})]);
            });

            await answer(calls[1], {...RUN, result: 'second', status: 'COMPLETED'});
            await answer(calls[0], {...RUN, result: 'first', status: 'COMPLETED'});

            await expect(outputs!).resolves.toEqual(['first', 'second']);
            expect(result.current.data).toBe('second');
        });

        it('rejects when the input cannot be sent', async () => {
            const {result} = renderHook(() => hooks.useWorkflow('approve'));

            await act(async () => {
                await expect(result.current.run({callback: () => undefined})).rejects.toThrow();
            });

            expect(result.current.isRunning).toBe(false);
            expect(calls).toEqual([]);
        });
    });

    describe('calls', () => {
        it('gives every call its own id and ignores a result nobody waits for', async () => {
            const {result} = renderHook(() => hooks.useTable('requests'));

            act(() => {
                void result.current.reload();
                void result.current.reload();
            });

            expect(new Set(calls.map(({id}) => id)).size).toBe(3);

            await answer({...calls[0], id: 999}, PAGE);

            expect(result.current.isLoading).toBe(true);

            await answer(calls[2], PAGE);
            await answer(calls[2], {rows: [], total: 0});

            expect(result.current.rows).toEqual(PAGE.rows);
        });
    });

    describe('useUser', () => {
        it('gives the person who uses the app', () => {
            hooks.setUser({id: 7, login: 'ana@example.com', name: 'Ana Kovac'});

            const {result} = renderHook(() => hooks.useUser());

            expect(result.current).toEqual({id: 7, login: 'ana@example.com', name: 'Ana Kovac'});
            expect(Object.isFrozen(result.current)).toBe(true);
        });
    });
});

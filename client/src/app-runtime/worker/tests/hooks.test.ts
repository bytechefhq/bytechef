import {act, render, renderHook, waitFor} from '@testing-library/react';
import {StrictMode, createElement, useEffect, useState} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import type {TableOptionsI} from '../hooks';
import type {CallMessageI, TableQueryI} from '../protocol';

const PAGE = {rows: [{id: 1, item: 'Chair'}], total: 1};

describe('hooks', () => {
    let calls: CallMessageI[];
    let hooks: typeof import('../hooks');
    let settleRequest: (typeof import('../calls'))['settleRequest'];
    let summaries: typeof import('../summaries');

    const getCalls = (method: string) => calls.filter((call) => call.method === method);

    const answer = async (call: CallMessageI, value: unknown) => {
        await act(async () => settleRequest({id: call.id, kind: 'result', value, version: 1}));
    };

    const refuse = async (call: CallMessageI, error: string) => {
        await act(async () => settleRequest({error, id: call.id, kind: 'result', version: 1}));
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

        ({settleRequest} = await import('../calls'));

        summaries = await import('../summaries');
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

        it('remembers that rows are one page of more', async () => {
            const {result} = renderHook(() => hooks.useTable('requests'));

            await answer(calls[0], {
                rows: [
                    {id: 1, item: 'Chair'},
                    {id: 2, item: 'Desk'},
                ],
                total: 3,
            });

            const {rows} = result.current;

            expect(summaries.findNote(rows)).toBe('Not all rows are shown');
            expect(summaries.findNote(rows.filter(({id}) => id === 2))).toBe('Not all rows are shown');
            expect(summaries.findNote([...rows].reverse())).toBe('Not all rows are shown');
            expect(summaries.findNote([{id: 3}, rows[1]])).toBe('Not all rows are shown');
            expect(summaries.findNote(rows.map((row) => ({...row})))).toBeUndefined();
            expect(summaries.findNote([])).toBeUndefined();
        });

        it('remembers nothing about rows that are all there', async () => {
            const {result} = renderHook(() => hooks.useTable('requests'));

            await answer(calls[0], PAGE);

            expect(summaries.findNote(result.current.rows)).toBeUndefined();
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

            await waitFor(() => expect(getCalls('list')).toHaveLength(2));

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

        it('sends only the id of a linked row, in the form it came', async () => {
            const {result} = renderHook(() => hooks.useTable('requests'));

            const customer = {id: '9007199254740993', label: 'ana', values: {city: 'split', name: 'ana'}};
            const owner = {id: 7, label: 'ivo', values: {}};
            const values = {customer, item: 'x', note: null, owner};

            act(() => {
                void result.current.insert(values);
                void result.current.update(3, values);
            });

            const sentValues = {customer: '9007199254740993', item: 'x', note: null, owner: 7};

            expect(calls.slice(1).map((call) => call.values)).toEqual([sentValues, sentValues]);
            expect(values.customer).toBe(customer);
        });

        it.each([
            ['another field', {externalId: 'x', id: 3, label: 'ana', values: {}}],
            ['no values', {id: 3, label: 'ana'}],
            ['a list as values', {id: 3, label: 'ana', values: []}],
            ['an id that is an object', {id: {}, label: 'ana', values: {}}],
        ])('leaves an object with %s to the server', (_, customer) => {
            const {result} = renderHook(() => hooks.useTable('requests'));

            act(() => {
                void result.current.insert({customer});
            });

            expect(calls[1].values).toEqual({customer});
        });

        it('sends of an upload only its id, and the file of a row whole', async () => {
            const {result} = renderHook(() => hooks.useTable('requests'));

            const file = {id: 9, isPicture: true, name: 'desk.jpg', size: 5, type: 'image/jpeg'};
            const upload = {isPicture: true, name: 'new.jpg', size: 5, type: 'image/jpeg', uploadId: 'upload-1'};

            act(() => {
                void result.current.insert({manual: null, photo: upload});
                void result.current.update(1, {photo: file});
            });

            expect(getCalls('insert')[0].values).toEqual({manual: null, photo: {uploadId: 'upload-1'}});
            expect(getCalls('update')[0].values).toEqual({photo: file});
        });

        describe('while files are on their way', () => {
            const BUSY_MESSAGE = 'Wait until the file for "Photo" is uploaded.';
            const FAILED_MESSAGE =
                'The file for "Photo" was not uploaded. Try again, or click Cancel to save without it.';
            const FINAL_MESSAGE =
                'The file for "Photo" was not uploaded. Choose another one, or click Cancel to save without it.';

            let files: typeof import('../files');

            beforeEach(async () => {
                files = await import('../files');
            });

            const addField = (state: 'busy' | 'failed' | 'free', column = 'photo', label = 'Photo') => {
                const field = files.registerFileField('requests', column, label);

                field.setState(state, true);

                return field;
            };

            const useTables = (key = 'requests') => {
                const {result} = renderHook(() => hooks.useTable(key));

                const {insert, remove, update} = result.current;

                return {insert, remove, update};
            };

            const expectSent = async (write: () => Promise<unknown>, isSent: boolean | string) => {
                const previousCount = calls.length;

                if (typeof isSent === 'string') {
                    await expect(write()).rejects.toThrow(new Error(isSent));
                } else {
                    void write();
                }

                await act(async () => undefined);

                expect(calls.length - previousCount).toBe(isSent === true ? 1 : 0);
            };

            it.each([
                ['busy', 'an insert', {photo: null}, 'insert', BUSY_MESSAGE],
                ['busy', 'an insert without the column', {item: 'a'}, 'insert', BUSY_MESSAGE],
                ['busy', 'an update', {photo: null}, 'update', BUSY_MESSAGE],
                ['busy', 'an update without the column', {item: 'a'}, 'update', BUSY_MESSAGE],
                ['failed', 'an insert', {photo: null}, 'insert', FAILED_MESSAGE],
                ['failed', 'an insert without the column', {item: 'a'}, 'insert', FAILED_MESSAGE],
                ['failed', 'an update', {photo: null}, 'update', FAILED_MESSAGE],
                ['failed', 'an update whose value is missing', {photo: undefined}, 'update', FAILED_MESSAGE],
                ['failed', 'an update without the column', {item: 'a'}, 'update', true],
                ['free', 'an insert', {photo: null}, 'insert', true],
                ['free', 'an update', {photo: null}, 'update', true],
            ] as const)('with a field that is %s: %s', async (state, _, values, method, result) => {
                addField(state);

                const {insert, update} = useTables();

                await expectSent(() => (method === 'insert' ? insert(values) : update(2, values)), result);
            });

            it.each(['busy', 'failed'] as const)(
                'never holds a delete and other tables with a field that is %s',
                async (state) => {
                    addField(state);

                    const {remove} = useTables();
                    const {insert, update} = useTables('tools');

                    await expectSent(() => remove(1), true);
                    await expectSent(() => insert({photo: null}), true);
                    await expectSent(() => update(1, {photo: null}), true);
                }
            );

            it('asks for another file after a failure that cannot be repeated', async () => {
                addField('free').setState('failed');

                const {insert} = useTables();

                await expectSent(() => insert({item: 'a'}), FINAL_MESSAGE);
            });

            it('never holds a workflow', () => {
                addField('busy');

                const {result} = renderHook(() => hooks.useWorkflow('send'));

                act(() => void result.current.run({photo: null}));

                expect(getCalls('runWorkflow')).toHaveLength(1);
            });

            it('names the busy field before a failed one, and the failed one whose column is saved', async () => {
                addField('failed');

                const manual = addField('failed', 'manual', 'Manual');

                const {insert, update} = useTables();

                await expectSent(() => update(1, {manual: null}), FAILED_MESSAGE.replace('Photo', 'Manual'));
                await expectSent(() => update(1, {photo: null}), FAILED_MESSAGE);

                manual.setState('busy');

                await expectSent(() => insert({photo: null}), BUSY_MESSAGE.replace('Photo', 'Manual'));
                await expectSent(() => update(1, {photo: null}), BUSY_MESSAGE.replace('Photo', 'Manual'));
            });

            it('waits for each of two fields, also of the same column', async () => {
                const fields = [addField('busy'), addField('busy')];

                const {insert} = useTables();

                fields[0].setState('free');

                await expectSent(() => insert({item: 'a'}), BUSY_MESSAGE);

                fields[1].remove();

                await expectSent(() => insert({item: 'a'}), true);
            });

            it('does not count a field that was removed, whatever it says later', async () => {
                const field = addField('busy');

                field.remove();
                field.setState('busy');

                const {insert} = useTables();

                await expectSent(() => insert({item: 'a'}), true);
            });

            it('asks for the name of the table first', async () => {
                files.registerFileField('', 'photo', 'Photo').setState('busy');

                await expect(useTables('').insert({})).rejects.toThrow('useTable needs the name of a table first');
            });
        });

        describe('saves an uploaded file again', () => {
            const STORED = {id: 9, isPicture: true, name: 'cat.jpg', size: 5, type: 'image/jpeg'};
            const UPLOAD = {isPicture: true, name: 'cat.jpg', size: 5, type: 'image/jpeg', uploadId: 'upload-1'};

            const useWrites = (key = 'requests') => {
                const {result} = renderHook(() => hooks.useTable(key));

                const {insert, remove, update} = result.current;

                const send = async (write: Promise<unknown>, value?: unknown) => {
                    const call = calls.at(-1)!;

                    if (value instanceof Error) {
                        const refusal = expect(write).rejects.toThrow(value.message);

                        await refuse(call, value.message);
                        await refusal;
                    } else {
                        await answer(call, value);
                    }

                    return call.values;
                };

                return {
                    insert: (values: Record<string, unknown>, value: unknown) => send(insert(values), value),
                    remove: (rowId: number | string) => send(remove(rowId)),
                    update: (rowId: number | string, values: Record<string, unknown>, value: unknown = {id: rowId}) =>
                        send(update(rowId, values), value),
                };
            };

            it('sends the stored file after an update that answered with it', async () => {
                const {update} = useWrites();

                const row = {id: 2, item: 'a', photo: STORED};

                expect(await update(2, {item: 'a', photo: UPLOAD}, row)).toEqual({
                    item: 'a',
                    photo: {uploadId: 'upload-1'},
                });

                for (const item of ['b', 'c']) {
                    expect(await update(2, {item, photo: UPLOAD}, row)).toEqual({item, photo: STORED});
                }
            });

            it('leaves out a column that the app cannot read', async () => {
                const {update} = useWrites();

                await update(2, {item: 'a', photo: UPLOAD}, {id: 2, item: 'a'});

                expect(await update(2, {item: 'b', photo: UPLOAD}, {id: 2, item: 'b'})).toEqual({item: 'b'});
                expect(await update(2, {photo: UPLOAD}, {id: 2, item: 'b'})).toEqual({});
                expect(await update('2', {photo: UPLOAD}, {id: 2, item: 'b'})).toEqual({});
            });

            it('knows the row of an insert by its answer', async () => {
                const {insert, update} = useWrites();

                await insert({photo: UPLOAD}, {id: 7, photo: STORED});

                expect(await update(7, {photo: UPLOAD})).toEqual({photo: STORED});
            });

            it('keeps rows, columns and tables apart', async () => {
                const {insert, update} = useWrites();
                const tools = useWrites('tools');

                const sent = {uploadId: 'upload-1'};

                await update(2, {photo: UPLOAD}, {id: 2, photo: STORED});

                expect(await update(3, {photo: UPLOAD}, new Error('gone'))).toEqual({photo: sent});
                expect(await update(2, {manual: UPLOAD}, new Error('gone'))).toEqual({manual: sent});
                expect(await tools.update(2, {photo: UPLOAD}, new Error('gone'))).toEqual({photo: sent});
                expect(await insert({photo: UPLOAD}, new Error('gone'))).toEqual({photo: sent});
                expect(await update(2, {photo: {...UPLOAD, uploadId: 'upload-2'}}, new Error('gone'))).toEqual({
                    photo: {uploadId: 'upload-2'},
                });
                expect(await update(2, {photo: UPLOAD})).toEqual({photo: STORED});
            });

            it('remembers nothing after a refused save', async () => {
                const {update} = useWrites();

                await update(2, {photo: UPLOAD}, new Error('Broken'));

                expect(await update(2, {photo: UPLOAD})).toEqual({photo: {uploadId: 'upload-1'}});
            });

            it.each([
                ['null', null],
                ['another upload', {...UPLOAD, uploadId: 'upload-2'}],
                ['a stored file', {...STORED, id: 10}],
            ])('forgets the upload after %s was saved there', async (_, photo) => {
                const {update} = useWrites();

                await update(2, {photo: UPLOAD}, {id: 2, photo: STORED});
                await update(2, {item: 'b'}, {id: 2, photo: STORED});

                expect(await update(2, {photo: UPLOAD})).toEqual({photo: STORED});

                await update(2, {photo});

                expect(await update(2, {photo: UPLOAD})).toEqual({photo: {uploadId: 'upload-1'}});
            });

            it('forgets the uploads of a deleted row', async () => {
                const {remove, update} = useWrites();

                await update(2, {photo: UPLOAD}, {id: 2, photo: STORED});
                await update(3, {photo: {...UPLOAD, uploadId: 'upload-3'}}, {id: 3, photo: STORED});
                await remove(2);

                expect(await update(2, {photo: UPLOAD})).toEqual({photo: {uploadId: 'upload-1'}});
                expect(await update(3, {photo: {...UPLOAD, uploadId: 'upload-3'}})).toEqual({photo: STORED});
            });

            describe('when the next save starts before the answer', () => {
                const ROW = {id: 2, photo: STORED};
                const SENT = {uploadId: 'upload-1'};

                const useQuickWrites = () => {
                    const {result} = renderHook(() => hooks.useTable('requests'));

                    const {insert, remove, update} = result.current;

                    calls.length = 0;

                    const start = (write: Promise<unknown>) => {
                        void write.catch(() => undefined);

                        return write;
                    };

                    return {
                        insert: (values: Record<string, unknown>) => start(insert(values)),
                        remove: (rowId: number) => start(remove(rowId)),
                        update: (rowId: number | string, values: Record<string, unknown>) =>
                            start(update(rowId, values)),
                    };
                };

                const getWrites = () =>
                    calls
                        .filter(({method}) => method !== 'list')
                        .map(({method, rowId, values}) => [method, rowId, values]);

                const findWrite = (index: number) => calls.filter(({method}) => method !== 'list')[index];

                it('waits for the save of the upload and then sends the stored file', async () => {
                    const {update} = useQuickWrites();

                    void update(2, {photo: UPLOAD});

                    const secondWrite = update('2', {item: 'b', photo: UPLOAD});

                    await act(async () => undefined);

                    expect(getWrites()).toEqual([['update', 2, {photo: SENT}]]);

                    await answer(findWrite(0), ROW);

                    expect(getWrites().slice(1)).toEqual([['update', '2', {item: 'b', photo: STORED}]]);

                    await answer(findWrite(1), {...ROW, item: 'b'});

                    for (const call of getCalls('list')) {
                        await answer(call, PAGE);
                    }

                    await expect(secondWrite).resolves.toEqual({...ROW, item: 'b'});
                });

                it('sends the upload again after a save that failed, one save after the other', async () => {
                    const {update} = useQuickWrites();

                    const firstWrite = update(2, {item: 'a', photo: UPLOAD});

                    void update(2, {item: 'b', photo: UPLOAD});
                    void update(2, {item: 'c', photo: UPLOAD});

                    await refuse(findWrite(0), 'Broken');
                    await expect(firstWrite).rejects.toThrow('Broken');

                    expect(getWrites().slice(1)).toEqual([['update', 2, {item: 'b', photo: SENT}]]);

                    await answer(findWrite(1), ROW);

                    expect(getWrites().slice(2)).toEqual([['update', 2, {item: 'c', photo: STORED}]]);
                });

                it('keeps the order of a save without the file', async () => {
                    const {update} = useQuickWrites();

                    void update(2, {photo: UPLOAD});
                    void update(2, {photo: null});
                    void update(2, {photo: UPLOAD});

                    await answer(findWrite(0), ROW);

                    expect(getWrites().slice(1)).toEqual([['update', 2, {photo: null}]]);

                    await answer(findWrite(1), {id: 2, photo: null});

                    expect(getWrites().slice(2)).toEqual([['update', 2, {photo: SENT}]]);
                });

                it('does not wait for a save without an upload that waited itself', async () => {
                    const {update} = useQuickWrites();

                    void update(2, {photo: UPLOAD});
                    void update(2, {item: 'b'});

                    await answer(findWrite(0), ROW);

                    void update(2, {item: 'c'});

                    expect(getWrites().slice(1)).toEqual([
                        ['update', 2, {item: 'b'}],
                        ['update', 2, {item: 'c'}],
                    ]);
                });

                it('lets everything else go at once', async () => {
                    const {insert, remove, update} = useQuickWrites();

                    void update(2, {item: 'a'});
                    void update(2, {photo: UPLOAD});
                    void update(3, {photo: {...UPLOAD, uploadId: 'upload-3'}});
                    void update(4, {item: 'd'});
                    void insert({photo: {...UPLOAD, uploadId: 'upload-4'}});
                    void remove(2);

                    expect(getWrites().map(([method, rowId]) => `${method} ${rowId}`)).toEqual([
                        'update 2',
                        'update 2',
                        'update 3',
                        'update 4',
                        'insert undefined',
                        'delete 2',
                    ]);
                });

                it('leaves the answer for a row that was removed meanwhile to the server', async () => {
                    const {remove, update} = useQuickWrites();

                    void update(2, {photo: UPLOAD});

                    const secondWrite = update(2, {photo: UPLOAD});

                    void remove(2);

                    await answer(findWrite(1), null);

                    expect(getWrites()).toHaveLength(2);

                    await refuse(findWrite(0), 'The row does not exist');

                    expect(getWrites().slice(2)).toEqual([['update', 2, {photo: SENT}]]);

                    await refuse(findWrite(2), 'The row does not exist');
                    await expect(secondWrite).rejects.toThrow('The row does not exist');
                });

                it('waits for at most a minute', async () => {
                    vi.useFakeTimers();

                    const {update} = useQuickWrites();

                    void update(2, {photo: UPLOAD});
                    void update(2, {item: 'b'});

                    await advance(59_999);

                    expect(getWrites()).toHaveLength(1);

                    await advance(1);

                    expect(getWrites().slice(1)).toEqual([['update', 2, {item: 'b'}]]);

                    await answer(findWrite(1), {id: 2, item: 'b'});

                    void update(2, {item: 'c'});

                    expect(getWrites()).toHaveLength(3);
                });
            });

            it('remembers the last 1,000 uploads', async () => {
                const {forgetSavedUploads, rememberSavedUploads, replaceSavedUploads} = await import('../savedUploads');

                const toRequest = (rowId: number) =>
                    ({
                        key: 'requests',
                        method: 'update',
                        rowId,
                        values: {photo: {uploadId: `upload-${rowId}`}},
                    }) as const;

                for (let rowId = 1; rowId <= 1001; rowId++) {
                    rememberSavedUploads(toRequest(rowId), {id: rowId});
                }

                expect(replaceSavedUploads(toRequest(1)).values).toEqual({photo: {uploadId: 'upload-1'}});
                expect(replaceSavedUploads(toRequest(2)).values).toEqual({});

                forgetSavedUploads('requests', 2);

                expect(replaceSavedUploads(toRequest(2)).values).toEqual({photo: {uploadId: 'upload-2'}});
            });
        });

        it('filters by the id of a linked row', () => {
            const customer = {id: 3, label: 'ana', values: {city: 'split'}};

            renderHook(() => hooks.useTable('requests', {filter: {customer}}));
            renderHook(() => hooks.useTable('requests', {filter: {customer: {ne: {...customer, id: '4'}}}}));

            expect(calls.map(({query}) => query)).toEqual([
                {conditions: [[{column: 'customer', operation: 'EQUALS', value: 3}]]},
                {conditions: [[{column: 'customer', operation: 'NOT_EQUALS', value: '4'}]]},
            ]);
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

            await waitFor(() =>
                expect(getCalls('list').map(({query}) => query!.conditions![0][0].value)).toEqual([
                    'Waiting',
                    'Approved',
                    'Approved',
                ])
            );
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

            const {insert, loadAll, reload, remove, update} = result.current;

            rerender();

            expect(calls).toHaveLength(1);
            expect(result.current).toMatchObject({insert, loadAll, reload, remove, update});
        });

        it('keeps the functions that write and reload when the filter changes', () => {
            const {rerender, result} = renderHook(({status}) => hooks.useTable('requests', {filter: {status}}), {
                initialProps: {status: 'Waiting'},
            });

            const {insert, reload, remove, update} = result.current;

            rerender({status: 'Approved'});

            expect(calls).toHaveLength(2);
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

            await waitFor(() => expect(removed).toHaveBeenCalled());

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

            await waitFor(() => expect(getCalls('list')).toHaveLength(listCount + 1));
        });

        it('drops the rows of the old table in the render that changes the key', async () => {
            const renders: unknown[] = [];

            const {rerender, result} = renderHook(
                ({tableKey}) => {
                    const table = hooks.useTable(tableKey);

                    renders.push([tableKey, table.isLoading, table.rows.length, table.total]);

                    return table;
                },
                {initialProps: {tableKey: 'requests'}}
            );

            await answer(calls[0], PAGE);

            const {update: updateRequest} = result.current;

            renders.length = 0;

            rerender({tableKey: 'tasks'});

            expect(renders.length).toBeGreaterThan(0);
            expect(renders.every((render) => JSON.stringify(render) === '["tasks",true,0,0]')).toBe(true);

            act(() => {
                void updateRequest(1, {item: 'y'});
            });

            expect(calls.at(-1)).toMatchObject({key: 'requests', method: 'update', rowId: 1});

            await refuse(getCalls('list')[1], 'The call failed');

            expect(result.current).toMatchObject({isLoading: false, rows: [], total: 0});
            expect(result.current.error!.message).toBe('The call failed');
        });

        it('keeps the rows when only the options change', async () => {
            const {rerender, result} = renderHook(({offset}) => hooks.useTable('requests', {offset}), {
                initialProps: {offset: 0},
            });

            await answer(calls[0], PAGE);

            rerender({offset: 50});

            expect(result.current).toMatchObject({...PAGE, isLoading: false});
        });

        it('does not say that it loads when the filter changes', async () => {
            const {rerender, result} = renderHook(({status}) => hooks.useTable('requests', {filter: {status}}), {
                initialProps: {status: 'open'},
            });

            await refuse(calls[0], 'The call failed');

            rerender({status: 'closed'});

            expect(result.current).toMatchObject({error: new Error('The call failed'), isLoading: false});

            await answer(calls[1], PAGE);

            rerender({status: 'late'});

            expect(calls).toHaveLength(3);
            expect(result.current).toMatchObject({...PAGE, error: null, isLoading: false});
        });

        it('refreshes every mounted table with the key once after writes that finish together', async () => {
            const first = renderHook(() => hooks.useTable('requests'));
            const second = renderHook(() => hooks.useTable('requests', {limit: 5}));
            const gone = renderHook(() => hooks.useTable('requests', {limit: 7}));

            renderHook(() => hooks.useTable('tasks'));

            for (const call of [...calls]) {
                await answer(call, PAGE);
            }

            gone.unmount();

            const written = vi.fn();

            act(() => {
                void first.result.current.insert({item: 'a'}).then(written);
                void first.result.current.insert({item: 'b'}).then(written);
                void second.result.current.remove(1).then(written);
            });

            const writeCalls = calls.slice(4);

            calls.length = 0;

            for (const call of writeCalls) {
                await answer(call, {});
            }

            await waitFor(() => expect(calls).toHaveLength(2));

            expect(calls.map(({key, method, query}) => [key, method, query!.limit])).toEqual([
                ['requests', 'list', undefined],
                ['requests', 'list', 5],
            ]);

            const rows = [{id: 2, item: 'b'}];

            await answer(calls[0], {rows, total: 1});

            expect(written).not.toHaveBeenCalled();

            await answer(calls[1], {rows, total: 1});

            await waitFor(() => expect(written).toHaveBeenCalledTimes(3));

            expect(first.result.current.rows).toEqual(rows);
            expect(second.result.current.rows).toEqual(rows);
            expect(calls).toHaveLength(2);
        });

        it('refreshes the other tables when the writing component is gone', async () => {
            const list = renderHook(() => hooks.useTable('requests'));
            const dialog = renderHook(() => hooks.useTable('requests', {limit: 1}));

            act(() => {
                void dialog.result.current.insert({item: 'a'});
            });

            dialog.unmount();

            const [insertCall] = getCalls('insert');

            calls.length = 0;

            await answer(insertCall, {id: 2});
            await waitFor(() => expect(calls).toHaveLength(1));
            await answer(calls[0], PAGE);

            expect(list.result.current.rows).toEqual(PAGE.rows);
        });

        it.each([
            ['a filter', (count: number) => ({filter: {createdAt: {lt: count}}})],
            ['a sort', (count: number) => ({sort: {column: `column${count}`}})],
            ['an option it does not know', (count: number) => ({asOf: count, limit: 50})],
            ['a page and a filter', (count: number) => ({filter: {createdAt: {lt: count}}, offset: count})],
        ])('slows down %s that changes on every render and says so once', async (_, createOptions) => {
            vi.useFakeTimers();

            let renderCount = 0;

            const {result} = renderHook(() => hooks.useTable('requests', createOptions(++renderCount)));

            const answered = new Set<number>();

            const answerAll = async (milliseconds: number) => {
                for (let elapsed = 0; elapsed < milliseconds; elapsed += 20) {
                    const openCall = getCalls('list').find(({id}) => !answered.has(id));

                    if (openCall) {
                        answered.add(openCall.id);

                        await answer(openCall, PAGE);
                    }

                    await advance(20);
                }
            };

            await answerAll(2000);

            expect(getCalls('list').length).toBeLessThanOrEqual(12);

            const listCount = getCalls('list').length;

            await answerAll(20_000);

            expect(getCalls('list').length - listCount).toBeGreaterThanOrEqual(9);
            expect(getCalls('list').length - listCount).toBeLessThanOrEqual(11);

            const errors = (calls as unknown as {kind: string; message: string}[]).filter(({kind}) => kind === 'error');

            expect(errors.map(({message}) => message)).toEqual([
                "useTable('requests') gets different options on every render, so it loads its rows again and again. Keep values such as new Date() in state or useMemo.",
            ]);
            expect(result.current.rows).toEqual(PAGE.rows);
        });

        it('does not take reading page after page for a loop', async () => {
            vi.useFakeTimers();

            let setOptions: (options: {limit: number; offset: number}) => void = () => undefined;

            renderHook(() => {
                const [options, setCurrentOptions] = useState({limit: 50, offset: 0});

                setOptions = setCurrentOptions;

                return hooks.useTable('requests', {filter: {status: 'Waiting'}, ...options});
            });

            for (let page = 1; page <= 30; page++) {
                await answer(getCalls('list').at(-1)!, PAGE);
                await act(async () => setOptions({limit: page % 2 ? 100 : 50, offset: page * 50}));
                await advance(20);
            }

            expect(getCalls('list').map(({query}) => (query as TableQueryI | undefined)?.offset)).toEqual(
                Array.from({length: 31}, (_, page) => page * 50)
            );
            expect((calls as unknown as {kind: string}[]).filter(({kind}) => kind === 'error')).toEqual([]);
        });

        it('stays slow when a clock also draws the component again', async () => {
            vi.useFakeTimers();

            let renderCount = 0;

            const {rerender} = renderHook(() => hooks.useTable('requests', {filter: {createdAt: {lt: ++renderCount}}}));

            for (let elapsed = 0; elapsed < 30_000; elapsed += 20) {
                await answer(getCalls('list').at(-1)!, PAGE);
                await advance(20);

                if (elapsed % 1500 === 0) {
                    rerender();
                }
            }

            expect(getCalls('list').length).toBeLessThanOrEqual(30);
        });

        it('does not wait for a slow write for more than a second', async () => {
            vi.useFakeTimers();

            const {result} = renderHook(() => hooks.useTable('requests'));

            await answer(calls[0], PAGE);

            const refused = vi.fn();

            act(() => {
                void result.current.insert({item: 'a'});
                result.current.insert({item: 'b'}).catch(refused);
            });

            await answer(getCalls('insert')[0], {id: 2});

            expect(getCalls('list')).toHaveLength(1);

            await advance(1000);

            expect(getCalls('list')).toHaveLength(2);

            await refuse(getCalls('insert')[1], 'Refused');

            expect(refused).toHaveBeenCalledWith(new Error('Refused'));
            expect(getCalls('list')).toHaveLength(2);
        });

        it('loads without delay while a person types', async () => {
            vi.useFakeTimers();

            const {acknowledgeEvent} = await import('../operationQueue');

            const {rerender} = renderHook(({text}) => hooks.useTable('requests', {filter: {item: {contains: text}}}), {
                initialProps: {text: 'x'},
            });

            for (let length = 2; length <= 60; length++) {
                acknowledgeEvent(length);

                rerender({text: 'x'.repeat(length)});

                expect(getCalls('list')).toHaveLength(length);

                await advance(50);
            }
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
                        comment: {ne: ''},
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
                        {column: 'comment', operation: 'NOT_EMPTY'},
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

        it.each([undefined, null, '', {limit: 5}])('gives an error once for the key %j', async (key) => {
            let renderCount = 0;

            const {result} = renderHook(() => {
                renderCount++;

                return hooks.useTable((typeof key === 'object' && key ? {...key} : key) as string);
            });

            for (let round = 0; round < 20; round++) {
                await act(async () => undefined);
            }

            const message = "useTable needs the name of a table first, such as useTable('requests').";

            expect(result.current).toMatchObject({isLoading: false, rows: []});
            expect(result.current.error!.message).toBe(message);
            expect(renderCount).toBeLessThanOrEqual(3);

            await expect(result.current.insert({item: 'x'})).rejects.toThrow(message);
            await expect(result.current.update(1, {item: 'x'})).rejects.toThrow(message);
            await expect(result.current.remove(1)).rejects.toThrow(message);
            await expect(result.current.loadAll()).rejects.toThrow(message);
            expect(calls).toEqual([]);
        });

        it.each([
            ['a BigInt', () => ({amount: BigInt(1)})],
            [
                'a circular value',
                () => {
                    const filter: Record<string, unknown> = {};

                    filter.item = filter;

                    return filter;
                },
            ],
        ])('gives an error for options with %s', async (_, createFilter) => {
            const {result} = renderHook(() => hooks.useTable('requests', {filter: createFilter()}));

            await act(async () => undefined);

            const message =
                "The options of useTable('requests') cannot be read. Options hold plain values only: text, numbers, " +
                'true, false, null and dates.';

            expect(result.current).toMatchObject({isLoading: false, rows: []});
            expect(result.current.error!.message).toBe(message);
            await expect(result.current.loadAll()).rejects.toThrow(message);
            expect(calls).toEqual([]);
        });
    });

    describe('loadAll', () => {
        const LIMIT_MESSAGE = 'The table has more than 5,000 matching rows. Narrow the filter.';

        const createPage = (firstId: number, count: number, total: number) => ({
            rows: Array.from({length: count}, (_, index) => ({id: firstId + index})),
            total,
        });

        const startLoadAll = async (options?: TableOptionsI) => {
            const {result} = renderHook(() => hooks.useTable('requests', options));

            await answer(calls[0], PAGE);

            calls.length = 0;

            const settled = vi.fn();

            const promise = result.current.loadAll();

            promise.then(settled, settled);

            return {promise, result, settled};
        };

        const loadSorted = async (rows: unknown[], sort: TableOptionsI['sort']) => {
            const {promise} = await startLoadAll({sort});

            await answer(calls[0], {rows, total: rows.length});

            const sortedRows = await promise;

            expect(summaries.findNote(sortedRows)).toBeUndefined();

            return sortedRows.map(({id}) => id);
        };

        it('loads page after page by id with the filter and without limit and offset', async () => {
            const {promise} = await startLoadAll({
                filter: {status: 'Waiting'},
                limit: 5,
                offset: 10,
                sort: {column: 'status', direction: 'desc'},
            });

            const statusCondition = {column: 'status', operation: 'EQUALS', value: 'Waiting'};
            const sorts = [{column: 'id', direction: 'ASC'}];

            expect(calls).toHaveLength(1);
            expect(calls[0]).toMatchObject({key: 'requests', method: 'list'});
            expect(calls[0].query).toEqual({conditions: [[statusCondition]], limit: 200, sorts});

            await answer(calls[0], createPage(1, 200, 201));

            expect(calls).toHaveLength(2);
            expect(calls[1].query).toEqual({
                conditions: [[statusCondition, {column: 'id', operation: 'GREATER', value: 200}]],
                limit: 200,
                sorts,
            });

            await answer(calls[1], createPage(201, 1, 1));

            const rows = await promise;

            expect(rows.map(({id}) => id)).toEqual(Array.from({length: 201}, (_, index) => index + 1));
            expect(calls).toHaveLength(2);
        });

        it('passes an id that came as text back as text, also without a filter', async () => {
            const {promise} = await startLoadAll();

            const {rows} = createPage(1, 199, 200);

            await answer(calls[0], {rows: [...rows, {id: '9007199254740993'}], total: 200});

            expect(calls[1].query!.conditions).toEqual([
                [{column: 'id', operation: 'GREATER', value: '9007199254740993'}],
            ]);

            await answer(calls[1], {rows: [], total: 0});

            await expect(promise).resolves.toHaveLength(200);
        });

        it('refuses a total above 5,000 without another page', async () => {
            const {promise, settled} = await startLoadAll();

            await answer(calls[0], createPage(1, 200, 5001));

            expect(settled).toHaveBeenCalled();
            await expect(promise).rejects.toThrow(LIMIT_MESSAGE);
            expect(calls).toHaveLength(1);
        });

        it.each([0, 1])('takes 5,000 rows, and %i more that came on the way', async (additionalCount) => {
            const {promise, settled} = await startLoadAll();

            for (let page = 0; page < 25; page++) {
                await answer(calls[page], createPage(page * 200 + 1, 200, 5000 - page * 200));
            }

            expect(calls).toHaveLength(26);
            expect(settled).not.toHaveBeenCalled();

            await answer(calls[25], createPage(5001, additionalCount, additionalCount));

            if (additionalCount === 0) {
                await expect(promise).resolves.toHaveLength(5000);
            } else {
                await expect(promise).rejects.toThrow(LIMIT_MESSAGE);
            }

            expect(calls).toHaveLength(26);
        });

        it.each([
            ['asc', [3, 5, 2, 1, 4]],
            ['desc', [1, 2, 5, 3, 4]],
        ] as const)('sorts a column with a number by value, %s', async (direction, ids) => {
            const rows = [
                {amount: '1234567890.123456789', id: 1},
                {amount: 10, id: 2},
                {amount: -5, id: 3},
                {amount: null, id: 4},
                {amount: 9, id: 5},
            ];

            await expect(loadSorted(rows, {column: 'amount', direction})).resolves.toEqual(ids);
        });

        it.each([
            ['asc', [2, 1, 5, 3, 4]],
            ['desc', [3, 1, 5, 2, 4]],
        ] as const)('sorts digits in a text column as text and keeps equal ones by id, %s', async (direction, ids) => {
            const rows = [
                {code: '20', id: 1},
                {code: '100', id: 2},
                {code: '3', id: 3},
                {code: null, id: 4},
                {code: '20', id: 5},
            ];

            await expect(loadSorted(rows, {column: 'code', direction})).resolves.toEqual(ids);
        });

        it.each([
            ['asc', [3, 5, 1, 4, 2]],
            ['desc', [4, 1, 5, 3, 2]],
        ] as const)('sorts linked rows by their labels, %s', async (direction, ids) => {
            const toLink = (id: number, label: string) => ({id, label, values: {}});

            const rows = [
                {customer: toLink(1, 'smith'), id: 1},
                {customer: null, id: 2},
                {customer: toLink(9, 'adams'), id: 3},
                {customer: toLink(2, 'young'), id: 4},
                {customer: toLink(5, 'baker'), id: 5},
            ];

            await expect(loadSorted(rows, {column: 'customer', direction})).resolves.toEqual(ids);
        });

        it('sorts ascending without a direction', async () => {
            const rows = [
                {id: 1, item: 'Desk'},
                {id: 2, item: 'chair'},
            ];

            await expect(loadSorted(rows, {column: 'item'})).resolves.toEqual([2, 1]);
        });

        it('changes nothing on screen and loads nothing again', async () => {
            const {promise, result} = await startLoadAll();

            const {isLoading, rows, total} = result.current;

            await answer(calls[0], createPage(1, 3, 3));
            await promise;

            expect(result.current).toMatchObject({error: null, isLoading, total});
            expect(result.current.rows).toBe(rows);
            expect(calls).toHaveLength(1);
        });

        it('rejects with the message of a failed page and leaves the table alone', async () => {
            const {promise, result, settled} = await startLoadAll();

            await answer(calls[0], createPage(1, 200, 300));
            await refuse(calls[1], 'The call failed');

            expect(settled).toHaveBeenCalledWith(new Error('The call failed'));
            await expect(promise).rejects.toThrow('The call failed');
            expect(result.current).toMatchObject({...PAGE, error: null});
        });
    });

    describe('useSummary', () => {
        const MEASURES = {total: 'count'} as const;
        const TIME_ZONE = Intl.DateTimeFormat().resolvedOptions().timeZone;

        const toAnswer = (total: number, timeZone = TIME_ZONE) => ({
            groups: [{keys: {status: 'open'}, values: {total}}],
            isTruncated: false,
            timeZone,
        });

        const toGroups = (total: number) => [{status: 'open', total}];

        const getErrorMessages = () =>
            (calls as unknown as {kind: string; message: string}[])
                .filter(({kind}) => kind === 'error')
                .map(({message}) => message);

        const renderStatus = (status = 'open') =>
            renderHook(
                ({summaryKey, ...filter}) =>
                    hooks.useSummary(summaryKey, {filter, groupBy: 'status', measures: MEASURES}),
                {initialProps: {status, summaryKey: 'requests'}}
            );

        const getStatuses = () => getCalls('summarize').map(({query}) => query!.conditions![0][0].value);

        const startReload = (reload: () => Promise<void>) => {
            const reloaded = vi.fn();

            act(() => {
                void reload().then(reloaded);
            });

            return reloaded;
        };

        it('sends the groupings and measures with the zone of the browser and gives flat groups', async () => {
            const {result} = renderHook(() =>
                hooks.useSummary('requests', {
                    groupBy: [{column: 'created', unit: 'month'}, 'status'],
                    measures: {cost: {sum: 'amount'}, total: 'count'},
                })
            );

            expect(result.current).toMatchObject({
                error: null,
                groups: [],
                isLoading: true,
                isTruncated: false,
                timeZone: TIME_ZONE,
            });
            expect(calls).toEqual([
                {
                    id: expect.any(Number),
                    key: 'requests',
                    kind: 'call',
                    method: 'summarize',
                    query: {
                        groupBy: [{column: 'created', unit: 'MONTH'}, {column: 'status'}],
                        measures: [
                            {column: 'amount', function: 'SUM', name: 'cost'},
                            {function: 'COUNT', name: 'total'},
                        ],
                        timeZone: TIME_ZONE,
                    },
                    version: 1,
                },
            ]);

            await answer(calls[0], {
                groups: [{keys: {created: '2026-12-01', status: 'open'}, values: {cost: 12.5, total: 12}}],
                isTruncated: true,
                timeZone: 'UTC',
            });

            expect(result.current).toEqual({
                error: null,
                groups: [{cost: 12.5, created: '2026-12-01', status: 'open', total: 12}],
                isLoading: false,
                isTruncated: true,
                reload: expect.any(Function),
                timeZone: 'UTC',
            });
        });

        it('gives a group by a link its label and its id', async () => {
            const {result} = renderHook(() =>
                hooks.useSummary('requests', {
                    groupBy: [{column: 'created', unit: 'month'}, 'customer'],
                    measures: MEASURES,
                })
            );

            await answer(calls[0], {
                groups: [
                    {keys: {created: '2026-12-01', customer: {id: 1, label: 'smith'}}, values: {total: 2}},
                    {keys: {created: '2026-12-01', customer: {id: '3', label: 'smith'}}, values: {total: 1}},
                    {keys: {created: null, customer: null}, values: {total: 4}},
                ],
                isTruncated: false,
                timeZone: TIME_ZONE,
            });

            expect(result.current.groups).toEqual([
                {created: '2026-12-01', customer: 'smith', customerId: 1, total: 2},
                {created: '2026-12-01', customer: 'smith', customerId: '3', total: 1},
                {created: null, customer: null, customerId: null, total: 4},
            ]);
        });

        it('leaves a measure alone that has the name of an id beside dates without a value', async () => {
            const {result} = renderHook(() =>
                hooks.useSummary('requests', {
                    groupBy: {column: 'created', unit: 'day'},
                    measures: {createdId: 'count'},
                })
            );

            await answer(calls[0], {
                groups: [{keys: {created: null}, values: {createdId: 4}}],
                isTruncated: false,
                timeZone: TIME_ZONE,
            });

            expect(result.current.groups).toEqual([{created: null, createdId: 4}]);
        });

        it('gives the id null when no row has a link', async () => {
            const {result} = renderHook(() => hooks.useSummary('requests', {groupBy: 'customer', measures: MEASURES}));

            await answer(calls[0], {
                groups: [{keys: {customer: null}, values: {total: 4}}],
                isTruncated: false,
                timeZone: TIME_ZONE,
            });

            expect(result.current.groups).toEqual([{customer: null, customerId: null, total: 4}]);
        });

        it.each([
            ['a measure', {groupBy: 'customer', measures: {customerId: 'count'}}],
            ['the second grouping', {groupBy: ['customer', 'customerId'], measures: MEASURES}],
            ['the first grouping', {groupBy: ['customerId', 'customer'], measures: MEASURES}],
        ] as const)('refuses %s with the name of the id of a link', async (_, options) => {
            const {result} = renderHook(() =>
                hooks.useSummary('requests', options as unknown as Parameters<typeof hooks.useSummary>[1])
            );

            await waitFor(() =>
                expect(result.current.error?.message).toBe(
                    "The name 'customerId' is kept for the id of 'customer'. Use another name."
                )
            );

            expect(calls).toEqual([]);
        });

        it('takes a measure with such a name beside a period', () => {
            renderHook(() =>
                hooks.useSummary('requests', {
                    groupBy: {column: 'created', unit: 'day'},
                    measures: {createdId: 'count'},
                })
            );

            expect(getCalls('summarize')).toHaveLength(1);
        });

        it('translates every function and unit, the filter, the sort and the limit', () => {
            renderHook(() =>
                hooks.useSummary('requests', {
                    filter: {amount: {gt: 1}, note: undefined, status: 'open'},
                    groupBy: {column: 'created', unit: 'week'},
                    limit: 20,
                    measures: {
                        average: {average: 'amount'},
                        highest: {max: 'amount'},
                        lowest: {min: 'amount'},
                        total: 'count',
                    },
                    sort: {column: 'total', direction: 'desc'},
                })
            );

            expect(calls[0].query).toEqual({
                conditions: [
                    [
                        {column: 'amount', operation: 'GREATER', value: 1},
                        {column: 'status', operation: 'EQUALS', value: 'open'},
                    ],
                ],
                groupBy: [{column: 'created', unit: 'WEEK'}],
                limit: 20,
                measures: [
                    {column: 'amount', function: 'AVERAGE', name: 'average'},
                    {column: 'amount', function: 'MAXIMUM', name: 'highest'},
                    {column: 'amount', function: 'MINIMUM', name: 'lowest'},
                    {function: 'COUNT', name: 'total'},
                ],
                sorts: [{column: 'total', direction: 'DESC'}],
                timeZone: TIME_ZONE,
            });
        });

        it.each([
            ['nothing', {}],
            ['undefined', {filter: undefined, groupBy: undefined, limit: undefined, sort: undefined}],
            ['null', {filter: null, groupBy: null, limit: null, sort: null}],
            ['empty', {filter: {}, groupBy: []}],
        ])('leaves out options that are %s', (_, options) => {
            renderHook(() =>
                hooks.useSummary('requests', {...options, measures: MEASURES} as Parameters<typeof hooks.useSummary>[1])
            );

            expect(Object.keys(calls[0].query!).sort()).toEqual(['measures', 'timeZone']);
        });

        it('sends calls that the viewer accepts', async () => {
            const {toCallRequest} = await import('../../viewer/frameCalls');

            renderHook(() => hooks.useSummary('requests', {measures: MEASURES}));
            renderHook(() =>
                hooks.useSummary('requests', {
                    filter: {note: null, status: 'open'},
                    groupBy: ['status', {column: 'created', unit: 'day'}],
                    limit: 5,
                    measures: {cost: {sum: 'amount'}, total: 'count'},
                    sort: {column: 'cost'},
                })
            );

            expect(calls.map((call) => toCallRequest({...call}))).toEqual(
                calls.map(({key, method, query}) => ({key, method, query}))
            );
        });

        it('keeps the groups while it loads again and when that fails', async () => {
            const {result} = renderStatus();

            await answer(calls[0], toAnswer(1));

            startReload(result.current.reload);

            expect(result.current).toMatchObject({groups: toGroups(1), isLoading: false});

            await refuse(calls[1], 'The call failed');

            expect(result.current).toMatchObject({groups: toGroups(1), isLoading: false});
            expect(result.current.error!.message).toBe('The call failed');

            startReload(result.current.reload);

            await answer(calls[2], toAnswer(2));

            expect(result.current).toMatchObject({error: null, groups: toGroups(2)});
        });

        it.each([
            ['insert', (table: ReturnType<typeof hooks.useTable>) => table.insert({item: 'x'})],
            ['update', (table: ReturnType<typeof hooks.useTable>) => table.update(1, {item: 'x'})],
            ['delete', (table: ReturnType<typeof hooks.useTable>) => table.remove(1)],
        ])('loads again after %s, which waits for the table and not for the summary', async (method, write) => {
            const table = renderHook(() => hooks.useTable('requests'));
            const summary = renderStatus();

            await answer(calls[0], PAGE);
            await answer(calls[1], toAnswer(1));

            const written = vi.fn();

            act(() => {
                void write(table.result.current).then(written);
            });

            await answer(getCalls(method)[0], {});
            await waitFor(() => expect(getCalls('summarize')).toHaveLength(2));

            expect(getCalls('list')).toHaveLength(2);
            expect(written).not.toHaveBeenCalled();

            await answer(getCalls('list')[1], PAGE);
            await waitFor(() => expect(written).toHaveBeenCalled());

            expect(summary.result.current).toMatchObject({groups: toGroups(1), isLoading: false});

            await answer(getCalls('summarize')[1], toAnswer(2));

            expect(summary.result.current.groups).toEqual(toGroups(2));
        });

        it('does not load again after a write to another table', async () => {
            const table = renderHook(() => hooks.useTable('tasks'));

            renderStatus();

            await answer(calls[0], PAGE);
            await answer(calls[1], toAnswer(1));

            act(() => {
                void table.result.current.remove(1);
            });

            await answer(getCalls('delete')[0], {});
            await waitFor(() => expect(getCalls('list')).toHaveLength(2));

            expect(getCalls('summarize')).toHaveLength(1);
        });

        it('sends only the last of 30 selections made during one open call', async () => {
            vi.useFakeTimers();

            const {rerender, result} = renderStatus('0');

            for (let status = 1; status <= 30; status++) {
                rerender({status: String(status), summaryKey: 'requests'});
            }

            expect(getStatuses()).toEqual(['0']);

            await answer(calls[0], toAnswer(1));

            expect(getStatuses()).toEqual(['0', '30']);
            expect(result.current).toMatchObject({groups: [], isLoading: true});

            await answer(calls[1], toAnswer(2));
            await advance(10_000);

            expect(result.current).toMatchObject({groups: toGroups(2), isLoading: false});
            expect(calls).toHaveLength(2);
        });

        it('sends the new selection after an error of the call for the old one', async () => {
            const {rerender, result} = renderStatus('open');

            rerender({status: 'closed', summaryKey: 'requests'});

            await refuse(calls[0], 'The call failed');

            expect(getStatuses()).toEqual(['open', 'closed']);
            expect(result.current).toMatchObject({error: null, isLoading: true});

            await answer(calls[1], toAnswer(2));

            expect(result.current).toMatchObject({error: null, groups: toGroups(2)});
        });

        it('ends a reload during an open call with the later call', async () => {
            const {result} = renderStatus();

            const reloads = [startReload(result.current.reload), startReload(result.current.reload)];

            expect(calls).toHaveLength(1);

            await answer(calls[0], toAnswer(1));

            expect(calls).toHaveLength(2);
            expect(result.current.groups).toEqual(toGroups(1));
            reloads.forEach((reloaded) => expect(reloaded).not.toHaveBeenCalled());

            await answer(calls[1], toAnswer(2));

            reloads.forEach((reloaded) => expect(reloaded).toHaveBeenCalledTimes(1));
            expect(result.current.groups).toEqual(toGroups(2));
            expect(calls).toHaveLength(2);
        });

        it('forgets everything when it is removed during an open call', async () => {
            const {rerender, result, unmount} = renderStatus();

            await answer(calls[0], toAnswer(1));

            const openReload = startReload(result.current.reload);
            const waitingReload = startReload(result.current.reload);

            rerender({status: 'closed', summaryKey: 'requests'});

            unmount();

            await act(async () => undefined);

            expect(openReload).toHaveBeenCalled();
            expect(waitingReload).toHaveBeenCalled();

            await answer(calls[1], toAnswer(2));

            expect(calls).toHaveLength(2);
            expect(result.current.groups).toEqual(toGroups(1));
        });

        it('forgets the old table when the key changes during an open call', async () => {
            const {rerender, result} = renderStatus();

            await answer(calls[0], toAnswer(1));

            const openReload = startReload(result.current.reload);
            const waitingReload = startReload(result.current.reload);

            rerender({status: 'open', summaryKey: 'tasks'});

            await act(async () => undefined);

            expect(openReload).toHaveBeenCalled();
            expect(waitingReload).toHaveBeenCalled();
            expect(result.current).toMatchObject({groups: [], isLoading: true});

            await answer(calls[1], toAnswer(2));

            expect(result.current).toMatchObject({groups: [], isLoading: true});
            expect(getCalls('summarize').map(({key}) => key)).toEqual(['requests', 'requests', 'tasks']);

            await answer(calls[2], toAnswer(3));

            expect(result.current).toMatchObject({groups: toGroups(3), isLoading: false});
            expect(calls).toHaveLength(3);
        });

        it('works in strict mode', async () => {
            const {result} = renderHook(() => hooks.useSummary('requests', {measures: MEASURES}), {
                wrapper: StrictMode,
            });

            await answer(calls[0], toAnswer(1));
            await answer(calls[1], toAnswer(2));

            expect(result.current).toMatchObject({groups: toGroups(2), isLoading: false});
            expect(calls).toHaveLength(2);
        });

        it('asks once while the options stay the same', async () => {
            const {rerender, result} = renderStatus();

            await answer(calls[0], toAnswer(1));

            const {groups, reload} = result.current;

            rerender({status: 'open', summaryKey: 'requests'});

            expect(calls).toHaveLength(1);
            expect(result.current.groups).toBe(groups);
            expect(result.current.reload).toBe(reload);
        });

        it('does not take a limit that changes for a loop', async () => {
            vi.useFakeTimers();

            const {rerender} = renderHook(({limit}) => hooks.useSummary('requests', {limit, measures: MEASURES}), {
                initialProps: {limit: 1},
            });

            for (let limit = 2; limit <= 30; limit++) {
                await answer(calls.at(-1)!, toAnswer(1));

                rerender({limit});

                await advance(20);
            }

            expect(getCalls('summarize').map(({query}) => query!.limit)).toEqual(
                Array.from({length: 30}, (_, index) => index + 1)
            );
            expect(getErrorMessages()).toEqual([]);
        });

        it.each([20, 1500])(
            'slows down a filter that changes on every render when an answer takes %i ms',
            async (answerTime) => {
                vi.useFakeTimers();

                const {result} = renderHook(() =>
                    hooks.useSummary('requests', {
                        filter: {created: {lt: new Date(performance.now())}},
                        measures: MEASURES,
                    })
                );

                const answered = new Set<number>();

                const answerAll = async (milliseconds: number) => {
                    for (let elapsed = 0; elapsed < milliseconds; elapsed += answerTime) {
                        await advance(answerTime);

                        const openCall = getCalls('summarize').find(({id}) => !answered.has(id));

                        if (openCall) {
                            answered.add(openCall.id);

                            await answer(openCall, toAnswer(1));
                        }
                    }
                };

                await answerAll(answerTime * 20);

                const callCount = getCalls('summarize').length;

                await answerAll(30_000);

                expect(getCalls('summarize').length - callCount).toBeLessThanOrEqual(15);
                expect(getErrorMessages()).toEqual([
                    "useSummary('requests') gets different options on every render, so it loads its rows again and again. Keep values such as new Date() in state or useMemo.",
                ]);
                expect(result.current.groups).toEqual(toGroups(1));
            }
        );

        it('says that it loads while the groups are those of another filter', async () => {
            const {rerender, result} = renderStatus('open');

            await answer(calls[0], toAnswer(1));

            rerender({status: 'closed', summaryKey: 'requests'});

            expect(result.current).toMatchObject({error: null, groups: toGroups(1), isLoading: true});

            await answer(calls[1], toAnswer(2));

            expect(result.current).toMatchObject({error: null, groups: toGroups(2), isLoading: false});
        });

        it('goes on loading when the call for the filter before fails', async () => {
            const {rerender, result} = renderStatus('open');

            await answer(calls[0], toAnswer(1));

            rerender({status: 'closed', summaryKey: 'requests'});
            rerender({status: 'late', summaryKey: 'requests'});

            await refuse(calls[1], 'The call failed');

            expect(getStatuses()).toEqual(['open', 'closed', 'late']);
            expect(result.current).toMatchObject({error: null, groups: toGroups(1), isLoading: true});

            await answer(calls[2], toAnswer(3));

            expect(result.current).toMatchObject({error: null, groups: toGroups(3), isLoading: false});
        });

        it('remembers the query that the groups on screen were asked with', async () => {
            const {rerender, result} = renderHook(
                ({groupBy}) => hooks.useSummary('requests', {groupBy, measures: MEASURES}),
                {initialProps: {groupBy: 'status'}}
            );

            expect(summaries.findSummary(result.current.groups)).toBeUndefined();

            await answer(calls[0], toAnswer(1));

            const expected = {
                hasUtcDays: false,
                isTruncated: false,
                linkColumns: [],
                query: expect.objectContaining({groupBy: [{column: 'status'}]}),
            };

            expect(summaries.findSummary(result.current.groups)).toEqual(expected);

            rerender({groupBy: 'priority'});

            expect(result.current.isLoading).toBe(true);
            expect(summaries.findSummary(result.current.groups)).toEqual(expected);

            await answer(calls[1], {groups: [], isTruncated: false, timeZone: TIME_ZONE});

            expect(result.current.groups).toEqual([]);
            expect(summaries.findSummary(result.current.groups)!.query.groupBy).toEqual([{column: 'priority'}]);
        });

        it('never takes the empty list before the first answer for an answer', async () => {
            const first = renderStatus();

            await answer(calls[0], {groups: [], isTruncated: false, timeZone: TIME_ZONE});

            const second = renderStatus();

            expect(summaries.findSummary(first.result.current.groups)).toBeDefined();
            expect(second.result.current.groups).toEqual([]);
            expect(summaries.findSummary(second.result.current.groups)).toBeUndefined();
        });

        it.each([
            ['UTC', TIME_ZONE !== 'UTC'],
            [TIME_ZONE, false],
        ])('remembers whether days in %s are not those of the browser', async (timeZone, hasUtcDays) => {
            const {result} = renderStatus();

            await answer(calls[0], toAnswer(1, timeZone));

            expect(summaries.findSummary(result.current.groups)!.hasUtcDays).toBe(hasUtcDays);
        });

        it.each([
            [true, 'Not all groups are shown'],
            [false, undefined],
        ])('remembers for its rows whether groups were cut off: %s', async (isTruncated, note) => {
            const {result} = renderStatus();

            await answer(calls[0], {
                groups: [
                    {keys: {status: 'open'}, values: {total: 1}},
                    {keys: {status: 'late'}, values: {total: 2}},
                ],
                isTruncated,
                timeZone: TIME_ZONE,
            });

            const {groups} = result.current;

            expect(summaries.findSummary(groups)!.isTruncated).toBe(isTruncated);
            expect(summaries.findNote(groups.filter(({total}) => total === 2))).toBe(note);
            expect(summaries.findNote([...groups].reverse())).toBe(note);
            expect(summaries.findNote([groups[0]])).toBe(note);
            expect(summaries.findNote(groups.map((group) => ({...group})))).toBeUndefined();
        });

        it('has its groups at once when the first filter comes back before the answer', async () => {
            const {rerender, result} = renderStatus('open');

            await answer(calls[0], toAnswer(1));

            rerender({status: 'closed', summaryKey: 'requests'});

            expect(result.current.isLoading).toBe(true);

            rerender({status: 'open', summaryKey: 'requests'});

            expect(result.current).toMatchObject({groups: toGroups(1), isLoading: false});

            await answer(calls[1], toAnswer(2));

            expect(result.current).toMatchObject({groups: toGroups(1), isLoading: false});

            await answer(calls[2], toAnswer(3));

            expect(result.current).toMatchObject({groups: toGroups(3), isLoading: false});
        });

        it('does not say that it loads for another limit', async () => {
            const {rerender, result} = renderHook(
                ({limit}) => hooks.useSummary('requests', {limit, measures: MEASURES}),
                {initialProps: {limit: 1}}
            );

            await answer(calls[0], toAnswer(1));

            rerender({limit: 2});

            expect(calls).toHaveLength(2);
            expect(result.current).toMatchObject({groups: toGroups(1), isLoading: false});
        });

        it('does not show the error of the old filter for the new one', async () => {
            const {rerender, result} = renderStatus('open');

            await refuse(calls[0], 'The call failed');

            expect(result.current).toMatchObject({error: new Error('The call failed'), isLoading: false});

            rerender({status: 'closed', summaryKey: 'requests'});

            expect(result.current).toMatchObject({error: null, isLoading: true});

            await refuse(calls[1], 'The second call failed');

            expect(result.current).toMatchObject({error: new Error('The second call failed'), isLoading: false});
        });

        it('does not show the error of a function in the filter for the corrected filter', async () => {
            const {rerender, result} = renderHook(
                ({status}) => hooks.useSummary('requests', {filter: {status}, measures: MEASURES}),
                {initialProps: {status: (() => 'open') as unknown}}
            );

            await act(async () => undefined);

            expect(result.current.error).toBeInstanceOf(Error);

            rerender({status: undefined});

            expect(result.current).toMatchObject({error: null, isLoading: true});
        });

        it('does not take a filter that changes every second for a loop', async () => {
            vi.useFakeTimers();

            const {rerender, result} = renderStatus('0');

            await advance(100);
            await answer(getCalls('summarize').at(-1)!, toAnswer(1));
            await advance(900);

            for (let second = 1; second <= 60; second++) {
                rerender({status: String(second), summaryKey: 'requests'});

                await advance(100);

                expect(result.current).toMatchObject({groups: toGroups(1), isLoading: true});

                await answer(getCalls('summarize').at(-1)!, toAnswer(1));

                expect(result.current).toMatchObject({groups: toGroups(1), isLoading: false});

                await advance(900);
            }

            expect(getStatuses()).toEqual(Array.from({length: 61}, (_, second) => String(second)));
            expect(getErrorMessages()).toEqual([]);
        });

        it('hides the groups of the old filter from a person who picks another one while it is slowed down', async () => {
            vi.useFakeTimers();

            const {acknowledgeEvent} = await import('../operationQueue');

            const {rerender, result} = renderStatus('0');

            for (let count = 1; count <= 12; count++) {
                await answer(getCalls('summarize').at(-1)!, toAnswer(1));

                rerender({status: String(count), summaryKey: 'requests'});
            }

            await advance(2000);

            expect(getErrorMessages()).toHaveLength(1);
            expect(getStatuses().at(-1)).toBe('12');

            acknowledgeEvent(1);

            rerender({status: 'picked', summaryKey: 'requests'});

            await answer(getCalls('summarize').at(-1)!, toAnswer(12));

            expect(result.current.groups).toEqual(toGroups(1));
            expect(getStatuses().at(-1)).toBe('picked');

            await answer(getCalls('summarize').at(-1)!, toAnswer(20));

            expect(result.current.groups).toEqual(toGroups(20));
        });

        it('slows down and still shows groups when a clock changes the filter during every call', async () => {
            vi.useFakeTimers();

            const {rerender, result} = renderStatus('0');

            for (let count = 1; count <= 600; count++) {
                rerender({status: String(count), summaryKey: 'requests'});

                await advance(100);

                if (count % 7 === 0) {
                    await answer(getCalls('summarize').at(-1)!, toAnswer(1));
                }
            }

            expect(getCalls('summarize').length).toBeLessThanOrEqual(45);
            expect(getErrorMessages()).toHaveLength(1);
            expect(result.current.groups).toEqual(toGroups(1));
        });

        it.each([
            ['no measures', {measures: {}}, "'count' or {average | max | min | sum: column}"],
            ['measures that are missing', {}, "'count' or {average | max | min | sum: column}"],
            ['measures in a list', {measures: ['count']}, "'count' or {average | max | min | sum: column}"],
            ['an unknown function', {measures: {middle: {median: 'x'}}}, 'average | max | min | sum'],
            ['an inherited function', {measures: {middle: {constructor: 'x'}}}, 'average | max | min | sum'],
            ['a function without a column', {measures: {cost: 'sum'}}, "The measure 'cost'"],
            ['a function with an empty column', {measures: {cost: {sum: ''}}}, "The measure 'cost'"],
            ['two functions in one measure', {measures: {cost: {max: 'a', sum: 'a'}}}, "The measure 'cost'"],
            ['a measure without a name', {measures: {' ': 'count'}}, 'needs a name'],
            [
                'an unknown unit',
                {groupBy: {column: 'created', unit: 'hour'}, measures: MEASURES},
                "'day', 'week', 'month', 'quarter' or 'year'",
            ],
            ['a group without a column', {groupBy: {created: 'month'}, measures: MEASURES}, 'groupBy takes'],
            ['a grouping that is no column', {groupBy: ['status', null], measures: MEASURES}, 'groupBy takes'],
            ['three groupings', {groupBy: ['a', 'b', 'c'], measures: MEASURES}, 'at most two'],
            [
                'a misspelled unit',
                {groupBy: {column: 'created', granularity: 'month'}, measures: MEASURES},
                'groupBy takes',
            ],
            ['a sort that is text', {measures: MEASURES, sort: 'total'}, 'sort takes'],
            ['an unknown direction', {measures: MEASURES, sort: {column: 'total', direction: 'DESC'}}, "'desc'"],
            ['a limit that is text', {limit: '20', measures: MEASURES}, 'from 1 to 500'],
            ['a limit that is too high', {limit: 501, measures: MEASURES}, 'from 1 to 500'],
            ['an unknown filter operation', {filter: {item: {like: 'x'}}, measures: MEASURES}, "operation 'like'"],
            ['a value that cannot be sent', {filter: {amount: BigInt(1)}, measures: MEASURES}, 'cannot be read'],
            ['a function in the filter', {filter: {status: () => 'open'}, measures: MEASURES}, 'useSummary'],
            ['a symbol in the filter', {filter: {status: Symbol('open')}, measures: MEASURES}, 'plain values'],
            ['a function as the grouping', {groupBy: () => 'status', measures: MEASURES}, 'plain values'],
            ['a function in the groupings', {groupBy: ['status', () => 'a'], measures: MEASURES}, 'plain values'],
            ['a function as a measure', {measures: {cost: () => 'count', total: 'count'}}, 'plain values'],
            ['a function as an unknown option', {having: () => true, measures: MEASURES}, 'plain values'],
            [
                'a unit that is an object',
                {groupBy: {column: 'created', unit: {toString: 1}}, measures: MEASURES},
                "'day', 'week', 'month', 'quarter' or 'year'",
            ],
            ['no options', undefined, "'count' or {average | max | min | sum: column}"],
            ['options that are null', null, "'count' or {average | max | min | sum: column}"],
        ])('gives a helpful error for %s and sends nothing', async (_, options, message) => {
            const {result} = renderHook(() =>
                hooks.useSummary('requests', options as unknown as Parameters<typeof hooks.useSummary>[1])
            );

            await act(async () => undefined);

            expect(result.current.error!.message).toContain(message);
            expect(result.current).toMatchObject({groups: [], isLoading: false});
            expect(calls).toEqual([]);
        });

        it.each([undefined, null, '', {measures: MEASURES}])('gives an error once for the key %j', async (key) => {
            let renderCount = 0;

            const {result} = renderHook(() => {
                renderCount++;

                return hooks.useSummary((typeof key === 'object' && key ? {...key} : key) as string, {
                    measures: MEASURES,
                });
            });

            for (let round = 0; round < 20; round++) {
                await act(async () => undefined);
            }

            expect(result.current).toMatchObject({groups: [], isLoading: false});
            expect(result.current.error!.message).toBe(
                "useSummary needs the name of a table first, such as useSummary('requests')."
            );
            expect(renderCount).toBeLessThanOrEqual(3);
            expect(calls).toEqual([]);
        });

        it.each([null, {}, {groups: {}}])('gives an error for the answer %j', async (value) => {
            const {result} = renderStatus();

            await answer(calls[0], value);

            expect(result.current).toMatchObject({groups: [], isLoading: false});
            expect(result.current.error!.message).toBe('The server sent an answer the app cannot read.');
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

        it('forgets the output of the old workflow in the render that changes the key', async () => {
            const renders: unknown[] = [];

            const {rerender, result} = renderHook(
                ({workflowKey}) => {
                    const workflow = hooks.useWorkflow(workflowKey);

                    renders.push([workflowKey, workflow.data, workflow.isRunning]);

                    return workflow;
                },
                {initialProps: {workflowKey: 'approve'}}
            );

            act(() => {
                void result.current.run();
            });

            await answer(calls[0], {...RUN, result: 'first', status: 'COMPLETED'});

            act(() => {
                void result.current.run();
            });

            renders.length = 0;

            rerender({workflowKey: 'reject'});

            expect(renders.length).toBeGreaterThan(0);
            expect(renders.every((render) => JSON.stringify(render) === '["reject",null,false]')).toBe(true);

            await answer(calls[1], {...RUN, result: 'second', status: 'COMPLETED'});

            expect(result.current).toMatchObject({data: null, error: null, isRunning: false});
        });

        it.each([false, true])(
            'stops a run that a child started when it appeared, strict mode %s',
            async (isStrict) => {
                vi.useFakeTimers();

                const settled = vi.fn();

                const Child = ({run}: {run: () => Promise<unknown>}) => {
                    useEffect(() => {
                        void run().then(settled, settled);
                    }, [run]);

                    return null;
                };

                const Parent = () => createElement(Child, {run: hooks.useWorkflow('approve').run});

                const {unmount} = render(createElement(Parent), {wrapper: isStrict ? StrictMode : undefined});

                const runCalls = [...calls];

                expect(runCalls).toHaveLength(isStrict ? 2 : 1);

                for (const call of runCalls) {
                    await answer(call, {...RUN, status: 'RUNNING'});
                }

                await advance(1000);

                expect(getCalls('getRun')).toHaveLength(runCalls.length);

                for (const call of getCalls('getRun')) {
                    await answer(call, {...RUN, status: 'RUNNING'});
                }

                unmount();

                const callCount = calls.length;

                await advance(60_000);

                expect(calls).toHaveLength(callCount);
                expect(vi.getTimerCount()).toBe(0);
                expect(settled).not.toHaveBeenCalled();
            }
        );

        it('leaves no abort listener behind after a question', async () => {
            vi.useFakeTimers();

            const addSpy = vi.spyOn(AbortSignal.prototype, 'addEventListener');
            const removeSpy = vi.spyOn(AbortSignal.prototype, 'removeEventListener');

            const {result} = renderHook(() => hooks.useWorkflow('approve'));

            act(() => {
                void result.current.run();
            });

            for (let count = 0; count < 5; count++) {
                await answer(calls.at(-1)!, {...RUN, status: 'RUNNING'});
                await advance(10_000);
            }

            expect(addSpy).toHaveBeenCalledTimes(5);
            expect(removeSpy.mock.calls.map(([, listener]) => listener)).toEqual(
                addSpy.mock.calls.map(([, listener]) => listener)
            );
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

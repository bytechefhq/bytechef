import {beforeEach, describe, expect, it, vi} from 'vitest';

import {type AddedFilesStateI, createAddedFiles} from '../chat/addedFiles';
import {SessionEndedError} from '../chat/callErrors';

import type {ChatFileI} from '../chat/chatTypes';

const LIMITS = {maxCount: 2, maxPictureSizeBytes: 10, maxTextSizeBytes: 10};

interface UploadI {
    fail: (error: unknown) => void;
    finish: (id: string) => Promise<void>;
    progress: (percent: number) => void;
    signal: AbortSignal;
}

describe('createAddedFiles', () => {
    const onSessionEnded = vi.fn<() => void>();
    const remove = vi.fn<(fileId: string) => Promise<void>>();

    let addedFiles: ReturnType<typeof createAddedFiles>;
    let state: AddedFilesStateI;
    let uploads: UploadI[];

    const add = (...names: string[]) =>
        addedFiles.addFiles(
            names.map((name) => new File(['a'], name)),
            LIMITS
        );

    const toStoredFile = (id: string): ChatFileI => ({id, name: `${id}.txt`, size: 7, type: 'TEXT'});

    const settle = () => new Promise<void>((resolve) => setTimeout(resolve));

    beforeEach(() => {
        onSessionEnded.mockReset();
        remove.mockReset();
        remove.mockRejectedValue(new Error('not there'));

        state = {files: []};
        uploads = [];

        addedFiles = createAddedFiles({
            onChange: (newState) => {
                state = newState;
            },
            onSessionEnded,
            remove,
            upload: (_file, _limits, onProgress, signal) =>
                new Promise((resolve, reject) => {
                    uploads.push({
                        fail: reject,
                        finish: async (id) => {
                            resolve(toStoredFile(id));

                            await settle();
                        },
                        progress: onProgress,
                        signal,
                    });
                }),
        });
    });

    it('gives the files out once all of them are stored', async () => {
        add('a.txt', 'b.txt');

        uploads[0].progress(40);

        expect(state.files.map(({name, percent}) => [name, percent])).toEqual([
            ['a.txt', 40],
            ['b.txt', 0],
        ]);

        await uploads[0].finish('f1');

        expect(addedFiles.getReadyFiles()).toBeUndefined();
        expect(state.error).toBe('Wait until the files are added.');

        await uploads[1].finish('f2');

        expect(addedFiles.getReadyFiles()).toEqual([toStoredFile('f1'), toStoredFile('f2')]);
        expect(state.files.map(({name, size}) => [name, size])).toEqual([
            ['f1.txt', 7],
            ['f2.txt', 7],
        ]);
    });

    it('counts the files that are there', () => {
        add('a.txt');
        add('b.txt', 'c.txt');

        expect(state.files).toHaveLength(2);
        expect(state.error).toBe('A message can have up to 2 files.');
        expect(uploads).toHaveLength(2);
    });

    it('keeps a file that failed until it is removed', async () => {
        add('a.txt');

        uploads[0].fail(new Error('Too large'));

        await settle();

        expect(state.files[0].error).toBe('Too large');
        expect(addedFiles.getReadyFiles()).toBeUndefined();
        expect(state.error).toBe('Remove the files that could not be added.');

        addedFiles.removeFile(state.files[0].key);

        expect(state).toEqual({error: undefined, files: []});
        expect(addedFiles.getReadyFiles()).toEqual([]);
        expect(remove).not.toHaveBeenCalled();
    });

    it('tells when the sign-in has ended', async () => {
        add('a.txt');

        uploads[0].fail(new SessionEndedError('Sign in again'));

        await settle();

        expect(onSessionEnded).toHaveBeenCalledOnce();
        expect(state.files[0].error).toBe('Sign in again');
    });

    it('deletes a removed file, also one that arrives late', async () => {
        add('a.txt', 'b.txt');

        await uploads[0].finish('f1');

        state.files.map(({key}) => key).forEach((key) => addedFiles.removeFile(key));

        expect(uploads[1].signal.aborted).toBe(true);

        await uploads[1].finish('f2');

        expect(remove.mock.calls).toEqual([['f1'], ['f2']]);
        expect(state.files).toEqual([]);
    });

    it('drops only the files that were sent', async () => {
        add('a.txt', 'b.txt');

        await uploads[0].finish('f1');

        addedFiles.dropFiles([toStoredFile('f1')]);

        expect(state.files.map(({name}) => name)).toEqual(['b.txt']);
        expect(remove).not.toHaveBeenCalled();
    });

    it('marks the stored files that are gone', async () => {
        add('a.txt', 'b.txt');

        await uploads[0].finish('f1');

        addedFiles.markFilesMissing();

        expect(state.files.map(({error}) => error)).toEqual([
            'This file is no longer available. Remove it and add it again.',
            undefined,
        ]);
    });

    it('ends every upload and deletes the unsent files when it is closed', async () => {
        add('a.txt', 'b.txt');

        await uploads[0].finish('f1');

        const lastState = state;

        addedFiles.close();

        await uploads[1].finish('f2');

        expect(remove.mock.calls).toEqual([['f1'], ['f2']]);
        expect(state).toBe(lastState);
    });
});

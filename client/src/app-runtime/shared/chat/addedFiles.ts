import {SessionEndedError} from './callErrors';

import type {ChatFileI, ChatFileLimitsI} from './chatTypes';

export interface AddedFileI {
    error?: string;
    key: number;
    name: string;
    percent: number;
    size: number;
    storedFile?: ChatFileI;
}

export interface AddedFilesStateI {
    error?: string;
    files: AddedFileI[];
}

export interface AddedFilesOptionsI {
    onChange: (state: AddedFilesStateI) => void;
    onSessionEnded: () => void;
    remove: (fileId: string) => Promise<void>;
    upload: (
        file: File,
        limits: ChatFileLimitsI,
        onProgress: (percent: number) => void,
        signal: AbortSignal
    ) => Promise<ChatFileI>;
}

export type AddedFilesType = ReturnType<typeof createAddedFiles>;

export const INITIAL_ADDED_FILES_STATE: AddedFilesStateI = {files: []};

const FAILED_TEXT = 'The file could not be added. Try again.';
const MISSING_FILE_TEXT = 'This file is no longer available. Remove it and add it again.';
const REFUSED_FILE_TEXT = 'Remove the files that could not be added.';
const UNFINISHED_FILE_TEXT = 'Wait until the files are added.';

export function createAddedFiles({onChange, onSessionEnded, remove, upload}: AddedFilesOptionsI) {
    const controllers = new Map<number, AbortController>();

    let isClosed = false;
    let lastKey = 0;
    let state = INITIAL_ADDED_FILES_STATE;

    const change = (newState: Partial<AddedFilesStateI>) => {
        if (!isClosed) {
            state = {...state, ...newState};

            onChange(state);
        }
    };

    const changeFile = (key: number, newFile: Partial<AddedFileI>) =>
        change({files: state.files.map((file) => (file.key === key ? {...file, ...newFile} : file))});

    const removeQuietly = async (fileId: string) => {
        try {
            await remove(fileId);
        } catch {
            return;
        }
    };

    const add = async (key: number, file: File, limits: ChatFileLimitsI) => {
        const controller = new AbortController();

        const {signal} = controller;

        controllers.set(key, controller);

        try {
            const storedFile = await upload(file, limits, (percent) => changeFile(key, {percent}), signal);

            if (signal.aborted) {
                void removeQuietly(storedFile.id);
            } else {
                changeFile(key, {name: storedFile.name, size: storedFile.size, storedFile});
            }
        } catch (error) {
            if (signal.aborted) {
                return;
            }

            if (error instanceof SessionEndedError) {
                onSessionEnded();
            }

            changeFile(key, {error: error instanceof Error ? error.message : FAILED_TEXT});
        } finally {
            controllers.delete(key);
        }
    };

    return {
        addFiles: (files: File[], limits: ChatFileLimitsI) => {
            const freePlaces = Math.max(0, limits.maxCount - state.files.length);

            const newFiles = files.slice(0, freePlaces).map((file) => ({file, key: ++lastKey}));

            change({
                error: files.length > freePlaces ? `A message can have up to ${limits.maxCount} files.` : undefined,
                files: [
                    ...state.files,
                    ...newFiles.map(({file: {name, size}, key}) => ({key, name, percent: 0, size})),
                ],
            });

            newFiles.forEach(({file, key}) => void add(key, file, limits));
        },
        close: () => {
            isClosed = true;

            controllers.forEach((controller) => controller.abort());

            state.files.forEach(({storedFile}) => {
                if (storedFile) {
                    void removeQuietly(storedFile.id);
                }
            });
        },
        dropFiles: (sentFiles: ChatFileI[]) => {
            const sentIds = new Set(sentFiles.map(({id}) => id));

            change({
                error: undefined,
                files: state.files.filter(({storedFile}) => !storedFile || !sentIds.has(storedFile.id)),
            });
        },
        getReadyFiles: (): ChatFileI[] | undefined => {
            const {files} = state;

            if (files.some(({error}) => error)) {
                change({error: REFUSED_FILE_TEXT});

                return undefined;
            }

            const readyFiles = files.map(({storedFile}) => storedFile).filter((file) => file !== undefined);

            if (readyFiles.length < files.length) {
                change({error: UNFINISHED_FILE_TEXT});

                return undefined;
            }

            return readyFiles;
        },
        markFilesMissing: () =>
            change({
                files: state.files.map((file) => (file.storedFile ? {...file, error: MISSING_FILE_TEXT} : file)),
            }),
        removeFile: (key: number) => {
            controllers.get(key)?.abort();

            const removedFile = state.files.find((file) => file.key === key);

            change({error: undefined, files: state.files.filter((file) => file !== removedFile)});

            if (removedFile?.storedFile) {
                void removeQuietly(removedFile.storedFile.id);
            }
        },
    };
}

import {useCallback, useEffect, useInsertionEffect, useRef, useState} from 'react';

import {SessionEndedError} from '../callSender';
import {createTurns} from '../turns';
import {MISSING_FILE_TEXT, deleteChatFile, uploadChatFile} from './chatFiles';

import type {ChatFileI, ChatFileLimitsI} from '../../shared/chat/chatTypes';

export interface AddedFileI {
    error?: string;
    key: number;
    name: string;
    percent: number;
    size: number;
    storedFile?: ChatFileI;
}

interface UseChatFilesOptionsI {
    agentKey: string;
    instanceId: string;
    limits?: ChatFileLimitsI;
    onSessionEnded: () => void;
}

const FAILED_TEXT = 'The file could not be added. Try again.';

export function useChatFiles({agentKey, instanceId, limits, onSessionEnded}: UseChatFilesOptionsI) {
    const [error, setError] = useState<string | undefined>(undefined);
    const [files, setFiles] = useState<AddedFileI[]>([]);

    const controllersRef = useRef(new Map<number, AbortController>());
    const filesRef = useRef(files);
    const lastKeyRef = useRef(0);
    const onSessionEndedRef = useRef(onSessionEnded);
    const turnsRef = useRef(createTurns());

    const changeFile = useCallback(
        (key: number, change: Partial<AddedFileI>) =>
            setFiles((currentFiles) => currentFiles.map((file) => (file.key === key ? {...file, ...change} : file))),
        []
    );

    const upload = async (key: number, file: File, fileLimits: ChatFileLimitsI) => {
        const controller = new AbortController();

        const {signal} = controller;

        controllersRef.current.set(key, controller);

        try {
            const storedFile = await turnsRef.current.run(
                () =>
                    uploadChatFile(
                        {agentKey, file, instanceId, limits: fileLimits},
                        (percent) => changeFile(key, {percent}),
                        signal
                    ),
                signal
            );

            if (signal.aborted) {
                void deleteQuietly(instanceId, storedFile.id);
            } else {
                changeFile(key, {name: storedFile.name, size: storedFile.size, storedFile});
            }
        } catch (uploadError) {
            if (signal.aborted) {
                return;
            }

            if (uploadError instanceof SessionEndedError) {
                onSessionEndedRef.current();
            }

            changeFile(key, {error: uploadError instanceof Error ? uploadError.message : FAILED_TEXT});
        } finally {
            controllersRef.current.delete(key);
        }
    };

    const addFiles = (newFiles: File[]) => {
        if (!limits) {
            return;
        }

        const freePlaces = Math.max(0, limits.maxCount - files.length);

        setError(newFiles.length > freePlaces ? `A message can have up to ${limits.maxCount} files.` : undefined);

        const addedFiles = newFiles
            .slice(0, freePlaces)
            .map((file) => ({file, key: ++lastKeyRef.current, name: file.name, percent: 0, size: file.size}));

        setFiles((currentFiles) => [
            ...currentFiles,
            ...addedFiles.map(({key, name, percent, size}) => ({key, name, percent, size})),
        ]);

        addedFiles.forEach(({file, key}) => void upload(key, file, limits));
    };

    const removeFile = ({key, storedFile}: AddedFileI) => {
        controllersRef.current.get(key)?.abort();

        setError(undefined);
        setFiles((currentFiles) => currentFiles.filter((file) => file.key !== key));

        if (storedFile) {
            void deleteQuietly(instanceId, storedFile.id);
        }
    };

    const dropFiles = useCallback((sentFiles: ChatFileI[]) => {
        const sentIds = new Set(sentFiles.map(({id}) => id));

        setError(undefined);
        setFiles((currentFiles) => currentFiles.filter(({storedFile}) => !storedFile || !sentIds.has(storedFile.id)));
    }, []);

    const markFilesMissing = useCallback(
        () =>
            setFiles((currentFiles) =>
                currentFiles.map((file) => (file.storedFile ? {...file, error: MISSING_FILE_TEXT} : file))
            ),
        []
    );

    useInsertionEffect(() => {
        filesRef.current = files;
        onSessionEndedRef.current = onSessionEnded;
    });

    useEffect(() => {
        const controllers = controllersRef.current;

        return () => {
            controllers.forEach((controller) => controller.abort());

            filesRef.current.forEach(({storedFile}) => {
                if (storedFile) {
                    void deleteQuietly(instanceId, storedFile.id);
                }
            });

            setFiles([]);
        };
    }, [agentKey, instanceId]);

    return {addFiles, dropFiles, error, files, markFilesMissing, removeFile};
}

async function deleteQuietly(instanceId: string, fileId: string) {
    try {
        await deleteChatFile(instanceId, fileId);
    } catch {
        return;
    }
}

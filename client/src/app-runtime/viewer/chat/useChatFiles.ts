import {useCallback, useEffect, useInsertionEffect, useRef, useState} from 'react';

import {
    type AddedFileI,
    type AddedFilesType,
    INITIAL_ADDED_FILES_STATE,
    createAddedFiles,
} from '../../shared/chat/addedFiles';
import {createTurns} from '../turns';
import {deleteChatFile, uploadChatFile} from './chatFiles';

import type {ChatFileI, ChatFileLimitsI} from '../../shared/chat/chatTypes';

interface UseChatFilesOptionsI {
    agentKey: string;
    instanceId: string;
    limits?: ChatFileLimitsI;
    onSessionEnded: () => void;
}

export function useChatFiles({agentKey, instanceId, limits, onSessionEnded}: UseChatFilesOptionsI) {
    const [{error, files}, setState] = useState(INITIAL_ADDED_FILES_STATE);

    const addedFilesRef = useRef<AddedFilesType>(undefined);
    const onSessionEndedRef = useRef(onSessionEnded);

    const dropFiles = useCallback((sentFiles: ChatFileI[]) => addedFilesRef.current?.dropFiles(sentFiles), []);
    const getReadyFiles = useCallback(() => addedFilesRef.current?.getReadyFiles(), []);
    const markFilesMissing = useCallback(() => addedFilesRef.current?.markFilesMissing(), []);
    const removeFile = useCallback(({key}: AddedFileI) => addedFilesRef.current?.removeFile(key), []);

    const addFiles = (newFiles: File[]) => {
        if (limits) {
            addedFilesRef.current?.addFiles(newFiles, limits);
        }
    };

    useInsertionEffect(() => {
        onSessionEndedRef.current = onSessionEnded;
    });

    useEffect(() => {
        const turns = createTurns();

        const addedFiles = createAddedFiles({
            onChange: setState,
            onSessionEnded: () => onSessionEndedRef.current(),
            remove: (fileId) => deleteChatFile(instanceId, fileId),
            upload: (file, fileLimits, onProgress, signal) =>
                turns.run(
                    () => uploadChatFile({agentKey, file, instanceId, limits: fileLimits}, onProgress, signal),
                    signal
                ),
        });

        addedFilesRef.current = addedFiles;

        setState(INITIAL_ADDED_FILES_STATE);

        return () => addedFiles.close();
    }, [agentKey, instanceId]);

    return {addFiles, dropFiles, error, files, getReadyFiles, markFilesMissing, removeFile};
}

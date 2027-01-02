import {useCallback, useEffect, useMemo, useRef, useState} from 'react';

import {type AppChatType, createAppChat, INITIAL_CHAT_STATE} from '../generated/chat/appChat';
import {SessionEndedError} from '../generated/chat/callErrors';
import {findOpenRequest, getErrorText} from '../generated/chat/chatTexts';
import type {
    ChatDecisionType,
    ChatFileI,
    ChatFileLimitsI,
    ChatMessageI,
    ChatSummaryI,
} from '../generated/chat/chatTypes';
import {createTurns} from '../files/turns';
import {
    type AddedFileI,
    type AddedFilesType,
    createAddedFiles,
    INITIAL_ADDED_FILES_STATE,
} from '../generated/chat/addedFiles';
import {createChatClient} from './chatClient';
import {type ChatFileClientI, createChatFileClient} from './chatFiles';
import {CHAT_SIGN_IN_MESSAGE} from './chatRefusals';
import {generateUuid} from './uuid';

export interface UseAgentChatOptionsI {
    /** The path of the route with `chatHandler`. Defaults to `/api/chat`. */
    basePath?: string;
    /** Called when an answer ended, also when it failed or was stopped. Load the data again here that the agent may have changed. */
    onAnswered?: () => void;
}

export interface ChatAgentInfoI {
    /** The most files of a message, and the largest picture and text file. Undefined until ByteChef names them. */
    fileLimits?: ChatFileLimitsI;
    label: string;
    maxMessageLength: number;
    /** Whether the agent remembers earlier messages of the conversation. */
    remembers: boolean;
}

export interface AgentChatI {
    /**
     * Adds files to the next message: JPEG, PNG and WebP pictures, which are made smaller when they are too large, and `.txt`,
     * `.md` and `.csv` files. They are sent to ByteChef at once, one after the other.
     */
    addFiles: (files: File[]) => void;
    /**
     * Answers an open request of the last message: `{approved}` for an approval, `{answers}` for questions, one for each. Only a
     * request with the decider `PERSON` that needs no form can be answered here. Resolves with whether the answer was sent.
     */
    answerRequest: (requestId: string, decision: ChatDecisionType) => Promise<boolean>;
    /** Undefined until the chat is loaded. */
    agent?: ChatAgentInfoI;
    conversationId?: string;
    /** The earlier conversations, once `loadConversations` was called. */
    conversations?: ChatSummaryI[];
    /** Resolves with whether the conversation is gone. When it was open, a new one starts. */
    deleteConversation: (conversationId: string) => Promise<boolean>;
    /** Loads a file of a message and lets the browser save it. */
    downloadFile: (file: ChatFileI) => Promise<void>;
    /** A text for the person about the open conversation. */
    error?: string;
    /** A text for the person about the files as a whole. A file that failed has its own `error`. */
    fileError?: string;
    /** The files of the next message. One is ready once it has a `storedFile`. */
    files: AddedFileI[];
    /** Whether the answer to a request is on its way. */
    isAnswering: boolean;
    /** Whether the connection to a running answer is lost and is being made again. */
    isConnecting: boolean;
    isLoading: boolean;
    isLoadingConversations: boolean;
    /** Whether a message is on its way and has no answer yet. */
    isSending: boolean;
    /**
     * Whether the running answer waits for an approval or for answers, which may take days. Show the requests of the last message
     * then. `isWorking` is true too, but `newChat` and `openConversation` work.
     */
    isWaiting: boolean;
    /** Whether an answer is running. Offer `stop` then; `send` does nothing. */
    isWorking: boolean;
    /** A text for the person about the list of conversations. */
    listError?: string;
    loadConversations: () => void;
    /** The oldest first. The `text` comes from an AI model, so never show it as HTML. */
    messages: ChatMessageI[];
    /** Whether the person has to sign in again. */
    needsSignIn: boolean;
    newChat: () => void;
    /** Resolves with whether the conversation is open now. */
    openConversation: (conversationId: string) => Promise<boolean>;
    /** Takes a file out of the next message, by its `key`. Does nothing while the message is being sent. */
    removeFile: (key: number) => void;
    /** Loads the chat again, for example after an error. */
    reload: () => void;
    /**
     * Sends the text with the files. Resolves with whether the message was sent, so keep the text of the person when it was
     * not, for example because a file is still on its way.
     */
    send: (text: string) => Promise<boolean>;
    stop: () => void;
}

const DEFAULT_BASE_PATH = '/api/chat';

/**
 * The chat with one agent of the app, without any look. It opens the last conversation of the signed-in person, shows the answer
 * while it is written, and connects again when the connection breaks off. The route with `chatHandler` answers it.
 */
export function useAgentChat(
    agentKey: string,
    {basePath = DEFAULT_BASE_PATH, onAnswered}: UseAgentChatOptionsI = {}
): AgentChatI {
    const [needsSignIn, setNeedsSignIn] = useState(false);
    const [state, setState] = useState(INITIAL_CHAT_STATE);

    const [addedFiles, setAddedFiles] = useState(INITIAL_ADDED_FILES_STATE);
    const [downloadError, setDownloadError] = useState<string | undefined>(undefined);

    const addedFilesRef = useRef<AddedFilesType | undefined>(undefined);
    const chatRef = useRef<AppChatType | undefined>(undefined);
    const onAnsweredRef = useRef(onAnswered);
    const sendingFilesRef = useRef<AddedFilesType | undefined>(undefined);
    const downloadRef = useRef<((file: ChatFileI) => Promise<void>) | undefined>(undefined);

    const answerRequest = useCallback(
        async (requestId: string, decision: ChatDecisionType) =>
            (await chatRef.current?.answerRequest(requestId, decision)) ?? false,
        []
    );
    const deleteConversation = useCallback(
        async (conversationId: string) => (await chatRef.current?.deleteConversation(conversationId)) ?? false,
        []
    );
    const loadConversations = useCallback(() => void chatRef.current?.loadConversations(), []);
    const newChat = useCallback(() => chatRef.current?.newChat(), []);
    const openConversation = useCallback(
        async (conversationId: string) => (await chatRef.current?.openConversation(conversationId)) ?? false,
        []
    );
    const reload = useCallback(() => {
        setNeedsSignIn(false);

        void chatRef.current?.open();
    }, []);
    const removeFile = useCallback((key: number) => {
        const files = addedFilesRef.current;

        if (files !== undefined && files !== sendingFilesRef.current) {
            setDownloadError(undefined);

            files.removeFile(key);
        }
    }, []);
    const downloadFile = useCallback(async (file: ChatFileI) => await downloadRef.current?.(file), []);
    const send = useCallback(async (text: string) => {
        const files = addedFilesRef.current;
        const readyFiles = files?.getReadyFiles();

        if (readyFiles === undefined || files === sendingFilesRef.current) {
            return false;
        }

        sendingFilesRef.current = files;

        try {
            if (!(await chatRef.current?.send(text, readyFiles))) {
                return false;
            }
        } finally {
            if (sendingFilesRef.current === files) {
                sendingFilesRef.current = undefined;
            }
        }

        files?.dropFiles(readyFiles);

        setDownloadError(undefined);

        return true;
    }, []);
    const stop = useCallback(() => void chatRef.current?.stop(), []);

    const download = useCallback(async (fileClient: ChatFileClientI, fileId: string, signal: AbortSignal) => {
        setDownloadError(undefined);

        try {
            await fileClient.download(fileId, signal);
        } catch (error) {
            if (signal.aborted) {
                return;
            }

            if (error instanceof SessionEndedError) {
                setNeedsSignIn(true);
            } else {
                setDownloadError(getErrorText(error));
            }
        }
    }, []);

    useEffect(() => {
        onAnsweredRef.current = onAnswered;
    }, [onAnswered]);

    useEffect(() => {
        const fileClient = createChatFileClient(agentKey, basePath);
        const downloads = new AbortController();
        const uploadTurns = createTurns();

        const files = createAddedFiles({
            onChange: setAddedFiles,
            onSessionEnded: () => setNeedsSignIn(true),
            remove: fileClient.remove,
            upload: (file, limits, onProgress, signal) =>
                uploadTurns.run(() => fileClient.upload(file, limits, onProgress, signal), signal),
        });

        const chat = createAppChat({
            agentKey,
            client: createChatClient(agentKey, basePath),
            generateId: generateUuid,
            getErrorText,
            onAnswered: () => onAnsweredRef.current?.(),
            onChange: setState,
            onFilesMissing: () => files.markFilesMissing(),
            onSessionEnded: () => setNeedsSignIn(true),
        });

        addedFilesRef.current = files;
        chatRef.current = chat;
        downloadRef.current = ({id}) => download(fileClient, id, downloads.signal);

        setNeedsSignIn(false);
        setAddedFiles(INITIAL_ADDED_FILES_STATE);
        setDownloadError(undefined);
        setState(INITIAL_CHAT_STATE);

        void chat.open();

        const refresh = () => void chat.refresh();

        window.addEventListener('focus', refresh);

        return () => {
            window.removeEventListener('focus', refresh);

            chat.close();
            downloads.abort();
            files.close();
        };
    }, [agentKey, basePath, download]);

    const agent = useMemo(() => {
        if (state.agent === undefined) {
            return undefined;
        }

        const {fileLimits, label, maxMessageLength, remembers} = state.agent;

        return {fileLimits, label, maxMessageLength, remembers};
    }, [state.agent]);

    const fileLimits = agent?.fileLimits;

    const addFiles = useCallback(
        (newFiles: File[]) => {
            setDownloadError(undefined);

            if (fileLimits !== undefined) {
                addedFilesRef.current?.addFiles(newFiles, fileLimits);
            }
        },
        [fileLimits]
    );

    return {
        addFiles,
        agent,
        answerRequest,
        conversationId: state.conversationId,
        conversations: state.conversations,
        deleteConversation,
        downloadFile,
        error: needsSignIn ? CHAT_SIGN_IN_MESSAGE : state.error,
        fileError: downloadError ?? addedFiles.error,
        files: addedFiles.files,
        isAnswering: state.isAnswering,
        isConnecting: state.isConnecting,
        isLoading: state.isLoading,
        isLoadingConversations: state.isLoadingConversations,
        isSending: state.isSending,
        isWaiting: findOpenRequest(state.messages.at(-1)) !== undefined,
        isWorking: state.messages.at(-1)?.state === 'RUNNING',
        listError: state.listError,
        loadConversations,
        messages: state.messages,
        needsSignIn,
        newChat,
        openConversation,
        reload,
        removeFile,
        send,
        stop,
    };
}

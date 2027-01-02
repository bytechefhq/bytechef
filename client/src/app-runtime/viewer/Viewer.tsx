import Button from '@/components/Button/Button';
import {
    type ComponentType,
    type FocusEvent,
    type ReactNode,
    Suspense,
    useCallback,
    useEffect,
    useLayoutEffect,
    useMemo,
    useRef,
    useState,
} from 'react';
import {createPortal} from 'react-dom';
import {twMerge} from 'tailwind-merge';

import {SessionEndedError} from '../shared/chat/callErrors';
import {LOADING_CHAT_TEXT} from '../shared/chat/chatTexts';
import {toStoredFileName} from '../shared/fileNames';
import {parseLinkAddress} from '../shared/linkAddress';
import {createWorkerSource} from '../worker/workerSource';
import {ChatDivider} from './ChatDivider';
import {ChatSlot} from './ChatSlot';
import {LinkDialog} from './LinkDialog';
import {
    LOADING_FILE_TEXT,
    LoadingBar,
    PARTIAL_FILE_TEXT,
    PREPARED_FILE_TEXT,
    STORED_FILE_TEXT,
    SaveBar,
} from './SaveBar';
import {SelectLayer} from './SelectLayer';
import {SelectingBar} from './SelectionBar';
import {type AppEndI, type AppReportI, type AppSessionI, startAppSession} from './appSession';
import {ChatErrorBoundary} from './chat/ChatErrorBoundary';
import {EarlyInputGuardContext} from './chat/earlyInputGuardContext';
import {createChatHost} from './chatHost';
import {compileInWorker} from './compile';
import {type DownloadFileI, saveFile, toDownloadFile} from './downloadFile';
import {toOpenableAddress} from './openableAddress';
import {type PreviewRunI, createPreviewReports} from './previewReports';
import {describePart} from './selection';
import {useChatWidth} from './useChatWidth';
import {useEarlyInputGuard} from './useEarlyInputGuard';
import {focusPanelButton, usePanelButtons} from './usePanelButtons';
import {type SelectingType, useSelecting} from './useSelecting';
import {useShownView} from './useShownView';
import {useSourceChanges} from './useSourceChanges';

import type {ChatRequestI} from '../shared/chatRequest';
import type {ViewerBarProps} from './ViewerBar';
import type {ViewerButtonType, ViewerButtonsStateI} from './buttonMessages';
import type {ChatPaneProps} from './chat/ChatPane';
import type {EndMemoryI} from './endMemory';
import type {LoadedAppI, ViewerModeType} from './loadApp';
import type {SourceElementI} from './sourceElements';
import type {ViewerBackendI} from './viewerBackend';

export interface ViewerProps {
    ChatPane?: ComponentType<ChatPaneProps>;
    backend: ViewerBackendI;
    frameDocument: string;
    isDark: boolean;
    isInPanel: boolean;
    mode: ViewerModeType;
    renderBar?: (barProps: ViewerBarProps) => ReactNode;
    renderSelectionBar?: (selecting: SelectingType) => ReactNode;
    runtimeScript: string;
}

interface OfferedFileI {
    file: DownloadFileI;
    id: number;
    isPartial?: boolean;
    isStored?: boolean;
    type: 'offered';
}

interface ReportsI {
    count: number;
    latest: AppReportI[];
}

type BarFileType = OfferedFileI | {cancel: () => void; type: 'loading'};

type EndType = AppEndI | {type: 'person'};

type ViewerStateType =
    | {app: LoadedAppI; endMemory: EndMemoryI; type: 'asking'}
    | {app?: LoadedAppI; message: string; type: 'failed'}
    | {app: LoadedAppI; end: EndType; type: 'ended'}
    | {app?: LoadedAppI; type: 'loading'}
    | {app: LoadedAppI; type: 'starting'}
    | {
          app: LoadedAppI;
          elements?: SourceElementI[];
          previewRun?: PreviewRunI;
          type: 'running';
          workerCode: string;
      };

const DEFAULT_CHAT_WIDTH = 40;
const LOADING_BAR_DELAY = 300;
const MAXIMUM_REPORTS = 20;

const NO_REPORTS: ReportsI = {count: 0, latest: []};

export const Viewer = ({
    ChatPane,
    backend,
    frameDocument,
    isDark,
    isInPanel,
    mode,
    renderBar,
    renderSelectionBar,
    runtimeScript,
}: ViewerProps) => {
    const [chatRequest, setChatRequest] = useState<ChatRequestI | undefined>(undefined);
    const [chatHost] = useState(createChatHost);
    const [hasNewAnswer, setHasNewAnswer] = useState(false);
    const [barFile, setBarFile] = useState<BarFileType | undefined>(undefined);
    const [isSessionEnded, setIsSessionEnded] = useState(false);
    const [linkAddress, setLinkAddress] = useState<URL | undefined>(undefined);
    const [notice, setNotice] = useState<string | undefined>(undefined);
    const [reports, setReports] = useState(NO_REPORTS);
    const [state, setState] = useState<ViewerStateType>({type: 'loading'});

    const chatButtonRef = useRef<HTMLButtonElement>(null);
    const containerRef = useRef<HTMLDivElement>(null);
    const fileCountRef = useRef(0);
    const focusAfterViewRef = useRef<'box' | 'button' | 'header' | undefined>(undefined);
    const isAskingAboutLinkRef = useRef(false);
    const linkSourceRef = useRef<Element | null>(null);
    const requestRef = useRef(0);
    const saveBarRef = useRef<HTMLDivElement>(null);
    const selectButtonRef = useRef<HTMLButtonElement>(null);
    const sessionRef = useRef<AppSessionI | null>(null);

    const earlyInputGuard = useEarlyInputGuard();
    const {chooseView, forgetChoices, isNarrow, shownView} = useShownView(chatRequest);
    const {changeWidth, minimumWidth, width} = useChatWidth(
        backend.id,
        state.app?.user.id,
        chatRequest?.width ?? DEFAULT_CHAT_WIDTH
    );

    const isChatShown = shownView !== 'app';

    if (hasNewAnswer && (isChatShown || !chatRequest)) {
        setHasNewAnswer(false);
    }

    const previewReports = useMemo(
        () => (backend.sendReport ? createPreviewReports(backend.sendReport) : undefined),
        [backend]
    );

    const abandonRequest = useCallback(() => {
        requestRef.current++;
    }, []);

    const start = useCallback(
        async (app: LoadedAppI, request: number) => {
            const result = await compileInWorker({source: app.source, withLines: mode === 'preview'});

            if (request !== requestRef.current) {
                return;
            }

            const previewRun = previewReports?.open(app.sha256);

            if ('error' in result) {
                previewRun?.reportCompileError(result);

                const place = result.line ? `Line ${result.line}, column ${result.column}: ` : '';

                setState({
                    app,
                    message: `The app has an error and was not started. ${place}${result.error}`,
                    type: 'failed',
                });

                return;
            }

            setReports(NO_REPORTS);
            setState({
                app,
                elements: result.elements,
                previewRun,
                type: 'running',
                workerCode: createWorkerSource(runtimeScript, app.user, result.code, app.hasIcon, mode === 'preview'),
            });
        },
        [mode, previewReports, runtimeScript]
    );

    const attempt = useCallback(async (action: (request: number) => Promise<void>) => {
        const request = ++requestRef.current;

        try {
            await action(request);
        } catch (error) {
            if (request === requestRef.current) {
                setState(({app}) => ({
                    app,
                    message: error instanceof Error ? error.message : 'The app could not be loaded.',
                    type: 'failed',
                }));
            }
        }
    }, []);

    const open = useCallback(async () => {
        setIsSessionEnded(false);
        setState(({app}) => ({app, type: 'loading'}));

        await attempt(async (request) => {
            const app = await backend.loadApp();

            const endMemory = backend.createEndMemory(app);

            const hasUncleanEnd = await endMemory.hasUncleanEnd();

            if (request !== requestRef.current) {
                return;
            }

            if (hasUncleanEnd) {
                const previewRun = previewReports?.open(app.sha256);

                previewRun?.reportAsking();

                setState({app, endMemory, type: 'asking'});
            } else {
                await start(app, request);
            }
        });
    }, [attempt, backend, previewReports, start]);

    const confirm = useCallback(() => {
        if (state.type !== 'asking') {
            return;
        }

        const {app, endMemory} = state;

        endMemory.accept();

        setState({app, type: 'starting'});

        void attempt((request) => start(app, request));
    }, [attempt, start, state]);

    const stop = useCallback(() => {
        sessionRef.current?.stop();

        if (state.type === 'running') {
            setState({app: state.app, end: {type: 'person'}, type: 'ended'});
        }
    }, [state]);

    const closeLinkDialog = useCallback(() => setLinkAddress(undefined), []);

    const focusApp = useCallback(() => {
        if (isAskingAboutLinkRef.current) {
            return;
        }

        const frame = containerRef.current?.querySelector('iframe');

        frame?.focus();
    }, []);

    const askAboutChatLink = useCallback((address: URL) => {
        linkSourceRef.current = document.activeElement;

        setLinkAddress((currentAddress) => currentAddress ?? address);
    }, []);

    const endSession = useCallback(() => setIsSessionEnded(true), []);

    const receiveChatAnswered = useCallback(() => {
        sessionRef.current?.sendChatAnswered();

        setHasNewAnswer(true);
    }, []);

    const attachChatButton = useCallback((button: HTMLButtonElement) => {
        chatButtonRef.current = button;

        return () => {
            if (document.activeElement === button) {
                focusAfterViewRef.current ??= 'header';
            }

            chatButtonRef.current = null;
        };
    }, []);

    const closeChat = useCallback(() => {
        focusAfterViewRef.current = 'button';

        chooseView('app');
    }, [chooseView]);

    const showChat = useCallback(() => {
        focusAfterViewRef.current = isNarrow ? undefined : 'box';

        chooseView('chat');
    }, [chooseView, isNarrow]);

    const showApp = useCallback(() => chooseView('app'), [chooseView]);

    const focusLinkSource = useCallback(() => {
        const linkSource = linkSourceRef.current;

        linkSourceRef.current = null;

        if (linkSource instanceof HTMLElement && linkSource.isConnected) {
            linkSource.focus();
        } else {
            focusApp();
        }
    }, [focusApp]);

    const openLink = useCallback(() => {
        if (linkAddress) {
            backend.openLink(linkAddress);
        }
    }, [backend, linkAddress]);

    const dismissFile = useCallback(() => {
        setBarFile((currentFile) => (currentFile === barFile ? undefined : currentFile));

        focusApp();
    }, [barFile, focusApp]);

    const saveOfferedFile = useCallback(() => {
        if (barFile?.type === 'offered') {
            saveFile(barFile.file);

            dismissFile();
        }
    }, [barFile, dismissFile]);

    const cancelFile = useCallback(() => {
        if (barFile?.type === 'loading') {
            barFile.cancel();

            focusApp();
        }
    }, [barFile, focusApp]);

    const focusSelectButton = useCallback(() => {
        if (isInPanel) {
            focusPanelButton(backend.id, 'select');
        } else {
            selectButtonRef.current?.focus();
        }
    }, [backend, isInPanel]);

    const selecting = useSelecting({
        backend,
        elements: state.type === 'running' ? state.elements : undefined,
        focusButton: focusSelectButton,
        isInPanel,
        isPreview: mode === 'preview',
        onSessionEnded: endSession,
        sessionRef,
        sha256: state.app?.sha256,
    });

    const {
        end: endSelecting,
        isSelecting,
        receiveSelecting,
        reset: resetSelecting,
        selectChat,
        start: startSelecting,
    } = selecting;

    const pressSelect = () => {
        if (isSelecting) {
            endSelecting();

            return;
        }

        if (shownView === 'chat') {
            showApp();
        }

        startSelecting();
    };

    const isStopped = state.type === 'ended' || state.type === 'failed';

    const pressButton = (button: ViewerButtonType) => {
        if (button === 'app') {
            showApp();
        } else if (button === 'chat') {
            showChat();
        } else if (button === 'reload') {
            void open();
        } else if (button === 'select') {
            pressSelect();
        } else if (button === 'start' && isStopped) {
            void open();
        } else if (button === 'stop') {
            stop();
        }
    };

    const buttonsState: ViewerButtonsStateI = {
        chat: chatRequest && {
            hasNewAnswer,
            isAppShown: shownView !== 'chat',
            isChatShown,
            isNarrow,
        },
        isRunning: state.type === 'running',
        isSelectable: mode === 'preview' && state.type === 'running',
        isSelecting,
        isStartable: isStopped,
    };

    usePanelButtons({instanceId: backend.id, isInPanel, onPress: pressButton, state: buttonsState});

    const endSelectingOutside = ({currentTarget, relatedTarget, target}: FocusEvent) => {
        if (isSelecting && document.activeElement !== target && !currentTarget.contains(relatedTarget)) {
            endSelecting(false);
        }
    };

    const isStoppedByPerson = state.type === 'ended' && state.end.type === 'person';

    useSourceChanges({
        isWatching:
            mode === 'preview' &&
            !isInPanel &&
            state.type !== 'loading' &&
            state.type !== 'starting' &&
            !isStoppedByPerson,
        loadSourceState: backend.loadSourceState,
        onChange: open,
        sha256: state.app?.sha256,
    });

    const shownFile = state.type === 'running' ? barFile : undefined;
    const shownFileId = shownFile?.type === 'offered' ? shownFile.id : shownFile?.type;

    const {restart: restartGuard} = earlyInputGuard;

    useLayoutEffect(() => {
        restartGuard();
    }, [
        chatRequest?.agent,
        chatRequest?.opening?.count,
        chatRequest?.side,
        chatRequest?.width,
        isSelecting,
        isSessionEnded,
        notice,
        reports.count,
        restartGuard,
        selecting.message,
        selecting.selectedPart,
        shownFileId,
        shownView,
    ]);

    useLayoutEffect(() => {
        const target = focusAfterViewRef.current;

        focusAfterViewRef.current = undefined;

        if (target === 'box') {
            chatHost.focus();
        } else if (target === 'button' && isInPanel) {
            focusPanelButton(backend.id, 'chat');
        } else if (target === 'button') {
            chatButtonRef.current?.focus();
        } else if (target === 'header') {
            chatHost.focusHeader();
        }
    }, [backend, chatHost, isInPanel, shownView]);

    useEffect(() => {
        isAskingAboutLinkRef.current = linkAddress !== undefined;
    }, [linkAddress]);

    useEffect(() => () => previewReports?.close(), [previewReports]);

    useEffect(() => {
        void open();

        return abandonRequest;
    }, [abandonRequest, open]);

    useEffect(() => {
        document.title = state.app
            ? `${state.app.appName}${mode === 'preview' ? ' (Preview)' : ''} - ByteChef`
            : 'ByteChef';
    }, [mode, state.app]);

    useEffect(() => {
        if (state.type !== 'running' || !containerRef.current) {
            return;
        }

        const {app, previewRun, workerCode} = state;

        const run = backend.createEndMemory(app).startRun();

        const sendCall = backend.createCallSender();

        const receiveReport = (report: AppReportI) => {
            previewRun?.reportError(report);

            setReports(({count, latest}) => ({
                count: count + 1,
                latest: [report, ...latest].slice(0, MAXIMUM_REPORTS),
            }));
        };

        let cancelLoading: (() => void) | undefined;
        let isLoadingShown = false;
        let loadingTimeoutId: ReturnType<typeof setTimeout> | undefined;

        const changeBar = (file: BarFileType | undefined) => {
            clearTimeout(loadingTimeoutId);

            isLoadingShown = file?.type === 'loading';

            if (saveBarRef.current?.contains(document.activeElement)) {
                focusApp();
            }

            setBarFile(file);
        };

        const offerFile = (file: DownloadFileI, kind: Pick<OfferedFileI, 'isPartial' | 'isStored'>) => {
            cancelLoading?.();

            changeBar({...kind, file, id: ++fileCountRef.current, type: 'offered'});
        };

        const startLoading = (cancel: () => void) => {
            const loadingFile: BarFileType = {cancel, type: 'loading'};

            cancelLoading = cancel;

            if (isLoadingShown) {
                setBarFile(loadingFile);

                return;
            }

            changeBar(undefined);

            loadingTimeoutId = setTimeout(() => changeBar(loadingFile), LOADING_BAR_DELAY);
        };

        const reportCallError = (error: Error) => {
            if (!backend.isExpectedError?.(error)) {
                previewRun?.reportCallError(error);
            }
        };

        const session = startAppSession({
            container: containerRef.current,
            createFileTransfers: (send) =>
                backend.createFileTransfers(app, {
                    onProblem: reportCallError,
                    onSavedFile: ({blob, name}) => offerFile({blob, name: toStoredFileName(name)}, {isStored: true}),
                    onSavedFileEnd: () => changeBar(undefined),
                    onSavedFileStart: startLoading,
                    onSessionEnded: () => setIsSessionEnded(true),
                    send,
                }),
            frameDocument,
            onCallError: reportCallError,
            onChat: (request) => {
                if (backend.unavailableChatText) {
                    setNotice(request && backend.unavailableChatText);
                } else {
                    setChatRequest(request);
                }
            },
            onDownload: (content) => {
                if (backend.unavailableDownloadText) {
                    setNotice(backend.unavailableDownloadText);
                } else {
                    offerFile(toDownloadFile(content), {isPartial: 'isPartial' in content});
                }
            },
            onEnd: (end) => {
                previewRun?.reportEnd(end);

                run.finish(end.type === 'unresponsive' ? 'unresponsive' : 'clean');

                setState({app, end, type: 'ended'});
            },
            onOpenLink: (address) => {
                const openableAddress = toOpenableAddress(address, [...backend.ownAddresses, app.publicUrl]);

                if (openableAddress) {
                    setLinkAddress((currentAddress) => currentAddress ?? openableAddress);
                } else if (parseLinkAddress(address)) {
                    receiveReport({
                        kind: 'error',
                        message: 'A link to the address of ByteChef cannot be opened from an app.',
                        where: 'event',
                    });
                }
            },
            onRendered: () => previewRun?.reportRendered(),
            onReport: receiveReport,
            onSelecting: receiveSelecting,
            sendCall: async (call, signal) => {
                try {
                    return await sendCall(call, signal);
                } catch (error) {
                    if (error instanceof SessionEndedError) {
                        setIsSessionEnded(true);
                    }

                    throw error;
                }
            },
            title: app.appName,
            workerCode,
        });

        sessionRef.current = session;

        return () => {
            clearTimeout(loadingTimeoutId);

            session.stop();

            sessionRef.current = null;

            setLinkAddress(undefined);
            setBarFile(undefined);
            setChatRequest(undefined);
            setNotice(undefined);
            forgetChoices();
            resetSelecting();

            run.finish('clean');
        };
    }, [backend, focusApp, forgetChoices, frameDocument, receiveSelecting, resetSelecting, state]);

    const themeClassName = isDark ? 'dark' : undefined;

    const barsClassName = twMerge('shrink-0 bg-surface-neutral-primary text-content-neutral-primary', themeClassName);

    const isChatRight = chatRequest?.side === 'right';

    const chatSlot = chatRequest && (
        <div
            className={twMerge(
                'relative min-w-0',
                !isChatShown && 'hidden',
                shownView === 'both' ? 'shrink-0' : 'flex-1'
            )}
            style={shownView === 'both' ? {width: `${width}%`} : undefined}
        >
            <ChatSlot className="h-full" host={chatHost} />

            {isSelecting && (
                <button
                    aria-label="Select the chat"
                    className="absolute inset-0 cursor-crosshair outline-none hover:bg-surface-brand-primary/10 hover:ring-2 hover:ring-stroke-brand-primary hover:ring-inset focus-visible:ring-2 focus-visible:ring-stroke-brand-primary focus-visible:ring-inset"
                    onClick={selectChat}
                    onMouseDown={(event) => event.preventDefault()}
                    type="button"
                />
            )}
        </div>
    );

    const chatDivider = shownView === 'both' && (
        <ChatDivider isChatRight={isChatRight} minimumWidth={minimumWidth} onChange={changeWidth} width={width} />
    );

    return (
        <EarlyInputGuardContext.Provider value={earlyInputGuard}>
            <div className="flex h-dvh flex-col overflow-hidden bg-surface-neutral-primary text-content-neutral-primary">
                {renderBar?.({
                    appName: state.app?.appName,
                    chatButtonRef: attachChatButton,
                    environment: state.app?.environment,
                    isPreview: mode === 'preview',
                    onPress: pressButton,
                    ownerName: state.app?.ownerName,
                    selectButtonRef,
                    state: buttonsState,
                })}

                <div className={barsClassName}>
                    <p aria-live="polite" className="sr-only" role="status">
                        {shownFile?.type === 'loading' && <span>{LOADING_FILE_TEXT}</span>}

                        {selecting.selectedPart && <span>{`Selected: ${describePart(selecting.selectedPart)}`}</span>}

                        {shownFile?.type === 'offered' && <span key={shownFile.id}>{getOfferText(shownFile)}</span>}
                    </p>

                    {shownFile?.type === 'loading' && <LoadingBar onCancel={cancelFile} ref={saveBarRef} />}

                    {shownFile?.type === 'offered' && (
                        <SaveBar
                            fileName={shownFile.file.name}
                            isPartial={shownFile.isPartial}
                            isStored={shownFile.isStored}
                            key={shownFile.id}
                            onDismiss={dismissFile}
                            onSave={saveOfferedFile}
                            ref={saveBarRef}
                        />
                    )}

                    {isSessionEnded && (
                        <p
                            className="shrink-0 border-b border-stroke-neutral-secondary px-3 py-2 text-sm font-semibold"
                            role="alert"
                        >
                            Your session has ended. Sign in to ByteChef again, then reload this page.
                        </p>
                    )}

                    {reports.count > 0 && <Reports reports={reports} />}

                    {selecting.message && (
                        <p className="shrink-0 border-b border-stroke-neutral-secondary px-3 py-2 text-sm" role="alert">
                            {selecting.message}
                        </p>
                    )}

                    {notice && (
                        <p
                            className="shrink-0 border-b border-stroke-neutral-secondary px-3 py-2 text-sm"
                            role="status"
                        >
                            {notice}
                        </p>
                    )}

                    {renderSelectionBar?.(selecting)}
                </div>

                {state.type === 'running' ? (
                    <div className="flex min-h-0 flex-1 flex-col" onBlur={endSelectingOutside}>
                        {isSelecting && (
                            <div className={barsClassName}>
                                <SelectingBar selecting={selecting} />
                            </div>
                        )}

                        <div className="flex min-h-0 flex-1">
                            {!isChatRight && chatSlot}

                            {!isChatRight && chatDivider}

                            <div className={twMerge('relative min-w-0 flex-1', shownView === 'chat' && 'hidden')}>
                                <div
                                    className="size-full [&>iframe]:size-full [&>iframe]:border-0"
                                    ref={containerRef}
                                />

                                {isSelecting && <SelectLayer selecting={selecting} />}
                            </div>

                            {isChatRight && chatDivider}

                            {isChatRight && chatSlot}
                        </div>
                    </div>
                ) : (
                    <main
                        className={twMerge(
                            barsClassName,
                            'flex flex-1 flex-col items-center justify-center gap-3 p-6 text-center'
                        )}
                    >
                        {state.type === 'loading' && <p>The app is loading.</p>}

                        {state.type === 'starting' && <p>The app is starting.</p>}

                        {state.type === 'failed' && <p className="max-w-2xl whitespace-pre-wrap">{state.message}</p>}

                        {state.type === 'asking' && (
                            <>
                                <p className="max-w-2xl">
                                    This app did not end normally the last time it ran in this browser. It may have
                                    frozen the page.
                                </p>

                                <Button label="Start anyway" onClick={confirm} />
                            </>
                        )}

                        {state.type === 'ended' && <EndMessage end={state.end} />}
                    </main>
                )}

                {ChatPane &&
                    state.type === 'running' &&
                    chatRequest &&
                    createPortal(
                        <ChatErrorBoundary key={chatRequest.agent}>
                            <Suspense fallback={<p className="p-4 text-sm">{LOADING_CHAT_TEXT}</p>}>
                                <ChatPane
                                    agentKey={chatRequest.agent}
                                    instanceId={backend.id}
                                    isPreview={mode === 'preview'}
                                    isShown={isChatShown}
                                    onAnswered={receiveChatAnswered}
                                    onClose={closeChat}
                                    onOpenLink={askAboutChatLink}
                                    onSessionEnded={endSession}
                                    opening={chatRequest.opening}
                                    publicUrl={state.app.publicUrl}
                                    suggestions={chatRequest.suggestions}
                                />
                            </Suspense>
                        </ChatErrorBoundary>,
                        chatHost.element
                    )}

                {state.type === 'running' && linkAddress && (
                    <LinkDialog
                        address={linkAddress}
                        onClose={closeLinkDialog}
                        onCloseAutoFocus={focusLinkSource}
                        onOpen={openLink}
                    />
                )}
            </div>
        </EarlyInputGuardContext.Provider>
    );
};

const EndMessage = ({end}: {end: EndType}) => (
    <>
        <p className="max-w-2xl">{getEndMessage(end)}</p>

        {end.type === 'budget' && end.budget && (
            <p className="text-sm text-content-neutral-secondary">Limit: {end.budget}</p>
        )}
    </>
);

const Reports = ({reports: {count, latest}}: {reports: ReportsI}) => (
    <details className="max-h-48 shrink-0 overflow-auto border-b border-stroke-neutral-secondary px-3 py-1 text-sm">
        <summary>{count === 1 ? 'The app reported a problem' : `The app reported ${count} problems`}</summary>

        <ul className="py-1">
            {latest.map((report, index) => (
                <li className="break-words" key={count - index}>
                    {report.kind === 'error' ? 'Error in the app' : 'A part of the app could not be shown'}

                    {report.line ? ` (line ${report.line})` : ''}

                    {`: ${report.message}`}
                </li>
            ))}
        </ul>
    </details>
);

function getEndMessage(end: EndType) {
    switch (end.type) {
        case 'budget':
            return (
                'The app was stopped because it asked the browser to do too much, which would have made this page slow. ' +
                'If it happens again, ask the owner of the app to simplify it.'
            );
        case 'overflow':
            return 'The app was stopped because it sent more requests than can be handled.';
        case 'person':
            return 'You stopped the app.';
        case 'start':
            return 'The app did not start.';
        case 'unresponsive':
            return 'The app was stopped because it stopped responding.';
    }
}

function getOfferText({file, isPartial, isStored}: OfferedFileI) {
    const text = `${isStored ? STORED_FILE_TEXT : PREPARED_FILE_TEXT} ${file.name}`;

    return isPartial ? `${text}. ${PARTIAL_FILE_TEXT}` : text;
}

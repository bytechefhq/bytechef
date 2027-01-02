import Button from '@/components/Button/Button';
import {Suspense, lazy, useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState} from 'react';
import {twMerge} from 'tailwind-merge';

import {toStoredFileName} from '../shared/fileNames';
import {parseLinkAddress} from '../shared/linkAddress';
import {createWorkerSource} from '../worker/workerSource';
import {LinkDialog} from './LinkDialog';
import {
    LOADING_FILE_TEXT,
    LoadingBar,
    PARTIAL_FILE_TEXT,
    PREPARED_FILE_TEXT,
    STORED_FILE_TEXT,
    SaveBar,
} from './SaveBar';
import {ViewerBar} from './ViewerBar';
import {type AppEndI, type AppReportI, type AppSessionI, startAppSession} from './appSession';
import {SessionEndedError, createCallSender} from './callSender';
import {ChatErrorBoundary} from './chat/ChatErrorBoundary';
import {LOADING_CHAT_TEXT} from './chat/chatMessages';
import {EarlyInputGuardContext} from './chat/earlyInputGuardContext';
import {compileInWorker} from './compile';
import {type DownloadFileI, saveFile, toDownloadFile} from './downloadFile';
import {type EndMemoryI, createEndMemory} from './endMemory';
import {createFileTransfers} from './fileTransfers';
import {type LoadedAppI, type ViewerModeType, loadApp} from './loadApp';
import {toOpenableAddress} from './openableAddress';
import {type PreviewRunI, createPreviewReports} from './previewReports';
import {useEarlyInputGuard} from './useEarlyInputGuard';
import {useShownView} from './useShownView';

import type {ChatRequestI} from '../shared/chatRequest';

const ChatPane = lazy(() => import('./chat/ChatPane'));

export interface ViewerPageProps {
    frameDocument: string;
    instanceId: string;
    mode: ViewerModeType;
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
    | {app: LoadedAppI; previewRun?: PreviewRunI; type: 'running'; workerCode: string};

const LOADING_BAR_DELAY = 300;
const MAXIMUM_REPORTS = 20;

const NO_REPORTS: ReportsI = {count: 0, latest: []};

export const ViewerPage = ({frameDocument, instanceId, mode, runtimeScript}: ViewerPageProps) => {
    const [chatRequest, setChatRequest] = useState<ChatRequestI | undefined>(undefined);
    const [barFile, setBarFile] = useState<BarFileType | undefined>(undefined);
    const [isSessionEnded, setIsSessionEnded] = useState(false);
    const [linkAddress, setLinkAddress] = useState<URL | undefined>(undefined);
    const [reports, setReports] = useState(NO_REPORTS);
    const [state, setState] = useState<ViewerStateType>({type: 'loading'});

    const containerRef = useRef<HTMLDivElement>(null);
    const fileCountRef = useRef(0);
    const isAskingAboutLinkRef = useRef(false);
    const linkSourceRef = useRef<Element | null>(null);
    const requestRef = useRef(0);
    const saveBarRef = useRef<HTMLDivElement>(null);
    const sessionRef = useRef<AppSessionI | null>(null);

    const earlyInputGuard = useEarlyInputGuard();
    const {shownView, switchView} = useShownView(chatRequest?.side);

    const previewReports = useMemo(
        () => (mode === 'preview' ? createPreviewReports(instanceId) : undefined),
        [instanceId, mode]
    );

    const abandonRequest = useCallback(() => {
        requestRef.current++;
    }, []);

    const start = useCallback(
        async (app: LoadedAppI, request: number) => {
            const result = await compileInWorker(app.source);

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
                previewRun,
                type: 'running',
                workerCode: createWorkerSource(runtimeScript, app.user, result.code, app.hasIcon),
            });
        },
        [previewReports, runtimeScript]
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
            const app = await loadApp(instanceId, mode);

            const endMemory = createEndMemory(instanceId, app.user.id);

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
    }, [attempt, instanceId, mode, previewReports, start]);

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

    const sendChatAnswered = useCallback(() => sessionRef.current?.sendChatAnswered(), []);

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
            window.open(linkAddress.href, '_blank', 'noopener,noreferrer');
        }
    }, [linkAddress]);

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

    const isStopped = state.type === 'ended' || state.type === 'failed';
    const shownFile = state.type === 'running' ? barFile : undefined;
    const shownFileId = shownFile?.type === 'offered' ? shownFile.id : shownFile?.type;

    const {restart: restartGuard} = earlyInputGuard;

    useLayoutEffect(() => {
        restartGuard();
    }, [
        chatRequest?.agent,
        chatRequest?.side,
        chatRequest?.width,
        isSessionEnded,
        reports.count,
        restartGuard,
        shownFileId,
        shownView,
    ]);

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

        const run = createEndMemory(instanceId, app.user.id).startRun();

        const sendCall = createCallSender(instanceId);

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

        const reportCallError = (error: Error) => previewRun?.reportCallError(error);

        const session = startAppSession({
            container: containerRef.current,
            createFileTransfers: (send) =>
                createFileTransfers({
                    instanceId,
                    maxFileSizeBytes: app.maxFileSizeBytes,
                    onProblem: reportCallError,
                    onSavedFile: ({blob, name}) => offerFile({blob, name: toStoredFileName(name)}, {isStored: true}),
                    onSavedFileEnd: () => changeBar(undefined),
                    onSavedFileStart: startLoading,
                    onSessionEnded: () => setIsSessionEnded(true),
                    send,
                }),
            frameDocument,
            onCallError: reportCallError,
            onChat: setChatRequest,
            onDownload: (content) => offerFile(toDownloadFile(content), {isPartial: 'isPartial' in content}),
            onEnd: (end) => {
                previewRun?.reportEnd(end);

                run.finish(end.type === 'unresponsive' ? 'unresponsive' : 'clean');

                setState({app, end, type: 'ended'});
            },
            onOpenLink: (address) => {
                const openableAddress = toOpenableAddress(address, [window.location.origin, app.publicUrl]);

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

            run.finish('clean');
        };
    }, [focusApp, frameDocument, instanceId, state]);

    return (
        <EarlyInputGuardContext.Provider value={earlyInputGuard}>
            <div className="flex h-screen flex-col overflow-hidden bg-surface-neutral-primary text-content-neutral-primary">
                <ViewerBar
                    appName={state.app?.appName}
                    environment={state.app?.environment}
                    isPreview={mode === 'preview'}
                    isRunning={state.type === 'running'}
                    onStart={isStopped ? () => void open() : undefined}
                    onStop={stop}
                    onSwitchView={shownView === 'both' ? undefined : switchView}
                    ownerName={state.app?.ownerName}
                    switchViewLabel={shownView === 'chat' ? 'Show the app' : 'Show the chat'}
                />

                <p aria-live="polite" className="sr-only" role="status">
                    {shownFile?.type === 'loading' && <span>{LOADING_FILE_TEXT}</span>}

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

                {state.type === 'running' ? (
                    <div className="flex min-h-0 flex-1">
                        {chatRequest && (
                            <div
                                className={twMerge(
                                    'min-w-0',
                                    shownView === 'app' && 'hidden',
                                    shownView === 'both' && 'shrink-0 border-r border-stroke-neutral-secondary',
                                    shownView === 'chat' && 'flex-1'
                                )}
                                style={shownView === 'both' ? {width: `${chatRequest.width}%`} : undefined}
                            >
                                <ChatErrorBoundary key={chatRequest.agent}>
                                    <Suspense fallback={<p className="p-4 text-sm">{LOADING_CHAT_TEXT}</p>}>
                                        <ChatPane
                                            agentKey={chatRequest.agent}
                                            instanceId={instanceId}
                                            isPreview={mode === 'preview'}
                                            isShown={shownView !== 'app'}
                                            onAnswered={sendChatAnswered}
                                            onOpenLink={askAboutChatLink}
                                            onSessionEnded={endSession}
                                            publicUrl={state.app.publicUrl}
                                            suggestions={chatRequest.suggestions}
                                        />
                                    </Suspense>
                                </ChatErrorBoundary>
                            </div>
                        )}

                        <div
                            className={twMerge(
                                'min-w-0 flex-1 [&>iframe]:size-full [&>iframe]:border-0',
                                chatRequest && shownView === 'chat' && 'hidden'
                            )}
                            ref={containerRef}
                        />
                    </div>
                ) : (
                    <main className="flex flex-1 flex-col items-center justify-center gap-3 p-6 text-center">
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

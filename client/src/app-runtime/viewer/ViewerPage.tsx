import Button from '@/components/Button/Button';
import {useCallback, useEffect, useRef, useState} from 'react';

import {createWorkerSource} from '../worker/workerSource';
import {ViewerBar} from './ViewerBar';
import {type AppEndI, type AppReportI, type AppSessionI, startAppSession} from './appSession';
import {createCallSender} from './callSender';
import {compileInWorker} from './compile';
import {createEndMemory} from './endMemory';
import {type LoadedAppI, type ViewerModeType, loadApp} from './loadApp';

export interface ViewerPageProps {
    frameDocument: string;
    instanceId: string;
    mode: ViewerModeType;
    runtimeScript: string;
}

interface ReportsI {
    count: number;
    latest: AppReportI[];
}

type EndType = AppEndI | {type: 'person'};

type ViewerStateType =
    | {app: LoadedAppI; type: 'asking'}
    | {app?: LoadedAppI; message: string; type: 'failed'}
    | {app: LoadedAppI; end: EndType; type: 'ended'}
    | {app?: LoadedAppI; type: 'loading'}
    | {app: LoadedAppI; type: 'running'; workerCode: string};

const MAXIMUM_REPORTS = 20;

const NO_REPORTS: ReportsI = {count: 0, latest: []};

export const ViewerPage = ({frameDocument, instanceId, mode, runtimeScript}: ViewerPageProps) => {
    const [reports, setReports] = useState(NO_REPORTS);
    const [state, setState] = useState<ViewerStateType>({type: 'loading'});

    const containerRef = useRef<HTMLDivElement>(null);
    const requestRef = useRef(0);
    const sessionRef = useRef<AppSessionI | null>(null);

    const abandonRequest = useCallback(() => {
        requestRef.current++;
    }, []);

    const start = useCallback(
        async (app: LoadedAppI, request: number) => {
            const result = await compileInWorker(app.source);

            if (request !== requestRef.current) {
                return;
            }

            if ('error' in result) {
                const place = result.line ? `Line ${result.line}, column ${result.column}: ` : '';

                setState({
                    app,
                    message: `The app has an error and was not started. ${place}${result.error}`,
                    type: 'failed',
                });

                return;
            }

            setReports(NO_REPORTS);
            setState({app, type: 'running', workerCode: createWorkerSource(runtimeScript, app.user, result.code)});
        },
        [runtimeScript]
    );

    const open = useCallback(async () => {
        const request = ++requestRef.current;

        setState(({app}) => ({app, type: 'loading'}));

        try {
            const app = await loadApp(instanceId, mode);

            if (request !== requestRef.current) {
                return;
            }

            if (createEndMemory(instanceId, app.user.id).read()) {
                setState({app, type: 'asking'});
            } else {
                await start(app, request);
            }
        } catch (error) {
            if (request === requestRef.current) {
                setState(({app}) => ({
                    app,
                    message: error instanceof Error ? error.message : 'The app could not be loaded.',
                    type: 'failed',
                }));
            }
        }
    }, [instanceId, mode, start]);

    const confirm = useCallback(() => {
        if (state.type === 'asking') {
            void start(state.app, ++requestRef.current);
        }
    }, [start, state]);

    const stop = useCallback(() => {
        sessionRef.current?.stop();

        if (state.type === 'running') {
            createEndMemory(instanceId, state.app.user.id).forget();

            setState({app: state.app, end: {type: 'person'}, type: 'ended'});
        }
    }, [instanceId, state]);

    useEffect(() => {
        void open();

        return abandonRequest;
    }, [abandonRequest, open]);

    useEffect(() => {
        document.title = state.app ? `${state.app.appName} - ByteChef` : 'ByteChef';
    }, [state.app]);

    useEffect(() => {
        if (state.type !== 'running' || !containerRef.current) {
            return;
        }

        const {app, workerCode} = state;

        const endMemory = createEndMemory(instanceId, app.user.id);

        const handlePageHide = () => endMemory.forget();
        const handlePageShow = () => endMemory.remember('running');

        endMemory.remember('running');

        const session = startAppSession({
            container: containerRef.current,
            frameDocument,
            onEnd: (end) => {
                if (end.type === 'unresponsive') {
                    endMemory.remember('unresponsive');
                } else {
                    endMemory.forget();
                }

                setState({app, end, type: 'ended'});
            },
            onReport: (report) =>
                setReports(({count, latest}) => ({
                    count: count + 1,
                    latest: [report, ...latest].slice(0, MAXIMUM_REPORTS),
                })),
            sendCall: createCallSender(instanceId),
            title: app.appName,
            workerCode,
        });

        sessionRef.current = session;

        window.addEventListener('pagehide', handlePageHide);
        window.addEventListener('pageshow', handlePageShow);

        return () => {
            window.removeEventListener('pagehide', handlePageHide);
            window.removeEventListener('pageshow', handlePageShow);

            session.stop();

            sessionRef.current = null;

            if (endMemory.read() === 'running') {
                endMemory.forget();
            }
        };
    }, [frameDocument, instanceId, state]);

    const isStopped = state.type === 'ended' || state.type === 'failed';

    return (
        <div className="flex h-screen flex-col overflow-hidden bg-surface-neutral-primary text-content-neutral-primary">
            <ViewerBar
                appName={state.app?.appName}
                environment={state.app?.environment}
                isRunning={state.type === 'running'}
                onStart={isStopped ? () => void open() : undefined}
                onStop={stop}
                ownerName={state.app?.ownerName}
            />

            {reports.count > 0 && <Reports reports={reports} />}

            {state.type === 'running' ? (
                <div className="min-h-0 flex-1 [&>iframe]:size-full [&>iframe]:border-0" ref={containerRef} />
            ) : (
                <main className="flex flex-1 flex-col items-center justify-center gap-3 p-6 text-center">
                    {state.type === 'loading' && <p>The app is loading.</p>}

                    {state.type === 'failed' && <p className="max-w-2xl whitespace-pre-wrap">{state.message}</p>}

                    {state.type === 'asking' && (
                        <>
                            <p className="max-w-2xl">
                                This app did not end normally the last time it ran in this tab. It may have frozen the
                                page.
                            </p>

                            <Button label="Start anyway" onClick={confirm} />
                        </>
                    )}

                    {state.type === 'ended' && <EndMessage end={state.end} />}
                </main>
            )}
        </div>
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

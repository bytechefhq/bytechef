import {isFileRequest} from '@/app-runtime/viewer/fileTransfers';
import {describePart} from '@/app-runtime/viewer/selection';
import {PROTOCOL_VERSION} from '@/app-runtime/worker/protocol';

import {type HostType, createAppTools} from './appTools';
import {type ViewAppI, toViewApp} from './viewApp';

import type {FileAnswerType} from '@/app-runtime/frame/frameProtocol';
import type {EndMemoryI} from '@/app-runtime/viewer/endMemory';
import type {FileTransfersI} from '@/app-runtime/viewer/fileTransfers';
import type {SelectedPartI} from '@/app-runtime/viewer/selection';
import type {ViewerBackendI} from '@/app-runtime/viewer/viewerBackend';

export type SendCallType = ReturnType<ViewerBackendI['createCallSender']>;

export interface SampleDataI {
    createSendCall: (app: ViewAppI, appId: number) => SendCallType;
    isUnavailableError: (error: Error) => boolean;
}

interface ViewBackendOptionsI {
    appId: number;
    host: HostType;
    onFollowingChange: (isFollowing: boolean) => void;
    onProblem: (message: string) => void;
    sampleData: SampleDataI;
}

const FOLLOWING_TIME = 600_000;
const UNAVAILABLE_CHAT_TEXT = 'Chats do not work with sample data. Open the preview in ByteChef to try them.';
const UNAVAILABLE_FILE_TEXT = 'Files do not work with sample data.';

export function createViewBackend({
    appId,
    host,
    onFollowingChange,
    onProblem,
    sampleData: {createSendCall, isUnavailableError},
}: ViewBackendOptionsI): ViewerBackendI {
    const appTools = createAppTools(host, appId);

    let acceptedSha256: string | undefined;
    let lastActivityTime = performance.now();
    let loadedApp: ViewAppI | undefined;

    const recordActivity = () => {
        lastActivityTime = performance.now();
    };

    return {
        createCallSender: () => {
            if (!loadedApp) {
                throw new Error('The app was not loaded.');
            }

            const sendCall = createSendCall(loadedApp, appId);

            return (call, signal) => {
                recordActivity();

                return sendCall(call, signal);
            };
        },
        createEndMemory: ({sha256}): EndMemoryI => ({
            accept: () => {
                acceptedSha256 = sha256;
            },
            hasUncleanEnd: async () => loadedApp?.isAskedBefore === true && acceptedSha256 !== sha256,
            startRun: () => ({finish: () => undefined}),
        }),
        createFileTransfers: (_app, {send}) => createRefusingFileTransfers(send),
        deleteSelection: async () => undefined,
        id: String(appId),
        isExpectedError: isUnavailableError,
        loadApp: async () => {
            recordActivity();

            onFollowingChange(true);

            loadedApp = toViewApp(await appTools.readApp());

            return loadedApp;
        },
        loadSelection: async () => undefined,
        loadSourceState: async () => {
            if (performance.now() - lastActivityTime > FOLLOWING_TIME) {
                onFollowingChange(false);

                return {isRefused: true};
            }

            return {isRefused: false, sha256: await appTools.getSourceSha256()};
        },
        openLink: ({href}) => void openAddress(host, href, onProblem),
        ownAddresses: [],
        saveSelection: async (sha256, part) => {
            recordActivity();

            const savedPart = toSavedPart(await appTools.select(sha256, part), part);

            if (loadedApp) {
                await tellAboutSelection(host, appId, loadedApp, savedPart);
            }

            return savedPart;
        },
        sendReport: async (report) => {
            try {
                await appTools.report(report);

                return true;
            } catch {
                return false;
            }
        },
        unavailableChatText: UNAVAILABLE_CHAT_TEXT,
        unavailableDownloadText: UNAVAILABLE_FILE_TEXT,
    };
}

export async function openAddress(
    host: Pick<HostType, 'openLink'>,
    address: string,
    onProblem: (message: string) => void
) {
    try {
        const {isError} = await host.openLink({url: address});

        if (isError) {
            onProblem('The page was not opened.');
        }
    } catch {
        onProblem('The page could not be opened from here.');
    }
}

export function describeForClaude(part: SelectedPartI, columnNames: Set<string>) {
    const {column, line} = part;

    const isKnownColumn = column !== undefined && columnNames.has(column);

    return `${describePart({...part, column: isKnownColumn ? column : undefined})}, line ${line}`;
}

function createRefusingFileTransfers(send: (message: FileAnswerType) => void): FileTransfersI {
    let isStopped = false;

    return {
        receive: (message) => {
            const {kind, requestId} = message;

            if (isStopped || !isFileRequest(message) || kind === 'cancelFile' || !Number.isSafeInteger(requestId)) {
                return;
            }

            send({
                canRetry: false,
                kind: 'fileFailed',
                message: UNAVAILABLE_FILE_TEXT,
                requestId: requestId as number,
                version: PROTOCOL_VERSION,
            });
        },
        stop: () => {
            isStopped = true;
        },
    };
}

async function tellAboutSelection(
    host: Pick<HostType, 'updateModelContext'>,
    appId: number,
    {appName, columnNames}: ViewAppI,
    part: SelectedPartI
) {
    const text =
        `In the view of the ByteChef app ${JSON.stringify(appName)} (id ${appId}) the person selected ` +
        `${describeForClaude(part, columnNames)}. Their next message may be about this part.`;

    try {
        await host.updateModelContext({content: [{text, type: 'text'}]});
    } catch {
        console.warn('Claude was not told about the selected part.');
    }
}

function toSavedPart({column, line, names, parents}: Record<string, unknown>, part: SelectedPartI): SelectedPartI {
    return {
        ...(typeof column === 'string' && {column}),
        line: typeof line === 'number' ? line : part.line,
        names: isTexts(names) ? names : part.names,
        parents: isTexts(parents) ? parents : part.parents,
    };
}

function isTexts(value: unknown): value is string[] {
    return Array.isArray(value) && value.every((item) => typeof item === 'string');
}

import {
    type CallMessageI,
    type ChatAnsweredMessageI,
    type ChatClosedMessageI,
    type ChatMessageI,
    type DownloadMessageType,
    type ErrorMessageI,
    PROTOCOL_VERSION,
    type ResultMessageI,
    type UploadedFileI,
} from '../worker/protocol';

export type BudgetType =
    'callData' | 'calls' | 'elements' | 'layout' | 'messages' | 'operations' | 'text' | 'textNodes' | 'time' | 'work';

export interface BudgetExceededMessageI {
    budget: BudgetType;
    kind: 'budgetExceeded';
    version: number;
}

export interface CallErrorMessageI {
    kind: 'error';
    message: string;
    version: number;
    where: 'call';
}

export interface CancelFileMessageI {
    kind: 'cancelFile';
    requestId: number;
    version: number;
}

export interface ChooseFileMessageI {
    column: string;
    file: File;
    kind: 'chooseFile';
    pictures: boolean;
    requestId: number;
    tableKey: string;
    version: number;
}

export interface FileFailedMessageI {
    canRetry: boolean;
    kind: 'fileFailed';
    message: string;
    requestId: number;
    version: number;
}

export interface FileProgressMessageI {
    kind: 'fileProgress';
    percent: number;
    requestId: number;
    state: 'preparing' | 'sending';
    version: number;
}

export interface FileReadyMessageI {
    kind: 'fileReady';
    requestId: number;
    version: number;
}

export interface FileUploadedMessageI {
    kind: 'fileUploaded';
    requestId: number;
    upload: UploadedFileI;
    version: number;
}

export type StepType = 'first' | 'last' | 'next' | 'previous';

export interface FrameLocatedMessageI {
    column?: string;
    kind: 'located';
    line?: number;
    rect?: RectI;
    requestId: number;
    version: number;
}

export interface LocateElementMessageI {
    kind: 'locate';
    point?: PointI;
    requestId: number;
    step?: StepType;
    version: number;
    withLine: boolean;
}

export interface PointI {
    x: number;
    y: number;
}

export interface RectI extends PointI {
    height: number;
    width: number;
}

export interface ScrollMessageI extends PointI {
    deltaX: number;
    deltaY: number;
    kind: 'scroll';
    version: number;
}

export interface SelectingMessageI {
    isOn: boolean;
    kind: 'selecting';
    version: number;
}

export interface LoadIconMessageI {
    kind: 'loadIcon';
    requestId: number;
    version: number;
}

export interface LoadPictureMessageI {
    column: string;
    kind: 'loadPicture';
    requestId: number;
    rowId: number | string;
    tableKey: string;
    version: number;
}

export interface OpenLinkMessageI {
    address: string;
    kind: 'openLink';
    version: number;
}

export interface PictureLoadedMessageI {
    bytes: ArrayBuffer;
    height: number;
    kind: 'pictureLoaded';
    requestId: number;
    type: 'image/jpeg' | 'image/png' | 'image/webp';
    version: number;
    width: number;
}

export interface PingMessageI {
    kind: 'ping';
    sequence: number;
    version: number;
}

export interface PongMessageI {
    kind: 'pong';
    sequence: number;
    version: number;
}

export interface ReadyMessageI {
    kind: 'ready';
    version: number;
}

export interface RenderedMessageI {
    kind: 'rendered';
    version: number;
}

export interface RenderErrorMessageI {
    kind: 'renderError';
    message: string;
    op: string;
    version: number;
}

export interface SaveFileMessageI {
    column: string;
    kind: 'saveFile';
    requestId: number;
    rowId: number | string;
    tableKey: string;
    version: number;
}

export interface StartMessageI {
    code: string;
    kind: 'start';
    version: number;
}

export type RendererMessageType = BudgetExceededMessageI | RenderErrorMessageI;

export type FileAnswerType =
    FileFailedMessageI | FileProgressMessageI | FileReadyMessageI | FileUploadedMessageI | PictureLoadedMessageI;

export type FileRequestType =
    CancelFileMessageI | ChooseFileMessageI | LoadIconMessageI | LoadPictureMessageI | SaveFileMessageI;

export type WithoutRequestType<MessageType> = MessageType extends unknown
    ? Omit<MessageType, 'requestId' | 'version'>
    : never;

export type FrameMessageType =
    | CallErrorMessageI
    | CallMessageI
    | ChatClosedMessageI
    | ChatMessageI
    | DownloadMessageType
    | ErrorMessageI
    | FileRequestType
    | FrameLocatedMessageI
    | OpenLinkMessageI
    | PongMessageI
    | ReadyMessageI
    | RenderedMessageI
    | RendererMessageType
    | SelectingMessageI;

export type ViewerMessageType =
    | ChatAnsweredMessageI
    | FileAnswerType
    | LocateElementMessageI
    | PingMessageI
    | ResultMessageI
    | ScrollMessageI
    | SelectingMessageI
    | StartMessageI;

const FILE_ANSWER_KINDS: FileAnswerType['kind'][] = [
    'fileFailed',
    'fileProgress',
    'fileReady',
    'fileUploaded',
    'pictureLoaded',
];

export function isMessage(data: unknown, kind: string): data is Record<string, unknown> {
    if (typeof data !== 'object' || data === null) {
        return false;
    }

    const message = data as Record<string, unknown>;

    return message.kind === kind && message.version === PROTOCOL_VERSION;
}

export function isFileAnswerMessage(data: unknown): data is FileAnswerType {
    return FILE_ANSWER_KINDS.some((kind) => isMessage(data, kind) && Number.isSafeInteger(data.requestId));
}

export function isLocateElementMessage(data: unknown): data is LocateElementMessageI {
    return isMessage(data, 'locate') && Number.isSafeInteger(data.requestId);
}

export function isPingMessage(data: unknown): data is PingMessageI {
    return isMessage(data, 'ping') && Number.isSafeInteger(data.sequence);
}

export function isScrollMessage(data: unknown): data is ScrollMessageI {
    return isMessage(data, 'scroll');
}

export function isSelectingMessage(data: unknown): data is SelectingMessageI {
    return isMessage(data, 'selecting') && typeof data.isOn === 'boolean';
}

export function isStartMessage(data: unknown): data is StartMessageI {
    return isMessage(data, 'start') && typeof data.code === 'string';
}

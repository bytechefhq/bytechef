import type {ChatRequestI} from '../shared/chatRequest';
import type {DownloadContentType} from '../shared/download';

export const PROTOCOL_VERSION = 1;

export type StyleType = Record<string, number | string>;

export type AttributeValueType = boolean | null | number | string | string[] | StyleType;

export type AttributesType = Record<string, AttributeValueType>;

export type OperationType =
    | ['append', parentId: number, childId: number]
    | ['attributes', nodeId: number, attributes: AttributesType]
    | ['create', nodeId: number, tag: string]
    | ['createText', nodeId: number, text: string]
    | ['focus', nodeId: number]
    | ['insertBefore', parentId: number, childId: number, beforeId: number]
    | ['remove', nodeId: number]
    | ['scrollIntoView', nodeId: number]
    | ['setText', nodeId: number, text: string];

export interface UiMessageI {
    acknowledgedSequence: number;
    kind: 'ui';
    operations: OperationType[];
    version: number;
}

export interface UploadedFileI {
    isPicture: boolean;
    name: string;
    size: number;
    type: string;
    uploadId: string;
}

export interface FileFieldDescriptionI {
    attempt: number;
    canceled: number;
    column: string;
    descriptionIds: string;
    hasValue: boolean;
    isDisabled: boolean;
    isInvalid: boolean;
    isPictures: boolean;
    labelId: string;
    labelText: string;
    required: boolean;
    tableKey: string;
}

export type PictureSizeType = 'large' | 'medium' | 'small';

export interface PictureDescriptionI {
    alt: string;
    column: string;
    fileId: number | string | null;
    rowId: RowIdType;
    size: PictureSizeType;
    tableKey: string;
}

export interface SavedFileDescriptionI {
    column: string;
    rowId: RowIdType;
    tableKey: string;
}

export type FileEventDetailType =
    | {canRetry: boolean; message: string; state: 'failed'}
    | {choice: number; name: string; state: 'preparing' | 'sending'}
    | {state: 'busy' | 'canceled' | 'ready'}
    | {state: 'uploaded'; upload: UploadedFileI};

export type FilterOperationType =
    | 'CONTAINS_IGNORE_CASE'
    | 'EMPTY'
    | 'EQUALS'
    | 'GREATER'
    | 'GREATER_EQUALS'
    | 'LESS'
    | 'LESS_EQUALS'
    | 'NOT_EMPTY'
    | 'NOT_EQUALS';

export interface ConditionI {
    column: string;
    operation: FilterOperationType;
    value?: unknown;
}

export interface TableQueryI {
    conditions?: ConditionI[][];
    limit?: number;
    offset?: number;
    sorts?: {column: string; direction: 'ASC' | 'DESC'}[];
}

export type SummaryFunctionType = 'AVERAGE' | 'COUNT' | 'MAXIMUM' | 'MINIMUM' | 'SUM';

export type SummaryUnitType = 'DAY' | 'MONTH' | 'QUARTER' | 'WEEK' | 'YEAR';

export interface SummaryQueryI {
    conditions?: ConditionI[][];
    groupBy?: {column: string; unit?: SummaryUnitType}[];
    limit?: number;
    measures: {column?: string; function: SummaryFunctionType; name: string}[];
    sorts?: {column: string; direction: 'ASC' | 'DESC'}[];
    timeZone?: string;
}

export type ChartTypeType = 'bar' | 'line' | 'pie';

export interface ChartSeriesI {
    color: number;
    label: string;
    values: (number | null)[];
}

export type ChartDescriptionType =
    | {message: string; note?: string; title: string}
    | {
          categories: string[];
          format: string;
          note?: string;
          series: ChartSeriesI[];
          title: string;
          type: ChartTypeType;
      };

export type RowIdType = number | string;

export interface CallRequestI {
    column?: string;
    input?: Record<string, unknown>;
    key?: string;
    limit?: number;
    method: 'delete' | 'getRun' | 'insert' | 'list' | 'options' | 'runWorkflow' | 'summarize' | 'update';
    offset?: number;
    query?: SummaryQueryI | TableQueryI;
    rowId?: RowIdType;
    runId?: string;
    search?: string;
    values?: Record<string, unknown>;
}

export interface CallMessageI extends CallRequestI {
    id: number;
    kind: 'call';
    version: number;
}

export interface ChatAnsweredMessageI {
    kind: 'chatAnswered';
    version: number;
}

export interface ChatClosedMessageI {
    kind: 'chatClosed';
    version: number;
}

export interface ChatMessageI extends ChatRequestI {
    kind: 'chat';
    version: number;
}

export type DownloadMessageType = DownloadContentType & {id: number; kind: 'download'; version: number};

export interface LocateMessageI {
    kind: 'locate';
    nodeId: number;
    requestId: number;
    version: number;
}

export interface LocatedMessageI {
    column?: string;
    kind: 'located';
    line?: number;
    requestId: number;
    version: number;
}

export type ErrorPlaceType = 'event' | 'promise' | 'render' | 'script';

export interface ErrorMessageI {
    kind: 'error';
    line?: number;
    message: string;
    version: number;
    where: ErrorPlaceType;
}

export interface ResultMessageI {
    error?: string;
    id: number;
    kind: 'result';
    value?: unknown;
    version: number;
}

export const EVENT_TYPES = [
    'change',
    'click',
    'dblclick',
    'file',
    'focusin',
    'focusout',
    'input',
    'keydown',
    'submit',
] as const;

export type EventTypeType = (typeof EVENT_TYPES)[number];

export interface EventTargetI {
    checked?: boolean;
    id?: string;
    name?: string;
    type?: string;
    value?: string | string[];
}

export interface EventMessageI {
    ctrlKey?: boolean;
    detail?: FileEventDetailType;
    key?: string;
    kind: 'event';
    metaKey?: boolean;
    nodeId: number;
    sequence: number;
    shiftKey?: boolean;
    target: EventTargetI;
    type: EventTypeType;
    version: number;
}

export type WorkerMessageType =
    | CallMessageI
    | ChatClosedMessageI
    | ChatMessageI
    | DownloadMessageType
    | ErrorMessageI
    | LocatedMessageI
    | UiMessageI;

function isMessage(data: unknown, kind: string): data is Record<string, unknown> {
    if (typeof data !== 'object' || data === null) {
        return false;
    }

    const message = data as Record<string, unknown>;

    return message.kind === kind && message.version === PROTOCOL_VERSION;
}

function isFileEventDetail(detail: unknown) {
    return typeof detail === 'object' && detail !== null && 'state' in detail && typeof detail.state === 'string';
}

export function isChatAnsweredMessage(data: unknown): data is ChatAnsweredMessageI {
    return isMessage(data, 'chatAnswered');
}

export function isEventMessage(data: unknown): data is EventMessageI {
    return (
        isMessage(data, 'event') &&
        typeof data.nodeId === 'number' &&
        typeof data.sequence === 'number' &&
        typeof data.target === 'object' &&
        data.target !== null &&
        EVENT_TYPES.some((type) => type === data.type) &&
        (data.type !== 'file' || isFileEventDetail(data.detail))
    );
}

export function isLocateMessage(data: unknown): data is LocateMessageI {
    return isMessage(data, 'locate') && typeof data.nodeId === 'number' && typeof data.requestId === 'number';
}

export function isResultMessage(data: unknown): data is ResultMessageI {
    return (
        isMessage(data, 'result') &&
        typeof data.id === 'number' &&
        (data.error === undefined || typeof data.error === 'string')
    );
}

import {type FileValueI, isFileValue, isUpload} from './files';
import {isObject, isRowId} from './links';

import type {CallRequestI, RowIdType} from './protocol';

interface SavedUploadI {
    file: FileValueI | undefined;
    rowName: string;
    uploadId: string;
}

const MAXIMUM_SAVED_UPLOADS = 1000;

const MAXIMUM_WAIT_TIME = 60_000;

const openRowWrites = new Map<string, Promise<unknown>>();
const savedUploads = new Map<string, SavedUploadI>();

export function forgetSavedUploads(tableKey: string, rowId: RowIdType) {
    const rowName = toRowName(tableKey, rowId);

    for (const [cellName, savedUpload] of savedUploads) {
        if (savedUpload.rowName === rowName) {
            savedUploads.delete(cellName);
        }
    }
}

export function rememberSavedUploads({key, rowId, values}: CallRequestI, answer: unknown) {
    const row = isObject(answer) ? answer : {};

    const savedRowId = rowId ?? row.id;

    if (!key || !isRowId(savedRowId) || !isObject(values)) {
        return;
    }

    const rowName = toRowName(key, savedRowId);

    for (const [column, value] of Object.entries(values)) {
        if (value === undefined) {
            continue;
        }

        const cellName = toCellName(rowName, column);

        savedUploads.delete(cellName);

        if (isUpload(value)) {
            savedUploads.set(cellName, {file: toStoredFile(row[column]), rowName, uploadId: value.uploadId});
        }
    }

    for (const cellName of savedUploads.keys()) {
        if (savedUploads.size <= MAXIMUM_SAVED_UPLOADS) {
            break;
        }

        savedUploads.delete(cellName);
    }
}

export function replaceSavedUploads(request: CallRequestI): CallRequestI {
    const {key, rowId, values} = request;

    if (!key || !isRowId(rowId) || !isObject(values)) {
        return request;
    }

    const rowName = toRowName(key, rowId);

    const sentEntries = Object.entries(values).flatMap(([column, value]): [string, unknown][] => {
        const savedUpload = isUpload(value) ? savedUploads.get(toCellName(rowName, column)) : undefined;

        if (!savedUpload || savedUpload.uploadId !== (value as {uploadId: string}).uploadId) {
            return [[column, value]];
        }

        return savedUpload.file ? [[column, savedUpload.file]] : [];
    });

    return {...request, values: Object.fromEntries(sentEntries)};
}

export async function sendAfterUploads(
    {key, method, rowId, values}: CallRequestI,
    send: () => Promise<unknown>
): Promise<unknown> {
    if (method !== 'update' || !key || !isRowId(rowId)) {
        return await send();
    }

    const rowName = toRowName(key, rowId);

    const earlierWrite = openRowWrites.get(rowName);

    const hasUpload = isObject(values) && Object.values(values).some(isUpload);

    if (!earlierWrite && !hasUpload) {
        return await send();
    }

    const letNextWritesGo = () => {
        if (openRowWrites.get(rowName) === writeEnd) {
            openRowWrites.delete(rowName);
        }
    };

    const sendInTurn = () => {
        if (!hasUpload) {
            letNextWritesGo();
        }

        return send();
    };

    const write = earlierWrite ? waitForEnd(earlierWrite).then(sendInTurn) : send();

    const writeEnd = write.catch(() => undefined);

    openRowWrites.set(rowName, writeEnd);

    try {
        return await write;
    } finally {
        letNextWritesGo();
    }
}

function toCellName(rowName: string, column: string) {
    return JSON.stringify([rowName, column]);
}

function toRowName(tableKey: string, rowId: RowIdType) {
    return JSON.stringify([tableKey, String(rowId)]);
}

function toStoredFile(value: unknown) {
    return isFileValue(value) && !isUpload(value) ? value : undefined;
}

function waitForEnd(write: Promise<unknown>) {
    return new Promise<void>((resolve) => {
        const timeoutId = setTimeout(resolve, MAXIMUM_WAIT_TIME);

        void write.then(() => {
            clearTimeout(timeoutId);

            resolve();
        });
    });
}

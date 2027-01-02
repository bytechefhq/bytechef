import {getBusyFileMessage, getFailedFileMessage} from '../shared/fileMessages';

import type {CallRequestI, RowIdType, UploadedFileI} from './protocol';

export interface FileValueI {
    id: RowIdType;
    isPicture: boolean;
    name: string;
    size: number;
    type: string;
}

export type FileFieldStateType = 'busy' | 'failed' | 'free';

export interface FileFieldRegistrationI {
    remove: () => void;
    setState: (state: FileFieldStateType, canRetry?: boolean) => void;
}

interface FileFieldI {
    canRetry: boolean;
    column: string;
    labelText: string;
    state: FileFieldStateType;
    tableKey: string;
}

const BYTES_PER_UNIT = 1024;
const HELD_METHODS: CallRequestI['method'][] = ['insert', 'update'];
const SIZE_UNITS = ['B', 'KB', 'MB', 'GB'];

const fileFields = new Set<FileFieldI>();

export function checkFileFields(tableKey: string, method: CallRequestI['method'], values: unknown) {
    if (!HELD_METHODS.includes(method)) {
        return;
    }

    const tableFields = [...fileFields].filter((fileField) => fileField.tableKey === tableKey);

    const busyField = tableFields.find(({state}) => state === 'busy');

    if (busyField) {
        throw new Error(getBusyFileMessage(busyField.labelText));
    }

    const columns = Object.keys(values || {});

    const failedField = tableFields.find(
        ({column, state}) => state === 'failed' && (method === 'insert' || columns.includes(column))
    );

    if (failedField) {
        throw new Error(getFailedFileMessage(failedField.labelText, failedField.canRetry));
    }
}

export function formatFileSize(size: number) {
    let amount = size;
    let unitIndex = 0;

    while (amount >= BYTES_PER_UNIT && unitIndex < SIZE_UNITS.length - 1) {
        amount /= BYTES_PER_UNIT;
        unitIndex++;
    }

    return `${amount.toFixed(unitIndex === 0 || amount >= 10 ? 0 : 1)} ${SIZE_UNITS[unitIndex]}`;
}

export function isFileValue(value: unknown): value is FileValueI | UploadedFileI {
    if (typeof value !== 'object' || value === null) {
        return false;
    }

    const {id, isPicture, name, size, uploadId} = value as Partial<FileValueI & UploadedFileI>;

    return (
        typeof isPicture === 'boolean' &&
        typeof name === 'string' &&
        typeof size === 'number' &&
        (typeof uploadId === 'string' || typeof id === 'number' || typeof id === 'string')
    );
}

export function isSameFile(first: unknown, second: unknown) {
    if (!isFileValue(first) || !isFileValue(second)) {
        return isFileValue(first) === isFileValue(second);
    }

    if (isUpload(first) && isUpload(second)) {
        return first.uploadId === second.uploadId;
    }

    if (isUpload(first) || isUpload(second)) {
        return first.name === second.name && first.size === second.size && first.type === second.type;
    }

    return String(first.id) === String(second.id);
}

export function isUpload(value: unknown): value is Pick<UploadedFileI, 'uploadId'> {
    return typeof value === 'object' && value !== null && 'uploadId' in value && typeof value.uploadId === 'string';
}

export function registerFileField(tableKey: string, column: string, labelText: string): FileFieldRegistrationI {
    const fileField: FileFieldI = {canRetry: false, column, labelText, state: 'free', tableKey};

    fileFields.add(fileField);

    return {
        remove: () => {
            fileFields.delete(fileField);
        },
        setState: (state, canRetry = false) => {
            fileField.canRetry = canRetry;
            fileField.state = state;
        },
    };
}

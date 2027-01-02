import {
    type CellType,
    DOWNLOAD_TOO_LARGE_MESSAGE,
    type DownloadContentType,
    MAXIMUM_DOWNLOAD_BYTES,
    MAXIMUM_DOWNLOAD_COLUMNS,
    MAXIMUM_DOWNLOAD_ROWS,
    MAXIMUM_FILE_NAME_LENGTH,
    countDownloadCharacters,
} from '../shared/download';
import {sendRequest} from './calls';
import {toLabel} from './links';
import {findNote} from './summaries';

type ColumnType = string | {key: string; title?: unknown};

type TableContentType = {columns: ColumnType[]; rows: Record<string, unknown>[]};

export type ContentType = TableContentType | {text: string};

const FORM_MESSAGE = 'getContent must return {rows, columns} or {text}.';

export async function sendDownload(content: DownloadContentType): Promise<void> {
    await sendRequest({...content, kind: 'download'});
}

export function toDownloadContent(fileName: string, content: ContentType): DownloadContentType {
    if (typeof fileName !== 'string' || fileName === '') {
        throw new Error('A file needs a name.');
    }

    if (fileName.length > MAXIMUM_FILE_NAME_LENGTH) {
        throw new Error('A file name can have at most 1,000 characters.');
    }

    const downloadContent = isTextContent(content)
        ? {fileName, text: content.text}
        : {fileName, ...toTable(content as TableContentType)};

    if (countDownloadCharacters(downloadContent) > MAXIMUM_DOWNLOAD_BYTES) {
        throw new Error(DOWNLOAD_TOO_LARGE_MESSAGE);
    }

    return downloadContent;
}

function isObject(value: unknown) {
    return typeof value === 'object' && value !== null;
}

function isTextContent(content: ContentType): content is {text: string} {
    if (!isObject(content)) {
        throw new Error(FORM_MESSAGE);
    }

    const {columns, rows, text} = content as Record<string, unknown>;

    const isTable = Array.isArray(columns) && Array.isArray(rows) && text === undefined;
    const isText = typeof text === 'string' && columns === undefined && rows === undefined;

    if (!isTable && !isText) {
        throw new Error(FORM_MESSAGE);
    }

    return isText;
}

function toCell(value: unknown): CellType {
    if (value === null || value === undefined) {
        return null;
    }

    if (typeof value === 'boolean' || typeof value === 'string') {
        return value;
    }

    if (typeof value === 'number') {
        return Number.isFinite(value) ? value : null;
    }

    if (typeof value === 'bigint') {
        return String(value);
    }

    if (value instanceof Date) {
        return value.toJSON();
    }

    const label = toLabel(value);

    return typeof label === 'string' ? label : (JSON.stringify(value) ?? null);
}

function toTable({columns, rows}: TableContentType) {
    if (columns.length === 0) {
        throw new Error('A file needs at least one column.');
    }

    if (columns.length > MAXIMUM_DOWNLOAD_COLUMNS || rows.length > MAXIMUM_DOWNLOAD_ROWS) {
        throw new Error(DOWNLOAD_TOO_LARGE_MESSAGE);
    }

    const headers: string[] = [];
    const keys: string[] = [];

    for (const column of columns) {
        const {key, title} = typeof column === 'string' ? {key: column, title: column} : column || {};

        if (typeof key !== 'string') {
            throw new Error(FORM_MESSAGE);
        }

        headers.push(typeof title === 'string' ? title : key);
        keys.push(key);
    }

    const cells: CellType[][] = [];

    for (const row of rows) {
        if (!isObject(row) || Array.isArray(row)) {
            throw new Error(FORM_MESSAGE);
        }

        cells.push(keys.map((key) => toCell(row[key])));
    }

    return {columns: headers, ...(findNote(rows) && {isPartial: true as const}), rows: cells};
}

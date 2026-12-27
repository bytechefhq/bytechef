import {
    type CellType,
    DOWNLOAD_TOO_LARGE_MESSAGE,
    type DownloadContentType,
    MAXIMUM_DOWNLOAD_BYTES,
} from '../shared/download';

export interface DownloadFileI {
    blob: Blob;
    name: string;
}

type ExtensionType = 'csv' | 'json' | 'txt';

const ADDRESS_LIFETIME = 60_000;
const BYTE_ORDER_MARK = '\ufeff';
const DEFAULT_NAME = 'download';
const ENDING = /\.[^. ]{1,20}$/u;
const FORMULA_START = /^(?:[ "\u00a0\ufeff]*(?=[=+\-@\uff1d\uff0b\uff0d\uff20])|(?=[\t\r\n]))/;
const FORMULA_PART = /([;\t\r\n][ "\u00a0\ufeff]*)([=+\-@\uff1d\uff0b\uff0d\uff20][^;\t\r\n]*)/g;
const INVISIBLE_CHARACTERS = /[\p{Cc}\p{Cs}\u061c\u200b\u200e\u200f\u2028-\u202e\u2066-\u2069\ufeff]/gu;
const MAXIMUM_NAME_LENGTH = 100;
const NAME_END = /[. \p{Cs}]+$/u;
const NAME_START = /^[. ]+/;
const NUMBER = /^[+-]?(\d+(\.\d*)?|\.\d+)(e[+-]?\d+)?$/i;
const RESERVED_CHARACTERS = /[/\\:*?"<>|]/g;
const RESERVED_NAME = /^(?:aux|con|conin\$|conout\$|nul|prn|(?:com|lpt)[\d\u00b2\u00b3\u00b9])(?=\s*(?:\.|$))/i;

const CONTENT_TYPES: Record<ExtensionType, string> = {
    csv: 'text/csv;charset=utf-8',
    json: 'application/json',
    txt: 'text/plain',
};

export function saveFile({blob, name}: DownloadFileI): void {
    const address = URL.createObjectURL(blob);
    const link = document.createElement('a');

    link.download = name;
    link.href = address;

    link.click();

    setTimeout(() => URL.revokeObjectURL(address), ADDRESS_LIFETIME);
}

export function toCsv(columns: string[], rows: CellType[][]): string {
    const lines = [columns, ...rows].map((cells) => {
        const fields = cells.map(toField);

        return `${fields.join(',')}\r\n`;
    });

    return lines.join('');
}

export function toDownloadFile(content: DownloadContentType): DownloadFileI {
    if ('text' in content) {
        const extension = /\.json$/i.test(content.fileName) ? 'json' : 'txt';

        return createFile(content.fileName, extension, content.text);
    }

    return createFile(content.fileName, 'csv', `${BYTE_ORDER_MARK}${toCsv(content.columns, content.rows)}`);
}

export function toFileName(name: string, extension: ExtensionType): string {
    const ending = `.${extension}`;

    let baseName = cleanName(name);

    const lowerCaseName = baseName.toLowerCase();

    if (lowerCaseName.endsWith(ending)) {
        baseName = baseName.slice(0, -ending.length);
    }

    baseName = baseName.replace(NAME_START, '');
    baseName = baseName.slice(0, MAXIMUM_NAME_LENGTH - ending.length);
    baseName = baseName.replace(NAME_END, '');

    return `${baseName || DEFAULT_NAME}${ending}`;
}

export function toStoredFileName(name: string): string {
    let fileName = cleanName(name);

    fileName = fileName.replace(NAME_START, '');
    fileName = fileName.replace(RESERVED_NAME, '_$&');

    if (fileName.length > MAXIMUM_NAME_LENGTH) {
        fileName = shortenName(fileName);
    }

    return fileName || DEFAULT_NAME;
}

function cleanName(name: string) {
    let cleanedName = name.replace(INVISIBLE_CHARACTERS, '');

    cleanedName = cleanedName.replace(RESERVED_CHARACTERS, '_');

    return cleanedName.replace(NAME_END, '');
}

function createFile(fileName: string, extension: ExtensionType, text: string): DownloadFileI {
    const blob = new Blob([text], {type: CONTENT_TYPES[extension]});

    if (blob.size > MAXIMUM_DOWNLOAD_BYTES) {
        throw new Error(DOWNLOAD_TOO_LARGE_MESSAGE);
    }

    return {blob, name: toFileName(fileName, extension)};
}

function shortenName(name: string) {
    const [ending] = ENDING.exec(name) ?? [];

    if (!ending) {
        const shortName = name.slice(0, MAXIMUM_NAME_LENGTH).replace(NAME_END, '');

        return shortName.replaceAll('.', '_');
    }

    const baseName = name.slice(0, -ending.length).slice(0, MAXIMUM_NAME_LENGTH - ending.length);

    return `${baseName.replace(NAME_END, '')}${ending}`;
}

function toField(cell: CellType) {
    if (typeof cell !== 'string') {
        return cell === null ? '' : String(cell);
    }

    const guardedParts = cell.replace(FORMULA_PART, (match, start: string, part: string) =>
        NUMBER.test(part) ? match : `${start}'${part}`
    );

    const text = guardedParts.replace(FORMULA_START, (start) =>
        NUMBER.test(cell.slice(start.length)) ? start : `${start}'`
    );

    return /[",\r\n]/.test(text) ? `"${text.replaceAll('"', '""')}"` : text;
}

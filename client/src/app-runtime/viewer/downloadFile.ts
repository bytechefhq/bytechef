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

export const DEFAULT_NAME = 'download';

type ExtensionType = 'csv' | 'json' | 'txt';

const ADDRESS_LIFETIME = 60_000;
const BYTE_ORDER_MARK = '\ufeff';
const ENDING = /\.[^. ]{1,20}$/u;
const FORMULA_START = /^(?:[ "\u00a0\ufeff]*(?=[=+\-@\uff1d\uff0b\uff0d\uff20])|(?=[\t\r\n]))/;
const FORMULA_PART = /([;\t\r\n][ "\u00a0\ufeff]*)([=+\-@\uff1d\uff0b\uff0d\uff20][^;\t\r\n]*)/g;
const HIDDEN_CHARACTERS = /[\u00ad\u115f\u1160\u2060\u3164\uffa0\u{e0000}-\u{e007f}]/gu;
const INVISIBLE_CHARACTERS = /[\p{Cc}\p{Cs}\u061c\u200b\u200e\u200f\u2028-\u202e\u2066-\u2069\ufeff]/gu;
const MAXIMUM_NAME_BYTES = 240;
const MAXIMUM_NAME_LENGTH = 100;
const NAME_END = /[. \p{Cs}]+$/u;
const NAME_START = /^[. ]+/;
const NUMBER = /^[+-]?(\d+(\.\d*)?|\.\d+)(e[+-]?\d+)?$/i;
const RESERVED_CHARACTERS = /[/\\:*?"<>|]/g;
const RESERVED_NAME = /^(?:aux|con|conin\$|conout\$|nul|prn|(?:com|lpt)[\d\u00b2\u00b3\u00b9])(?=\s*(?:\.|$))/i;
const SPACES = /\p{Zs}+/gu;
const STORED_NAME_END = /[. \u200c\u200d]+$/;
const STORED_NAME_START = /^[. \u200c\u200d]+/;
const TEXT_ENCODER = new TextEncoder();
const VISIBLE_CHARACTER = /[^\p{C}\p{Default_Ignorable_Code_Point}\p{Z}.\u2800]/u;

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

    fileName = fileName.replace(HIDDEN_CHARACTERS, '');
    fileName = fileName.replace(SPACES, ' ');
    fileName = fileName.replace(STORED_NAME_START, '');
    fileName = fileName.replace(STORED_NAME_END, '');

    if (!VISIBLE_CHARACTER.test(fileName)) {
        return DEFAULT_NAME;
    }

    fileName = shortenName(fileName);

    return RESERVED_NAME.test(fileName) ? shortenName(`_${fileName}`) : fileName;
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

function cutName(name: string, endingLength = 0, endingBytes = 0) {
    let byteCount = endingBytes;
    let cutLength = 0;

    for (const character of name) {
        byteCount += getByteCount(character);

        if (byteCount > MAXIMUM_NAME_BYTES || cutLength + character.length + endingLength > MAXIMUM_NAME_LENGTH) {
            break;
        }

        cutLength += character.length;
    }

    return name.slice(0, cutLength);
}

function getByteCount(text: string) {
    const bytes = TEXT_ENCODER.encode(text);

    return bytes.length;
}

function shortenName(name: string) {
    const shortName = cutName(name);

    if (shortName === name) {
        return name;
    }

    const [ending] = ENDING.exec(name) ?? [];

    if (!ending) {
        const trimmedName = shortName.replace(STORED_NAME_END, '');

        return trimmedName.replaceAll('.', '_');
    }

    const baseName = cutName(name.slice(0, -ending.length), ending.length, getByteCount(ending));

    return `${baseName.replace(STORED_NAME_END, '')}${ending}`;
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

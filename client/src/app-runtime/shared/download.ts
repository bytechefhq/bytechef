export type CellType = boolean | null | number | string;

export type DownloadContentType =
    {columns: string[]; fileName: string; isPartial?: true; rows: CellType[][]} | {fileName: string; text: string};

export const DOWNLOAD_TOO_LARGE_MESSAGE = 'This file is too large to save';
export const MAXIMUM_DOWNLOAD_BYTES = 5_242_880;
export const MAXIMUM_DOWNLOAD_COLUMNS = 50;
export const MAXIMUM_DOWNLOAD_ROWS = 5000;
export const MAXIMUM_FILE_NAME_LENGTH = 1000;

const BOOLEAN_CHARACTERS = 5;

export function countDownloadCharacters(content: DownloadContentType): number {
    let characterCount = content.fileName.length;

    if ('text' in content) {
        return characterCount + content.text.length;
    }

    for (const cells of [content.columns, ...content.rows]) {
        for (const cell of cells) {
            characterCount += countCellCharacters(cell);

            if (characterCount > MAXIMUM_DOWNLOAD_BYTES) {
                return characterCount;
            }
        }
    }

    return characterCount;
}

export function readDownload(message: Record<string, unknown>): DownloadContentType | undefined {
    const content = readContent(message);

    return content && countDownloadCharacters(content) <= MAXIMUM_DOWNLOAD_BYTES ? content : undefined;
}

function countCellCharacters(cell: CellType) {
    if (cell === null) {
        return 0;
    }

    return typeof cell === 'boolean' ? BOOLEAN_CHARACTERS : String(cell).length;
}

function isCell(value: unknown): value is CellType {
    return value === null || typeof value === 'boolean' || typeof value === 'string' || Number.isFinite(value);
}

function isText(value: unknown): value is string {
    return typeof value === 'string';
}

function readContent({
    columns,
    fileName,
    isPartial,
    rows,
    text,
}: Record<string, unknown>): DownloadContentType | undefined {
    if (!isText(fileName) || fileName === '' || fileName.length > MAXIMUM_FILE_NAME_LENGTH) {
        return undefined;
    }

    if (text !== undefined) {
        return isText(text) && columns === undefined && rows === undefined ? {fileName, text} : undefined;
    }

    const readColumns = readList(columns, 1, MAXIMUM_DOWNLOAD_COLUMNS, isText);

    if (!readColumns || !Array.isArray(rows) || rows.length > MAXIMUM_DOWNLOAD_ROWS) {
        return undefined;
    }

    const readRows: CellType[][] = [];

    for (const row of rows) {
        const cells = readList(row, readColumns.length, readColumns.length, isCell);

        if (!cells) {
            return undefined;
        }

        readRows.push(cells);
    }

    return {columns: readColumns, fileName, ...(isPartial === true && {isPartial}), rows: readRows};
}

function readList<ItemType>(
    list: unknown,
    minimumLength: number,
    maximumLength: number,
    isItem: (item: unknown) => item is ItemType
): ItemType[] | undefined {
    if (!Array.isArray(list) || list.length < minimumLength || list.length > maximumLength) {
        return undefined;
    }

    const items: ItemType[] = [];

    for (const item of list) {
        if (!isItem(item)) {
            return undefined;
        }

        items.push(item);
    }

    return items;
}

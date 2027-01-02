interface DownloadDataTableFileParamsI {
    columnName: string;
    dataTableId: string;
    environmentId: string;
    fileName: string;
    rowId: string;
}

const NOT_SAVED_MESSAGE = 'The file could not be saved. Please try again.';

export default async function downloadDataTableFile({
    columnName,
    dataTableId,
    environmentId,
    fileName,
    rowId,
}: DownloadDataTableFileParamsI): Promise<void> {
    const filePath = `/api/automation/internal/data-tables/${encodeURIComponent(dataTableId)}/rows/${encodeURIComponent(rowId)}/files/${encodeURIComponent(columnName)}/content`;

    let response: Response;

    try {
        response = await fetch(`${filePath}?environmentId=${encodeURIComponent(environmentId)}`, {
            credentials: 'same-origin',
        });
    } catch (error) {
        throw new Error(NOT_SAVED_MESSAGE, {cause: error});
    }

    if (response.status === 401) {
        return;
    }

    if (response.status === 403) {
        throw new Error("You don't have access to this file.");
    }

    if (response.status === 404) {
        throw new Error('The file is no longer there.');
    }

    if (response.status === 429) {
        throw new Error('Too many files are being opened. Try again in a moment.');
    }

    if (!response.ok) {
        throw new Error(NOT_SAVED_MESSAGE);
    }

    let blob: Blob;

    try {
        blob = await response.blob();
    } catch (error) {
        throw new Error(NOT_SAVED_MESSAGE, {cause: error});
    }

    const url = URL.createObjectURL(blob);

    try {
        const anchor = document.createElement('a');

        anchor.href = url;
        anchor.download = fileName;

        document.body.appendChild(anchor);

        anchor.click();
        anchor.remove();
    } finally {
        URL.revokeObjectURL(url);
    }
}

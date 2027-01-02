export const getBusyFileMessage = (label: string) => `Wait until the file for "${label}" is uploaded.`;

export const getFailedFileMessage = (label: string, canRetry: boolean) =>
    `The file for "${label}" was not uploaded. ${canRetry ? 'Try again' : 'Choose another one'}, or click Cancel to save without it.`;

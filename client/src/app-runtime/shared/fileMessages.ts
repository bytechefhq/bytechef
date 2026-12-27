export const getBusyFileMessage = (label: string) => `Wait until the file for "${label}" is uploaded.`;

export const getFailedFileMessage = (label: string) =>
    `The file for "${label}" was not uploaded. Try again, or click Cancel to save without it.`;

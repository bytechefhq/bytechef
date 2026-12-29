export const getUploadErrorMessage = async (response: Response): Promise<string> => {
    try {
        const body = await response.json();

        const message = body?.message ?? body?.detail ?? body?.error;

        if (typeof message === 'string') {
            return message;
        }
    } catch (error) {
        console.warn('The upload error response is not JSON', error);
    }

    return `Upload failed: ${response.status} ${response.statusText}`.trim();
};

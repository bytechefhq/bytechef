/**
 * Extracts text chunk from streaming data.
 * Text is returned unchanged. For an object the text is taken from the common field names.
 *
 * @param data - The incoming streaming data (can be a plain string, a primitive or an object)
 * @returns Extracted text chunk as a string
 */
export function extractStreamChunk(data: unknown): string {
    if (typeof data === 'string') {
        return data;
    }

    if (typeof data === 'number' || typeof data === 'boolean') {
        return String(data);
    }

    const record = data as {
        content?: unknown;
        delta?: unknown;
        message?: unknown;
        text?: unknown;
        token?: unknown;
    } | null;

    const value =
        record?.text ??
        record?.delta ??
        record?.token ??
        record?.message ??
        (record?.content as Array<{text?: unknown}> | undefined)?.[0]?.text ??
        record?.content ??
        '';

    return typeof value === 'string' ? value : String(value ?? '');
}

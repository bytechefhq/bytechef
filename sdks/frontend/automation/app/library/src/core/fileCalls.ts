import type {CallOptions} from './connections';
import type {RequestResult} from './request';
import {invalidResponse} from './response';

export interface UploadFileOptions extends CallOptions {
    /** The name of the file. A `File` brings its own; a `Blob` needs this one. */
    name?: string;
}

const FILE_HEADERS: readonly string[] = [
    'cache-control',
    'content-disposition',
    'content-security-policy',
    'content-type',
    'cross-origin-resource-policy',
    'x-content-type-options',
];

const FILE_NAME_HEADER = 'x-bytechef-file-name';

export const FILE_TIMEOUT_MS = 130_000;

function encodeFileName(name: string): string {
    return encodeURIComponent(name.replace(/\p{Cs}/gu, '\ufffd'));
}

function isProtected(headers: Record<string, string>): boolean {
    const [contentTypeOptions = ''] = (headers['x-content-type-options'] ?? '').split(',');

    const contentDisposition = headers['content-disposition'] ?? '';
    const contentSecurityPolicy = headers['content-security-policy'] ?? '';

    return (
        /^\s*attachment\s*(;|$)/i.test(contentDisposition) &&
        /^\s*nosniff\s*$/i.test(contentTypeOptions) &&
        /\S/.test(contentSecurityPolicy)
    );
}

export function toFileNameHeaders(file: Blob, name: string | undefined): Record<string, string> {
    const fileName = name ?? (file as Partial<File> | undefined)?.name;

    if (!(file instanceof Blob) || typeof fileName !== 'string') {
        throw new TypeError('Pass a File, or a Blob together with the name option');
    }

    return {[FILE_NAME_HEADER]: encodeFileName(fileName)};
}

export function toFileResponse({data, headers = {}, status}: RequestResult<ArrayBuffer>, path: string): Response {
    if (status !== 200 || !isProtected(headers)) {
        throw invalidResponse(status, path, 'a file and the headers that keep it from running in a browser');
    }

    return new Response(data, {
        headers: Object.entries(headers).filter(([name]) => FILE_HEADERS.includes(name)),
    });
}

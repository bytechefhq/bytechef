import {toOptionalString, toRecord} from '../shared/toRecord';

export interface FileDataI {
    language?: string;
    name?: string;
    source: string;
}

const MIME_TYPE_LANGUAGES: Record<string, string> = {
    'application/json': 'json',
    'application/xml': 'xml',
    'text/css': 'css',
    'text/csv': 'plaintext',
    'text/html': 'xml',
    'text/javascript': 'javascript',
    'text/markdown': 'markdown',
    'text/plain': 'plaintext',
    'text/x-python': 'python',
    'text/xml': 'xml',
    'text/yaml': 'yaml',
};

export function extractFileData(structuredContent: unknown): FileDataI | undefined {
    const content = toRecord(structuredContent);

    if (!content || typeof content.content !== 'string') {
        return undefined;
    }

    const mimeType = toOptionalString(content.mimeType);

    return {
        language: mimeType ? MIME_TYPE_LANGUAGES[mimeType] : undefined,
        name: toOptionalString(content.name),
        source: content.content,
    };
}

import {CodeDataI} from './CodeView';
import {toOptionalString, toRecord} from './toRecord';

export function extractSourceData(structuredContent: unknown): CodeDataI | undefined {
    const content = toRecord(structuredContent);

    if (!content || typeof content.source !== 'string') {
        return undefined;
    }

    return {
        language: toOptionalString(content.language),
        name: toOptionalString(content.name),
        source: content.source,
    };
}

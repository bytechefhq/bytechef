export function isMustNotContain(configuration: Record<string, unknown>): boolean {
    if (configuration.mode != null) {
        return configuration.mode === 'MUST_NOT_CONTAIN';
    }

    return configuration.mustNotContain === true;
}

export function isMustNotMatch(configuration: Record<string, unknown>): boolean {
    if (configuration.mode != null) {
        return configuration.mode === 'MUST_NOT_MATCH';
    }

    return configuration.mustNotMatch === true;
}

export function toJsonSchemaText(schema: unknown): string {
    if (schema == null) {
        return '';
    }

    if (typeof schema === 'string') {
        return schema;
    }

    return JSON.stringify(schema, null, 2);
}

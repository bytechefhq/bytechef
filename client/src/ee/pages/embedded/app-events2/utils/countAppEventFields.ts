export function countAppEventFields(schema: string): number | undefined {
    try {
        const payload: unknown = JSON.parse(schema);

        if (payload !== null && typeof payload === 'object' && !Array.isArray(payload)) {
            return Object.keys(payload).length;
        }
    } catch {
        return undefined;
    }

    return undefined;
}

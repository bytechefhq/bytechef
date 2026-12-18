import {expandDottedPaths} from '@/pages/platform/mcp-servers/utils/buildToolParametersPayload';
import {isEmptyToolValue} from '@/pages/platform/mcp-servers/utils/mcpToolAiFill';

function isPlainObject(value: unknown): value is Record<string, unknown> {
    return value !== null && typeof value === 'object' && !Array.isArray(value);
}

function fillEmptyValues(
    values: Record<string, unknown>,
    fillValues: Record<string, unknown>
): Record<string, unknown> {
    const filledValues = {...values};

    for (const [name, fillValue] of Object.entries(fillValues)) {
        const value = values[name];

        if (isEmptyToolValue(value)) {
            filledValues[name] = fillValue;
        } else if (isPlainObject(value) && isPlainObject(fillValue)) {
            filledValues[name] = fillEmptyValues(value, fillValue);
        }
    }

    return filledValues;
}

export default function fillEmptyToolInputs(
    parameters: Record<string, unknown>,
    aiValues: Record<string, string> = {}
): Record<string, unknown> {
    return fillEmptyValues(parameters, expandDottedPaths(aiValues));
}

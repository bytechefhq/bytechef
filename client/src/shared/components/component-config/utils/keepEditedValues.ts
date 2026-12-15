import isEqual from 'react-fast-compare';

interface KeepEditedValuesParamsI {
    currentValues: Record<string, unknown>;
    nextDefaults: Record<string, unknown>;
    previousDefaults: Record<string, unknown>;
}

function isPlainObject(value: unknown): value is Record<string, unknown> {
    return value !== null && typeof value === 'object' && !Array.isArray(value);
}

function isEmpty(value: unknown): boolean {
    return value === undefined || value === null || value === '';
}

export default function keepEditedValues({
    currentValues,
    nextDefaults,
    previousDefaults,
}: KeepEditedValuesParamsI): Record<string, unknown> {
    const values = {...currentValues};

    for (const [name, nextDefault] of Object.entries(nextDefaults)) {
        const currentValue = currentValues[name];
        const previousDefault = previousDefaults[name];

        if (isPlainObject(currentValue) && isPlainObject(nextDefault)) {
            values[name] = keepEditedValues({
                currentValues: currentValue,
                nextDefaults: nextDefault,
                previousDefaults: isPlainObject(previousDefault) ? previousDefault : {},
            });

            continue;
        }

        const isUnedited =
            (isEmpty(currentValue) && isEmpty(previousDefault)) || isEqual(currentValue, previousDefault);

        if (isUnedited) {
            values[name] = nextDefault;
        }
    }

    return values;
}

import {isRecord} from './attributes';
import {MAXIMUMS, createRateLimit} from './budgets';

type CallCheckType = 'exceeded' | 'plain' | 'refused';

const CHARACTERS_PER_VALUE = 50;
const MAXIMUM_CHARACTERS = 5_000_000;
const MAXIMUM_DEPTH = 100;
const MAXIMUM_VALUES = 100_000;

export function createCallCheck() {
    const takeCallData = createRateLimit(MAXIMUMS.callData);

    return (data: unknown): CallCheckType => {
        const readObjects = new Set<object>();
        const waitingValues = [{depth: 0, value: data}];

        let characterCount = 0;
        let valueCount = 0;

        while (waitingValues.length > 0) {
            const {depth, value} = waitingValues.pop()!;

            let isRefused = false;
            let names: string[] = [];
            let newCharacterCount = 0;
            let newValueCount = depth === 0 ? 1 : 0;

            if (typeof value === 'string') {
                newCharacterCount = value.length;
            } else if (Array.isArray(value) || isRecord(value)) {
                const isLong = Array.isArray(value) && value.length > MAXIMUM_VALUES;

                isRefused = readObjects.has(value) || depth > MAXIMUM_DEPTH || isLong;
                names = isRefused ? [] : Object.keys(value);
                newValueCount += isLong ? MAXIMUM_VALUES : names.length;

                readObjects.add(value);
            } else {
                isRefused = !isSimpleValue(value) && typeof value !== 'string';
            }

            if (!takeCallData(newCharacterCount + newValueCount * CHARACTERS_PER_VALUE)) {
                return 'exceeded';
            }

            characterCount += newCharacterCount;
            valueCount += names.length;

            if (
                isRefused ||
                characterCount > MAXIMUM_CHARACTERS ||
                valueCount > MAXIMUM_VALUES ||
                (Array.isArray(value) && names.some((name) => !isPlace(name, value.length)))
            ) {
                return 'refused';
            }

            for (const name of names) {
                if (!Array.isArray(value)) {
                    characterCount += name.length;

                    if (!takeCallData(name.length)) {
                        return 'exceeded';
                    }
                }

                waitingValues.push({depth: depth + 1, value: (value as Record<string, unknown>)[name]});
            }
        }

        return 'plain';
    };
}

function isPlace(name: string, length: number) {
    const place = Number(name);

    return place < length && String(place) === name;
}

function isSimpleValue(value: unknown) {
    return value === null || value instanceof Date || ['boolean', 'number', 'undefined'].includes(typeof value);
}

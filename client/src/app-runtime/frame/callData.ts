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

            let newCharacterCount = 0;
            let newValueCount = 0;

            if (typeof value === 'string') {
                newCharacterCount = value.length;
            } else if (Array.isArray(value) || isRecord(value)) {
                if (readObjects.has(value) || depth > MAXIMUM_DEPTH) {
                    return 'refused';
                }

                readObjects.add(value);

                const names = listNames(value, MAXIMUM_VALUES - valueCount);

                if (!names) {
                    return 'refused';
                }

                newCharacterCount = Array.isArray(value) ? 0 : names.reduce((sum, name) => sum + name.length, 0);
                newValueCount = names.length;

                for (const name of names) {
                    waitingValues.push({depth: depth + 1, value: (value as Record<string, unknown>)[name]});
                }
            } else if (!isSimpleValue(value)) {
                return 'refused';
            }

            characterCount += newCharacterCount;
            valueCount += newValueCount;

            if (characterCount > MAXIMUM_CHARACTERS) {
                return 'refused';
            }

            const amount = newCharacterCount + newValueCount * CHARACTERS_PER_VALUE;

            if (amount > 0 && !takeCallData(amount)) {
                return 'exceeded';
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

function listNames(value: Record<string, unknown> | unknown[], maximum: number) {
    const names: string[] = [];

    if (Array.isArray(value) && value.length > maximum) {
        return undefined;
    }

    for (const name in value) {
        if (names.length === maximum || (Array.isArray(value) && !isPlace(name, value.length))) {
            return undefined;
        }

        names.push(name);
    }

    return names;
}

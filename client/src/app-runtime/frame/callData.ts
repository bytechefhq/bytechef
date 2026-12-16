import {isRecord} from './attributes';

const MAXIMUM_CHARACTERS = 5_000_000;
const MAXIMUM_DEPTH = 100;
const MAXIMUM_VALUES = 1_000_000;

export function isPlainData(data: unknown) {
    const waitingValues = [{depth: 0, value: data}];

    let characterCount = 0;
    let valueCount = 0;

    while (waitingValues.length > 0) {
        const {depth, value} = waitingValues.pop()!;

        if (typeof value === 'string') {
            characterCount += value.length;
        } else if (Array.isArray(value)) {
            valueCount += value.length;

            if (valueCount <= MAXIMUM_VALUES) {
                value.forEach((item) => waitingValues.push({depth: depth + 1, value: item}));
            }
        } else if (isRecord(value)) {
            for (const name in value) {
                characterCount += name.length;

                if (++valueCount > MAXIMUM_VALUES) {
                    break;
                }

                waitingValues.push({depth: depth + 1, value: value[name]});
            }
        } else if (!isSimpleValue(value)) {
            return false;
        }

        if (depth > MAXIMUM_DEPTH || characterCount > MAXIMUM_CHARACTERS || valueCount > MAXIMUM_VALUES) {
            return false;
        }
    }

    return true;
}

function isSimpleValue(value: unknown) {
    return value === null || value instanceof Date || ['boolean', 'number', 'undefined'].includes(typeof value);
}

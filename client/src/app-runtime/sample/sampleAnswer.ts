import {formatDateTime, formatDay, toDay} from './dateValues';
import {createRandom, pickInteger} from './randomNumbers';
import {createSampleText} from './sampleTexts';
import {createSampleCell, findSampleRange} from './sampleValues';

interface AnswerOptionsI {
    now: number;
    seed: string;
}

interface PlaceI {
    depth: number;
    index: number;
    name: string;
    references: string[];
}

type SchemaType = Record<string, unknown>;

const ARRAY_LENGTH = 3;
const MAXIMUM_ARRAY_LENGTH = 20;
const MAXIMUM_DEPTH = 8;
const MAXIMUM_SCHEMA_LENGTH = 1_048_576;
const MAXIMUM_TEXT_LENGTH = 1000;
const MAXIMUM_VALUES = 500;
const SAMPLE_UUID_START = '00000000-0000-4000-8000-';

export function createSampleAnswer(outputSchema: string | null | undefined, {now, seed}: AnswerOptionsI): unknown {
    const rootSchema = parseSchema(outputSchema);

    if (!rootSchema) {
        return null;
    }

    let remainingValues = MAXIMUM_VALUES;

    const createValue = (givenSchema: unknown, place: PlaceI): unknown => {
        if (!isSchema(givenSchema) || place.depth > MAXIMUM_DEPTH || remainingValues <= 0) {
            return undefined;
        }

        remainingValues--;

        const reference = readField(givenSchema, '$ref');

        if (typeof reference === 'string') {
            return place.references.includes(reference)
                ? undefined
                : createValue(findReferencedSchema(rootSchema, reference), {
                      ...place,
                      references: [...place.references, reference],
                  });
        }

        const choices = findChoices(givenSchema);

        if (choices) {
            for (const choice of choices) {
                const value = createValue(choice, {...place, depth: place.depth + 1});

                if (value !== undefined && value !== null) {
                    return value;
                }
            }

            return undefined;
        }

        const schema = mergeSchemas(givenSchema, rootSchema);

        const givenValue = findGivenValue(schema, place.index);

        if (givenValue !== undefined) {
            return givenValue;
        }

        switch (findType(schema)) {
            case 'array':
                return createArray(schema, place);
            case 'boolean':
                return place.index % 2 === 0;
            case 'integer':
                return createNumber(schema, place, true);
            case 'null':
                return null;
            case 'number':
                return createNumber(schema, place, false);
            case 'object':
                return createObject(schema, place);
            case 'string':
                return createText(schema, place);
            default:
                return undefined;
        }
    };

    const createArray = (schema: SchemaType, place: PlaceI) => {
        const length = Math.min(
            Math.max(readNumber(schema, 'minItems') ?? 0, Math.min(ARRAY_LENGTH, readNumber(schema, 'maxItems') ?? 3)),
            MAXIMUM_ARRAY_LENGTH
        );
        const prefixItems = readField(schema, 'prefixItems');

        const values: unknown[] = [];

        for (let index = 0; index < length; index++) {
            const itemSchema = (Array.isArray(prefixItems) && prefixItems[index]) || readField(schema, 'items');

            const value = createValue(itemSchema, {...place, depth: place.depth + 1, index: place.index + index});

            if (value !== undefined) {
                values.push(value);
            }
        }

        return values;
    };

    const createNumber = (schema: SchemaType, {index, name}: PlaceI, isInteger: boolean) => {
        const range = findSampleRange(name.toLowerCase());

        const exclusiveMaximum = readNumber(schema, 'exclusiveMaximum');
        const exclusiveMinimum = readNumber(schema, 'exclusiveMinimum');
        const step = Math.abs(readNumber(schema, 'multipleOf') || (isInteger ? 1 : 0.01));

        let minimum = readNumber(schema, 'minimum') ?? exclusiveMinimum;
        let maximum = readNumber(schema, 'maximum') ?? exclusiveMaximum;

        minimum ??= maximum === undefined ? range.minimum : Math.min(range.minimum, maximum - 100);
        maximum ??= Math.max(range.maximum, minimum + 100);

        let firstStep = Math.ceil(minimum / step);
        let lastStep = Math.floor(maximum / step);

        if (exclusiveMinimum !== undefined && firstStep * step <= exclusiveMinimum) {
            firstStep++;
        }

        if (exclusiveMaximum !== undefined && lastStep * step >= exclusiveMaximum) {
            lastStep--;
        }

        if (!Number.isSafeInteger(firstStep) || !Number.isSafeInteger(lastStep) || lastStep < firstStep) {
            return isInteger ? Math.ceil(minimum) : minimum;
        }

        const pickedStep = pickInteger(createRandom(seed, name, index), firstStep, lastStep);

        return Number((pickedStep * step).toPrecision(15));
    };

    const createObject = (schema: SchemaType, {depth, index, references}: PlaceI) => {
        const properties = readField(schema, 'properties');

        const required = readField(schema, 'required');

        const requiredNames = new Set<unknown>(Array.isArray(required) ? required : []);

        const entries = isSchema(properties) ? Object.entries(properties) : [];

        entries.sort(([firstName], [secondName]) => {
            return Number(requiredNames.has(secondName)) - Number(requiredNames.has(firstName));
        });

        const values: [string, unknown][] = [];

        for (const [name, propertySchema] of entries) {
            if (remainingValues <= 0) {
                break;
            }

            const value = createValue(propertySchema, {depth: depth + 1, index, name, references});

            if (value !== undefined) {
                values.push([name, value]);
            } else if (requiredNames.has(name)) {
                values.push([name, null]);
            }
        }

        return Object.fromEntries(values);
    };

    const createText = (schema: SchemaType, place: PlaceI) => {
        const text = createFormattedText(readField(schema, 'format'), place);

        if (text !== undefined) {
            return text;
        }

        const {index, name} = place;

        const maximumLength = Math.max(readNumber(schema, 'maxLength') ?? MAXIMUM_TEXT_LENGTH, 0);
        const minimumLength = Math.min(readNumber(schema, 'minLength') ?? 0, maximumLength, MAXIMUM_TEXT_LENGTH);

        return createSampleText({index, name: name || 'text', seed, topic: ''})
            .padEnd(minimumLength, '.')
            .slice(0, maximumLength);
    };

    const createFormattedText = (format: unknown, {index, name}: PlaceI) => {
        const time = createSampleCell({index, name, now, seed, topic: '', type: 'DATE_TIME'}) as number;

        switch (format) {
            case 'date':
                return formatDay(toDay(time));
            case 'date-time':
                return formatDateTime(time);
            case 'email':
            case 'idn-email':
                return createSampleText({index, name: 'email', seed, topic: ''});
            case 'hostname':
                return 'example.com';
            case 'ipv4':
                return `192.0.2.${(index % 250) + 1}`;
            case 'ipv6':
                return `2001:db8::${(index % 250) + 1}`;
            case 'time':
                return formatDateTime(time).split('T')[1];
            case 'uri':
            case 'uri-reference':
            case 'url':
                return createSampleText({index, name: 'url', seed, topic: ''});
            case 'uuid':
                return `${SAMPLE_UUID_START}${String(index + 1).padStart(12, '0')}`;
            default:
                return undefined;
        }
    };

    return createValue(rootSchema, {depth: 0, index: 0, name: '', references: []}) ?? null;
}

function findChoices(schema: SchemaType) {
    return [readField(schema, 'oneOf'), readField(schema, 'anyOf')].find(
        (choices): choices is unknown[] => Array.isArray(choices) && choices.length > 0 && !hasOwnShape(schema)
    );
}

function findGivenValue(schema: SchemaType, index: number): unknown {
    if (Object.hasOwn(schema, 'const')) {
        return schema.const;
    }

    const choices = readField(schema, 'enum');

    if (Array.isArray(choices) && choices.length > 0) {
        return choices[index % choices.length];
    }

    const examples = readField(schema, 'examples');

    const givenValues = [
        ...(Array.isArray(examples) && examples.length > 0 ? [examples[index % examples.length]] : []),
        readField(schema, 'example'),
        readField(schema, 'default'),
    ];

    return givenValues.find((value) => value !== undefined && value !== null && fitsType(value, findType(schema)));
}

function findReferencedSchema(rootSchema: SchemaType, reference: string) {
    if (reference === '#') {
        return rootSchema;
    }

    if (!reference.startsWith('#/')) {
        return undefined;
    }

    let referencedSchema: unknown = rootSchema;

    for (const part of reference.slice(2).split('/')) {
        const name = part.replaceAll('~1', '/').replaceAll('~0', '~');

        referencedSchema = isSchema(referencedSchema) ? readField(referencedSchema, name) : undefined;
    }

    return referencedSchema;
}

function findType(schema: SchemaType): string | undefined {
    const type = readField(schema, 'type');

    const types: unknown[] = Array.isArray(type) ? type : [type];

    const foundType = types.find((name) => typeof name === 'string' && name !== 'null') ?? types[0];

    if (typeof foundType === 'string') {
        return foundType.toLowerCase();
    }

    if (isSchema(readField(schema, 'properties'))) {
        return 'object';
    }

    if (isSchema(readField(schema, 'items'))) {
        return 'array';
    }

    return typeof readField(schema, 'format') === 'string' ? 'string' : undefined;
}

function fitsType(value: unknown, type: string | undefined) {
    switch (type) {
        case 'array':
            return Array.isArray(value);
        case 'integer':
            return Number.isInteger(value);
        case 'object':
            return isSchema(value);
        default:
            return type === undefined || typeof value === type;
    }
}

function hasOwnShape(schema: SchemaType) {
    return isSchema(readField(schema, 'properties'));
}

function isSchema(value: unknown): value is SchemaType {
    return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function mergeSchemas(schema: SchemaType, rootSchema: SchemaType): SchemaType {
    const parts = readField(schema, 'allOf');

    if (!Array.isArray(parts)) {
        return schema;
    }

    const properties: [string, unknown][] = [];
    const required: unknown[] = [];

    let mergedSchema: SchemaType = {};

    for (const part of [...parts, schema]) {
        const reference = isSchema(part) ? readField(part, '$ref') : undefined;

        const partSchema = typeof reference === 'string' ? findReferencedSchema(rootSchema, reference) : part;

        if (isSchema(partSchema)) {
            const partProperties = readField(partSchema, 'properties');
            const partRequired = readField(partSchema, 'required');

            properties.push(...Object.entries(isSchema(partProperties) ? partProperties : {}));
            required.push(...(Array.isArray(partRequired) ? partRequired : []));

            mergedSchema = {...mergedSchema, ...partSchema};
        }
    }

    return {
        ...mergedSchema,
        ...(properties.length > 0 && {properties: Object.fromEntries(properties)}),
        required,
    };
}

function parseSchema(text: string | null | undefined) {
    if (!text || text.length > MAXIMUM_SCHEMA_LENGTH) {
        return undefined;
    }

    try {
        const schema: unknown = JSON.parse(text);

        return isSchema(schema) ? schema : undefined;
    } catch {
        return undefined;
    }
}

function readField(schema: SchemaType, name: string) {
    return Object.hasOwn(schema, name) ? schema[name] : undefined;
}

function readNumber(schema: SchemaType, name: string) {
    const value = readField(schema, name);

    return typeof value === 'number' ? value : undefined;
}

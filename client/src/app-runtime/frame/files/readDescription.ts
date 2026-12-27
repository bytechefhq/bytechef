import {isName} from '../../shared/callChecks';
import {toIdentifier, toIdentifiers} from '../allowlist';
import {isRecord} from '../attributes';

import type {FileFieldDescriptionI} from '../../worker/protocol';

type DescriptionChecksType<DescriptionType> = Record<keyof DescriptionType, (value: unknown) => boolean>;

const MAXIMUM_CHARACTERS = 5000;

const isBoolean = (value: unknown) => typeof value === 'boolean';
const isCounter = (value: unknown) => Number.isSafeInteger(value) && (value as number) >= 0;

const FILE_FIELD_CHECKS: DescriptionChecksType<FileFieldDescriptionI> = {
    attempt: isCounter,
    canceled: isCounter,
    column: isName,
    descriptionIds: (value) => typeof toIdentifiers(value) === 'string',
    hasValue: isBoolean,
    isDisabled: isBoolean,
    isPictures: isBoolean,
    labelId: (value) => typeof value === 'string' && typeof toIdentifier(value) === 'string',
    labelText: (value) => typeof value === 'string',
    required: isBoolean,
    tableKey: isName,
};

export const readFileFieldDescription = (text: unknown) => readDescription(text, FILE_FIELD_CHECKS);

function readDescription<DescriptionType>(
    text: unknown,
    checks: DescriptionChecksType<DescriptionType>
): DescriptionType | undefined {
    if (typeof text !== 'string' || text.length > MAXIMUM_CHARACTERS) {
        return undefined;
    }

    const description = parse(text);

    if (!isRecord(description)) {
        return undefined;
    }

    const names = Object.keys(checks) as (keyof DescriptionType & string)[];

    return Object.keys(description).length === names.length &&
        names.every((name) => Object.hasOwn(description, name) && checks[name](description[name]))
        ? (description as DescriptionType)
        : undefined;
}

function parse(text: string): unknown {
    try {
        return JSON.parse(text);
    } catch {
        return undefined;
    }
}

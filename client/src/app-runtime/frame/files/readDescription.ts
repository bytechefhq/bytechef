import {isName, isRowId} from '../../shared/callChecks';
import {toIdentifier, toIdentifiers} from '../allowlist';
import {isRecord} from '../attributes';

import type {
    FileFieldDescriptionI,
    PictureDescriptionI,
    PictureSizeType,
    SavedFileDescriptionI,
} from '../../worker/protocol';
import type {IconDescriptionI} from './createPicture';

type DescriptionChecksType<DescriptionType> = Record<keyof DescriptionType, (value: unknown) => boolean>;

const MAXIMUM_CHARACTERS = 5000;
const PICTURE_SIZES = ['large', 'medium', 'small'];

const isBoolean = (value: unknown) => typeof value === 'boolean';
const isCounter = (value: unknown) => Number.isSafeInteger(value) && (value as number) >= 0;
const isPictureSize = (value: unknown): value is PictureSizeType =>
    typeof value === 'string' && PICTURE_SIZES.includes(value);

const FILE_FIELD_CHECKS: DescriptionChecksType<FileFieldDescriptionI> = {
    attempt: isCounter,
    canceled: isCounter,
    column: isName,
    descriptionIds: (value) => typeof toIdentifiers(value) === 'string',
    hasValue: isBoolean,
    isDisabled: isBoolean,
    isInvalid: isBoolean,
    isPictures: isBoolean,
    labelId: (value) => typeof value === 'string' && typeof toIdentifier(value) === 'string',
    labelText: (value) => typeof value === 'string',
    required: isBoolean,
    tableKey: isName,
};

const PICTURE_CHECKS: DescriptionChecksType<PictureDescriptionI> = {
    alt: (value) => typeof value === 'string',
    column: isName,
    fileId: (value) => value === null || isRowId(value),
    rowId: isRowId,
    size: isPictureSize,
    tableKey: isName,
};

const SAVED_FILE_CHECKS: DescriptionChecksType<SavedFileDescriptionI> = {
    column: isName,
    rowId: isRowId,
    tableKey: isName,
};

export const readFileFieldDescription = (text: unknown) => readDescription(text, FILE_FIELD_CHECKS);

export const readIconDescription = (size: unknown): IconDescriptionI | undefined =>
    isPictureSize(size) ? {size} : undefined;

export const readPictureDescription = (text: unknown) => readDescription(text, PICTURE_CHECKS);

export const readSavedFileDescription = (text: unknown) => readDescription(text, SAVED_FILE_CHECKS);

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

import {PropertyAllType} from '@/shared/types';

const RESPONDENTS = 'respondents';

const ENTRY_PROPERTY_NAMES = ['id', 'name', 'place'];

const EMPTY_EXPRESSION_REGEX = /^=?\s*$/;

export function isEmptyExpressionValue(value: unknown): boolean {
    return value === undefined || value === null || (typeof value === 'string' && EMPTY_EXPRESSION_REGEX.test(value));
}

export function isRespondentsProperty(property: PropertyAllType): boolean {
    const {items, name, type} = property;

    if (name !== RESPONDENTS || type !== 'ARRAY' || items?.length !== 1 || items[0].type !== 'OBJECT') {
        return false;
    }

    const entryProperties: Array<PropertyAllType> = (items[0] as PropertyAllType).properties ?? [];

    const entryPropertyNames = entryProperties
        .map((entryProperty) => entryProperty.name ?? '')
        .sort((firstName, secondName) => firstName.localeCompare(secondName));

    return (
        entryPropertyNames.join() === ENTRY_PROPERTY_NAMES.join() &&
        !!entryProperties
            .find((entryProperty) => entryProperty.name === 'place')
            ?.options?.some((option) => option.value === 'BYTECHEF')
    );
}

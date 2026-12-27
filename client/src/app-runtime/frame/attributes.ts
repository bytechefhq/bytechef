import {ATTRS, CHOICE_TYPES, CLASS_TALLIES, FIELD_TAGS, toText} from './allowlist';
import {cutText} from './reports';
import {toStyleDeclaration} from './styles';

import type {TallyType} from './budgets';

interface TranslationOptionsI {
    refuse: (message: string) => void;
    takeTally: (tally: TallyType, amount: number) => boolean;
}

const CHARACTERS_PER_WORK = 10;
const MAXIMUM_CLASS_LENGTH = 1000;
const MAXIMUM_NAMES = 60;
const MAXIMUM_QUOTE_LENGTH = 50;

const LIST_NAMES = ['defaultValue', 'value'];
const FIELD_NAMES = ['checked', 'defaultChecked', 'defaultValue'];
const VALUE_ATTRIBUTE_TAGS = ['button', 'option', 'progress'];

export const isRecord = (value: unknown): value is Record<string, unknown> =>
    Object.prototype.toString.call(value) === '[object Object]';

export const quoteName = (name: string) => `'${cutText(name, MAXIMUM_QUOTE_LENGTH)}'`;

export function hasValueAttribute(tag: string, type: unknown) {
    return VALUE_ATTRIBUTE_TAGS.includes(tag) || (tag === 'input' && CHOICE_TYPES.some((choice) => choice === type));
}

export function createAttributeCheck(work: (amount: number) => boolean) {
    const knownNames = new Map<object, string[]>();

    const readNames = (values: Record<string, unknown>) => {
        let names = knownNames.get(values);

        if (!names) {
            names = Object.keys(values);

            knownNames.set(values, names.slice(0, MAXIMUM_NAMES + 1));

            if (!work(names.length)) {
                return undefined;
            }
        }

        if (names.length > MAXIMUM_NAMES) {
            throw new Error(`An element can have at most ${MAXIMUM_NAMES} attributes and ${MAXIMUM_NAMES} styles.`);
        }

        return names;
    };

    return (values: unknown): values is Record<string, unknown> => {
        if (!isRecord(values)) {
            throw new Error('The attributes are not valid.');
        }

        const names = readNames(values);
        const styleNames = names && isRecord(values.style) ? readNames(values.style) : [];

        const lists = LIST_NAMES.map((name) => values[name]).filter(Array.isArray);

        return (
            names !== undefined &&
            styleNames !== undefined &&
            work(lists.reduce((sum, list) => sum + list.length, 0)) &&
            work(
                measureRecord(values, names) +
                    (isRecord(values.style) ? measureRecord(values.style, styleNames) : 0) +
                    lists.reduce((sum, list) => sum + measureTexts(list), 0)
            )
        );
    };
}

export function getDefaultAttributes(tag: string) {
    const attributes = new Map<string, string>();

    if (tag === 'a') {
        attributes.set('role', 'button');
    } else if (tag === 'input' || tag === 'textarea') {
        attributes.set('autocomplete', 'off');
    }

    return attributes;
}

export function translateAttributes(
    tag: string,
    values: Record<string, unknown>,
    {refuse, takeTally}: TranslationOptionsI
) {
    const attributes = getDefaultAttributes(tag);

    for (const name of Object.keys(values)) {
        const value = values[name];

        if (isWithoutEffect(name, value)) {
            continue;
        }

        const rule = name === 'value' && hasValueAttribute(tag, values.type) ? {name, toText} : ATTRS.get(name);

        const text = rule && (!rule.tags || rule.tags.has(tag)) ? rule.toText(value, tag) : undefined;

        if (rule && typeof text === 'string') {
            attributes.set(rule.name, text);
        } else if (text === undefined && !isLeftToRenderer(tag, name)) {
            refuse(`The attribute ${quoteName(name)} or its value is not available in an app.`);
        }
    }

    const takeLimited = (tally: TallyType, amount: number) => {
        const isTaken = takeTally(tally, amount);

        if (!isTaken) {
            refuse(`The app has too many elements of one kind (${tally}).`);
        }

        return isTaken;
    };

    const cellCount = Number(attributes.get('colspan') || 1) * Number(attributes.get('rowspan') || 1);

    if (cellCount > 1 && !takeLimited('mergedCells', cellCount)) {
        attributes.delete('colspan');
        attributes.delete('rowspan');
    }

    const className = readClassNames(values.className).filter((name) => {
        const tally = CLASS_TALLIES.get(name);

        return tally === undefined || takeLimited(tally, 1);
    });

    if (className.length > 0) {
        attributes.set('class', className.join(' '));
    }

    return {attributes, declarations: translateStyle(values.style, refuse, takeLimited)};
}

export function isWithoutEffect(name: string, value: unknown) {
    return (
        value === null ||
        value === undefined ||
        (value === false && !name.startsWith('aria-')) ||
        name === 'className' ||
        name === 'style' ||
        name.startsWith('data-')
    );
}

function isLeftToRenderer(tag: string, name: string) {
    if (name === 'linkAddress' || name === 'savedFile') {
        return tag === (name === 'linkAddress' ? 'a' : 'button');
    }

    return FIELD_TAGS.includes(tag) && [...FIELD_NAMES, 'value'].includes(name);
}

function measureRecord(values: Record<string, unknown>, names: string[]) {
    return measureTexts(names) + measureTexts(names.map((name) => values[name]));
}

function measureTexts(texts: unknown[]) {
    return texts.reduce(
        (sum: number, text) => sum + 1 + (typeof text === 'string' ? text.length / CHARACTERS_PER_WORK : 0),
        0
    );
}

function readClassNames(value: unknown) {
    if (typeof value !== 'string') {
        return [];
    }

    const names = new Set(value.slice(0, MAXIMUM_CLASS_LENGTH).split(/\s+/));

    return [...names].filter((name) => CLASS_TALLIES.has(name));
}

function translateStyle(
    style: unknown,
    refuse: TranslationOptionsI['refuse'],
    takeLimited: TranslationOptionsI['takeTally']
) {
    const declarations: [property: string, text: string][] = [];

    if (style === null || style === undefined) {
        return declarations;
    }

    if (!isRecord(style)) {
        refuse('The style is not an object.');

        return declarations;
    }

    for (const name of Object.keys(style)) {
        const value = style[name];

        if (value === null || value === '') {
            continue;
        }

        const declaration = toStyleDeclaration(name, value);

        if (!declaration) {
            refuse(`The style ${quoteName(name)} or its value is not available in an app.`);
        } else if (declaration.tally === undefined || takeLimited(declaration.tally, declaration.amount ?? 1)) {
            declarations.push([declaration.property, declaration.text]);
        }
    }

    return declarations;
}

import {DAY_LENGTH, toDay} from './dateValues';
import {createRandom, pickInteger} from './randomNumbers';
import {createSampleText} from './sampleTexts';

import type {RandomType} from './randomNumbers';
import type {SampleCellType, SampleColumnTypeType} from './sampleTypes';

interface ValueRequestI {
    index: number;
    name: string;
    now: number;
    seed: string;
    topic: string;
    type: SampleColumnTypeType;
}

interface RangeRuleI {
    maximum: number;
    minimum: number;
    pattern: RegExp;
}

const BIRTH_PATTERN = /birth|dob/;
const COMING_PATTERN = /due|deadline|end|expir|until|next|plan|schedule|deliver|arrival|departure|start|event|meeting/;
const DATE_TEXT_PATTERN = /(?<!candi|up)date|(created|updated|changed)_?(at|on)?$/;
const DEFAULT_RANGE: RangeRuleI = {maximum: 100, minimum: 1, pattern: /^/};
const LAST_DAYS = 120;
const ORDER_PATTERN = /position|rank|sort|sequence/;
const PERSON_PATTERN = /by$|by_?id$|user|owner|author|creator|person/;
const PERSON_TYPES: SampleColumnTypeType[] = ['NUMBER', 'STRING'];
const ROWS_PER_TABLE = 12;

const RANGE_RULES: RangeRuleI[] = [
    {maximum: 100, minimum: 0, pattern: /percent|progress|discount|share/},
    {maximum: 5, minimum: 1, pattern: /rating|score|stars/},
    {maximum: 65, minimum: 20, pattern: /^age$|_age$/},
    {maximum: 90, minimum: -90, pattern: /^lat|latitude/},
    {maximum: 180, minimum: -180, pattern: /^lng|^lon|longitude/},
    {maximum: 2026, minimum: 2018, pattern: /year/},
    {maximum: 2500, minimum: 5, pattern: /price|amount|cost|total|revenue|salary|budget|value|balance|fee|payment/},
    {maximum: 50, minimum: 1, pattern: /quantity|count|stock|pieces|units|number/},
    {maximum: 40, minimum: 1, pattern: /hours|days|duration|minutes/},
];

export function createSampleCell(request: ValueRequestI): SampleCellType {
    const {index, now, seed, type} = request;

    const name = request.name.toLowerCase();

    const random = createRandom(seed, name, type, index);

    switch (type) {
        case 'BOOLEAN':
            return index < 2 ? index === 1 : random() < 0.5;
        case 'DATE':
            return createDay(name, index, now, random);
        case 'DATE_TIME':
            return createDay(name, index, now, random) * DAY_LENGTH + pickInteger(random, 7 * 12, 17 * 12) * 300_000;
        case 'INTEGER':
            return ORDER_PATTERN.test(name) ? BigInt(index + 1) : BigInt(createInteger(name, random));
        case 'NUMBER': {
            const {maximum, minimum} = findSampleRange(name);

            return {digits: BigInt(pickInteger(random, minimum * 100, maximum * 100)), scale: 2};
        }
        case 'STRING':
            return DATE_TEXT_PATTERN.test(name)
                ? new Date(createDay(name, index, now, random) * DAY_LENGTH).toISOString().slice(0, 10)
                : createSampleText({index, name: request.name, seed, topic: request.topic});
        default:
            return null;
    }
}

export function findSampleRange(name: string) {
    return RANGE_RULES.find(({pattern}) => pattern.test(name)) || DEFAULT_RANGE;
}

export function isCallerColumn(name: string, type: SampleColumnTypeType) {
    return PERSON_TYPES.includes(type) && PERSON_PATTERN.test(name.toLowerCase());
}

function createDay(name: string, index: number, now: number, random: RandomType) {
    const today = toDay(now);

    if (BIRTH_PATTERN.test(name)) {
        return today - pickInteger(random, 20 * 365, 65 * 365);
    }

    if (COMING_PATTERN.test(name)) {
        return today + pickInteger(random, -10, 45);
    }

    const daysPerRow = LAST_DAYS / ROWS_PER_TABLE;

    return today - 1 - Math.max(ROWS_PER_TABLE - 1 - index, 0) * daysPerRow - pickInteger(random, 0, daysPerRow - 1);
}

function createInteger(name: string, random: RandomType) {
    const {maximum, minimum} = findSampleRange(name);

    return pickInteger(random, minimum, maximum);
}

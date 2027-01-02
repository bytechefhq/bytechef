import {describe, expect, it} from 'vitest';

import {createSampleAnswer} from '../sampleAnswer';

const OPTIONS = {now: Date.parse('2027-01-02T10:00:00Z'), seed: '7 report'};

function answer(schema: unknown) {
    return createSampleAnswer(JSON.stringify(schema), OPTIONS);
}

describe('createSampleAnswer', () => {
    it.each([null, undefined, '', 'no json', '[]', '"text"', '{}'])('is empty for the schema %s', (schema) => {
        expect(createSampleAnswer(schema, OPTIONS)).toBeNull();
    });

    it('fills nested objects, arrays, choices and formats', () => {
        const schema = {
            properties: {
                city: {type: 'string'},
                email: {format: 'email', type: 'string'},
                items: {
                    items: {
                        properties: {
                            day: {format: 'date', type: 'string'},
                            price: {type: 'number'},
                            time: {format: 'date-time', type: 'string'},
                        },
                        type: 'object',
                    },
                    type: 'array',
                },
                key: {format: 'uuid', type: 'string'},
                kind: {enum: ['first', 'second'], type: 'string'},
                maybe: {type: ['null', 'boolean']},
                nothing: {type: 'null'},
                unit: {const: 'EUR'},
            },
            type: 'object',
        };

        const item = {
            day: expect.stringMatching(/^\d{4}-\d\d-\d\d$/),
            price: expect.any(Number),
            time: expect.stringMatching(/^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\dZ$/),
        };

        expect(answer(schema)).toEqual({
            city: expect.stringMatching(/./),
            email: expect.stringContaining('@example.com'),
            items: [item, item, item],
            key: expect.stringMatching(/^[\da-f]{8}-[\da-f]{4}-4[\da-f]{3}-8[\da-f]{3}-[\da-f]{12}$/),
            kind: 'first',
            maybe: true,
            nothing: null,
            unit: 'EUR',
        });
        expect(answer(schema)).toEqual(answer(schema));
    });

    it('keeps to the limits of numbers, texts and arrays', () => {
        const {code, count, list, share, step} = answer({
            properties: {
                code: {maxLength: 4, minLength: 4, type: 'string'},
                count: {maximum: 1005, minimum: 1000, type: 'integer'},
                list: {items: {type: 'integer'}, minItems: 5, type: 'array'},
                share: {exclusiveMinimum: 0, maximum: 1, type: 'number'},
                step: {maximum: 30, minimum: 11, multipleOf: 10, type: 'integer'},
            },
            type: 'object',
        }) as {code: string; count: number; list: number[]; share: number; step: number};

        expect(code).toHaveLength(4);
        expect(count).toBeGreaterThanOrEqual(1000);
        expect(count).toBeLessThanOrEqual(1005);
        expect(list).toHaveLength(5);
        expect(share).toBeGreaterThan(0);
        expect(share).toBeLessThanOrEqual(1);
        expect([20, 30]).toContain(step);
    });

    it('follows references and ends one that leads back to itself', () => {
        const schema = {
            $defs: {
                node: {
                    properties: {
                        children: {items: {$ref: '#/$defs/node'}, type: 'array'},
                        name: {const: 'node'},
                        parent: {$ref: '#/$defs/node'},
                    },
                    type: 'object',
                },
            },
            $ref: '#/$defs/node',
        };

        expect(answer(schema)).toEqual({children: [], name: 'node'});
        expect(answer({$ref: '#'})).toBeNull();
        expect(answer({$ref: 'https://example.com/schema.json'})).toBeNull();
    });

    it('takes the first choice that gives a value and merges all parts', () => {
        expect(answer({anyOf: [{type: 'null'}, {const: 3}]})).toBe(3);
        expect(
            answer({
                allOf: [{properties: {first: {const: 1}}, type: 'object'}, {properties: {second: {const: 2}}}],
                properties: {third: {const: 3}},
            })
        ).toEqual({first: 1, second: 2, third: 3});
    });

    it('stays small for a huge schema', () => {
        let schema: unknown = {type: 'string'};

        for (let depth = 0; depth < 200; depth++) {
            schema = {items: schema, maxItems: 1_000_000, minItems: 1_000_000, type: 'array'};
        }

        const properties = Object.fromEntries(
            Array.from({length: 5000}, (_, index) => [`field${index}`, {type: 'string'}])
        );

        expect(JSON.stringify(answer(schema)).length).toBeLessThan(100_000);
        expect(Object.keys(answer({properties, type: 'object'}) as object).length).toBeLessThan(501);
    });

    it('takes property names that objects already have', () => {
        const result = createSampleAnswer(
            '{"type":"object","properties":{"__proto__":{"const":1},"constructor":{"const":2}}}',
            OPTIONS
        ) as object;

        expect(Object.keys(result)).toEqual(['__proto__', 'constructor']);
        expect(Object.getPrototypeOf(result)).toBe(Object.prototype);
    });
});

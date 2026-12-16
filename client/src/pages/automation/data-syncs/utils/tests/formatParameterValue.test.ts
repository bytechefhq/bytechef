import formatParameterValue from '@/pages/automation/data-syncs/utils/formatParameterValue';
import {describe, expect, it} from 'vitest';

describe('formatParameterValue', () => {
    it('returns nothing for an empty value', () => {
        expect([null, undefined, '', [], {}].map((value) => formatParameterValue({}, value))).toEqual([
            '',
            '',
            '',
            '',
            '',
        ]);
    });

    it('never reveals a password', () => {
        expect(formatParameterValue({controlType: 'PASSWORD'}, 'hunter2')).not.toContain('hunter2');
    });

    it('shows the label of a selected option', () => {
        const options = [{label: 'Insert only', value: 'INSERT'}];

        expect(formatParameterValue({options} as never, 'INSERT')).toBe('Insert only');
        expect(formatParameterValue({options} as never, 'OTHER')).toBe('OTHER');
    });

    it('keeps false and zero', () => {
        expect(formatParameterValue({}, false)).toBe('No');
        expect(formatParameterValue({}, 0)).toBe('0');
    });

    it('joins lists, with the option labels', () => {
        expect(formatParameterValue({}, ['id', 'email'])).toBe('id, email');
        expect(formatParameterValue({options: [{label: 'Email', value: 'email'}]} as never, ['id', 'email'])).toBe(
            'id, Email'
        );
    });

    it('writes objects as text', () => {
        expect(
            formatParameterValue({}, [
                {name: 'mail', type: 'STRING'},
                {name: 'years', type: 'INTEGER'},
            ])
        ).toBe('mail (STRING), years (INTEGER)');
        expect(formatParameterValue({}, {limit: 5, strict: true})).toBe('limit: 5, strict: Yes');
    });

    it('never reveals a password nested in a list or an object', () => {
        const itemProperty = {properties: [{controlType: 'PASSWORD', name: 'secret'}]};

        expect(formatParameterValue({items: [itemProperty]} as never, [{secret: 'hunter2'}])).not.toContain('hunter2');
        expect(formatParameterValue(itemProperty as never, {secret: 'hunter2'})).not.toContain('hunter2');
    });
});

import {getCronExpressionError} from '@/pages/automation/agents/utils/cronExpression';
import {describe, expect, it} from 'vitest';

describe('getCronExpressionError', () => {
    it.each([
        '* * * * ?',
        '  0   9 * * ?  ',
        '0/5 * * * ?',
        '*/15 8-17 ? * MON-FRI',
        '0 22-2 ? * mon,wed,fri',
        '0 9 ? * 2-6',
        '0,30 9 1,15 JAN-MAR ?',
        '0 9 L * ?',
        '0 9 L-3 * ?',
        '0 9 LW * ?',
        '0 9 15W * ?',
        '0 9 ? * L',
        '0 9 ? * 6L',
        '0 9 ? * FRI#2',
        '0 9 ? * MON-FRI 2099',
    ])('accepts %s', (expression) => {
        expect(getCronExpressionError(expression)).toBeUndefined();
    });

    it.each([
        ['* * * * *', '"* * * * ?"'],
        ['0 9 * * MON-FRI', '"0 9 ? * MON-FRI"'],
        ['0 9 1 * *', '"0 9 1 * ?"'],
    ])('refuses %s without a ? and suggests %s', (expression, suggestion) => {
        expect(getCronExpressionError(expression)).toBe(
            `One of the two day fields (third and fifth) must be ?, for example ${suggestion}.`
        );
    });

    it('does not suggest the same day numbers, because they count from Sunday', () => {
        expect(getCronExpressionError('0 8 * * 1-5')).toBe(
            'One of the two day fields (third and fifth) must be ?, for example "0 9 ? * MON-FRI".'
        );
    });

    it('refuses ? in both day fields', () => {
        expect(getCronExpressionError('0 9 ? * ?')).toBe(
            'Only one of the two day fields can be ?, for example "0 9 * * ?".'
        );
    });

    it.each(['', '0 9 * *', 'every day', '0 0 9 * * ?', '0 0 9 * * ? 2099'])(
        'asks for five fields in "%s"',
        (expression) => {
            expect(getCronExpressionError(expression)).toContain('Enter five fields');
        }
    );

    it.each([
        ['61 9 * * ?', '"61" is not a valid minute. Use 0 to 59.'],
        ['0 24 * * ?', '"24" is not a valid hour. Use 0 to 23.'],
        ['0 9 32 * ?', '"32" is not a valid day of the month. Use 1 to 31.'],
        ['0 9 * 13 ?', '"13" is not a valid month. Use 1 to 12 or names such as JAN.'],
        ['0 9 ? * 0', '"0" is not a valid day of the week. Use 1 (Sunday) to 7 (Saturday) or names such as MON-FRI.'],
        ['*/60 * * * ?', '"*/60" is not a valid minute. Use 0 to 59.'],
        ['0,x 9 * * ?', '"X" is not a valid minute. Use 0 to 59.'],
        ['? 9 * * ?', '"?" is not a valid minute. Use 0 to 59.'],
    ])('names the wrong field in %s', (expression, error) => {
        expect(getCronExpressionError(expression)).toBe(error);
    });

    it.each(['0 9 ? * 2,6L', '0 9 ? * MON#6', '0 9 ? * MON/2', '0 9 1-2-3 * ?', '0/ 9 * * ?', '0, 9 * * ?'])(
        'refuses %s',
        (expression) => {
            expect(getCronExpressionError(expression)).toBeDefined();
        }
    );
});

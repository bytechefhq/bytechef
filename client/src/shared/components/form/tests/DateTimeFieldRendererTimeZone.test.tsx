import {FieldType} from '@/shared/constants';
import {render, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {DateTimeFieldRenderer} from '../DateTimeFieldRenderer';
import {createMockForm} from './testUtils';

const renderField = (fieldType: number, value?: string) => {
    const {form, formRef, wrapper} = createMockForm({dueDate: value});

    render(<DateTimeFieldRenderer form={form} formInput={{fieldName: 'dueDate', fieldType}} name="dueDate" />, {
        wrapper,
    });

    return formRef;
};

beforeEach(() => {
    windowResizeObserver();
    vi.useFakeTimers({now: new Date('2026-12-15T12:00:00Z'), toFake: ['Date']});
});

afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllEnvs();
});

describe.each([
    {instantOfLocalMidnight: '2026-12-24T23:00:00.000Z', timeZone: 'Europe/Zagreb'},
    {instantOfLocalMidnight: '2026-12-25T08:00:00.000Z', timeZone: 'America/Los_Angeles'},
])('DateTimeFieldRenderer in $timeZone', ({instantOfLocalMidnight, timeZone}) => {
    beforeEach(() => {
        vi.stubEnv('TZ', timeZone);
    });

    it('should store the picked calendar day of a date field', async () => {
        const formRef = renderField(FieldType.DATE_PICKER);

        await userEvent.click(screen.getByRole('button', {name: 'Pick a date'}));
        await userEvent.click(screen.getByLabelText('Friday, December 25th, 2026'));

        expect(formRef.current?.getValues('dueDate')).toBe('2026-12-25');
        expect(screen.getByText('December 25th, 2026')).toBeInTheDocument();
    });

    it('should show a date-only value of a date field on the same day', () => {
        renderField(FieldType.DATE_PICKER, '2026-12-25');

        expect(screen.getByText('December 25th, 2026')).toBeInTheDocument();
    });

    it('should show an already stored date-time value of a date field on the local day', () => {
        renderField(FieldType.DATE_PICKER, instantOfLocalMidnight);

        expect(screen.getByText('December 25th, 2026')).toBeInTheDocument();
    });

    it('should show a date-only value of a date-time field at local midnight', () => {
        renderField(FieldType.DATETIME_PICKER, '2026-12-25');

        expect(screen.getByText('December 25th, 2026 00:00')).toBeInTheDocument();
    });

    it('should store the instant of a day picked in a date-time field', async () => {
        const formRef = renderField(FieldType.DATETIME_PICKER);

        await userEvent.click(screen.getByRole('button', {name: 'Pick a date and time'}));
        await userEvent.click(screen.getByLabelText('Friday, December 25th, 2026'));

        expect(formRef.current?.getValues('dueDate')).toBe(instantOfLocalMidnight);
    });
});

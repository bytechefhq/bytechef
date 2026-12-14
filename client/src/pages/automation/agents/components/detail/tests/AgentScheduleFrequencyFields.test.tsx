import {fireEvent, render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {beforeAll, describe, expect, it, vi} from 'vitest';

import AgentScheduleFrequencyFields from '../AgentScheduleFrequencyFields';

beforeAll(() => {
    Element.prototype.hasPointerCapture = vi.fn(() => false);
    Element.prototype.scrollIntoView = vi.fn();
});

describe('AgentScheduleFrequencyFields', () => {
    it('parses the interval minutes and clears an empty value', () => {
        const onChange = vi.fn();

        render(
            <AgentScheduleFrequencyFields
                cadence={{frequencyKind: 'EVERY_X_MINUTES', intervalMinutes: 5}}
                onChange={onChange}
            />
        );

        const input = screen.getByLabelText('Every');

        fireEvent.change(input, {target: {value: '15'}});

        expect(onChange).toHaveBeenLastCalledWith({frequencyKind: 'EVERY_X_MINUTES', intervalMinutes: 15});

        fireEvent.change(input, {target: {value: ''}});

        expect(onChange).toHaveBeenLastCalledWith({frequencyKind: 'EVERY_X_MINUTES', intervalMinutes: null});
    });

    it('parses the minute of hour and falls back to zero', () => {
        const onChange = vi.fn();

        render(
            <AgentScheduleFrequencyFields cadence={{frequencyKind: 'HOURLY', minuteOfHour: 10}} onChange={onChange} />
        );

        const input = screen.getByLabelText('Minute of hour');

        fireEvent.change(input, {target: {value: '30'}});

        expect(onChange).toHaveBeenLastCalledWith({frequencyKind: 'HOURLY', minuteOfHour: 30});

        fireEvent.change(input, {target: {value: ''}});

        expect(onChange).toHaveBeenLastCalledWith({frequencyKind: 'HOURLY', minuteOfHour: 0});
    });

    it('parses the selected day of week', async () => {
        const onChange = vi.fn();

        render(
            <AgentScheduleFrequencyFields
                cadence={{dayOfWeek: 1, frequencyKind: 'WEEKLY', timeOfDay: '09:00'}}
                onChange={onChange}
            />
        );

        await userEvent.click(screen.getByRole('combobox'));
        await userEvent.click(await screen.findByRole('option', {name: 'Friday'}));

        expect(onChange).toHaveBeenLastCalledWith({dayOfWeek: 5, frequencyKind: 'WEEKLY', timeOfDay: '09:00'});
    });

    it('parses the day of month and clears an empty value', () => {
        const onChange = vi.fn();

        render(
            <AgentScheduleFrequencyFields
                cadence={{dayOfMonth: 1, frequencyKind: 'MONTHLY', timeOfDay: '09:00'}}
                onChange={onChange}
            />
        );

        const input = screen.getByLabelText('Day of month');

        fireEvent.change(input, {target: {value: '28'}});

        expect(onChange).toHaveBeenLastCalledWith({dayOfMonth: 28, frequencyKind: 'MONTHLY', timeOfDay: '09:00'});

        fireEvent.change(input, {target: {value: ''}});

        expect(onChange).toHaveBeenLastCalledWith({dayOfMonth: null, frequencyKind: 'MONTHLY', timeOfDay: '09:00'});
    });
});

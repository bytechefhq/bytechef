import DataSyncTriggerStep from '@/pages/automation/data-syncs/components/wizard/DataSyncTriggerStep';
import {useDataSyncSaveStateStore} from '@/pages/automation/data-syncs/stores/useDataSyncSaveStateStore';
import {DataSyncTriggerType} from '@/shared/middleware/graphql';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {afterEach, beforeAll, describe, expect, it, vi} from 'vitest';

const {mutateMock} = vi.hoisted(() => ({mutateMock: vi.fn()}));

vi.mock('@/shared/middleware/graphql', async () => {
    const actual = await vi.importActual<typeof import('@/shared/middleware/graphql')>('@/shared/middleware/graphql');

    return {
        ...actual,
        useUpdateDataSyncTriggerMutation: () => ({
            isPending: false,
            mutate: mutateMock,
            mutateAsync: (...args: unknown[]) => Promise.resolve(mutateMock(...args)),
        }),
    };
});

beforeAll(() => {
    if (!Element.prototype.hasPointerCapture) {
        Element.prototype.hasPointerCapture = () => false;
    }

    if (!Element.prototype.setPointerCapture) {
        Element.prototype.setPointerCapture = () => {};
    }

    if (!Element.prototype.releasePointerCapture) {
        Element.prototype.releasePointerCapture = () => {};
    }
});

afterEach(() => {
    mutateMock.mockClear();

    useDataSyncSaveStateStore.getState().clearDataSyncSaveTargets();
});

const renderStep = (triggerType: DataSyncTriggerType, triggerParameters: Record<string, unknown> | null = null) =>
    render(
        <QueryClientProvider client={new QueryClient()}>
            <DataSyncTriggerStep dataSync={{id: '10', triggerParameters, triggerType} as never} />
        </QueryClientProvider>
    );

describe('DataSyncTriggerStep', () => {
    it('switches to manual immediately', async () => {
        const user = userEvent.setup();

        renderStep(DataSyncTriggerType.Schedule, {expression: '0 9 * * ?', frequencyKind: 'DAILY', timeOfDay: '09:00'});

        await user.click(screen.getByLabelText('Manual'));

        expect(mutateMock).toHaveBeenCalledWith({
            input: {id: '10', triggerParameters: null, triggerType: DataSyncTriggerType.Manual},
        });
    });

    it.each(['UTC', 'Europe/Kyiv'])('shows the timezone %s when the browser does not list it', (timezone) => {
        const supportedValuesOfSpy = vi.spyOn(Intl, 'supportedValuesOf').mockReturnValue(['Europe/Zagreb']);

        renderStep(DataSyncTriggerType.Schedule, {
            expression: '0 9 * * ?',
            frequencyKind: 'DAILY',
            timeOfDay: '09:00',
            timezone,
        });

        expect(screen.getByLabelText('Timezone')).toHaveTextContent(timezone);

        supportedValuesOfSpy.mockRestore();
    });

    it('saves a valid cadence with its cron expression and timezone', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        renderStep(DataSyncTriggerType.Manual);

        await user.click(screen.getByLabelText('Scheduled'));

        await user.click(screen.getByLabelText('Frequency'));
        await user.click(await screen.findByRole('option', {name: 'Hourly'}));

        await user.clear(screen.getByLabelText(/minute of hour/i));
        await user.type(screen.getByLabelText(/minute of hour/i), '15');

        await waitFor(
            () => {
                expect(mutateMock).toHaveBeenLastCalledWith({
                    input: {
                        id: '10',
                        triggerParameters: expect.objectContaining({
                            expression: '15 * * * ?',
                            frequencyKind: 'HOURLY',
                            minuteOfHour: '15',
                            timezone: 'UTC',
                        }),
                        triggerType: DataSyncTriggerType.Schedule,
                    },
                });
            },
            {timeout: 3000}
        );
    });

    it('does not save a custom cron expression the scheduler cannot run', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        renderStep(DataSyncTriggerType.Schedule, {
            cronExpression: '0 9 * * ?',
            expression: '0 9 * * ?',
            frequencyKind: 'CUSTOM_CRON',
            timezone: 'UTC',
        });

        const cronExpressionInput = screen.getByLabelText('Cron expression');

        await user.clear(cronExpressionInput);
        await user.type(cronExpressionInput, '* * * * *');

        expect(screen.getByText(/must be \?, for example "\* \* \* \* \?"/)).toBeInTheDocument();
        expect(useDataSyncSaveStateStore.getState().targets['10:trigger:validity'].status).toBe('invalid');

        await user.clear(cronExpressionInput);
        await user.type(cronExpressionInput, '* * * * ?');

        await waitFor(
            () => {
                expect(mutateMock).toHaveBeenLastCalledWith({
                    input: {
                        id: '10',
                        triggerParameters: expect.objectContaining({expression: '* * * * ?'}),
                        triggerType: DataSyncTriggerType.Schedule,
                    },
                });
            },
            {timeout: 3000}
        );

        expect(mutateMock).not.toHaveBeenCalledWith({
            input: expect.objectContaining({triggerParameters: expect.objectContaining({expression: '* * * * *'})}),
        });
    });

    it('restores the schedule when toggled back within the debounce window', async () => {
        const user = userEvent.setup();

        renderStep(DataSyncTriggerType.Schedule, {
            expression: '0 9 * * ?',
            frequencyKind: 'DAILY',
            timeOfDay: '09:00',
            timezone: 'UTC',
        });

        await user.click(screen.getByLabelText('Manual'));

        expect(mutateMock).toHaveBeenCalledWith({
            input: {id: '10', triggerParameters: null, triggerType: DataSyncTriggerType.Manual},
        });

        mutateMock.mockClear();

        await user.click(screen.getByLabelText('Scheduled'));

        await waitFor(
            () => {
                expect(mutateMock).toHaveBeenCalledWith({
                    input: {
                        id: '10',
                        triggerParameters: expect.objectContaining({
                            expression: '0 9 * * ?',
                            frequencyKind: 'DAILY',
                            timeOfDay: '09:00',
                            timezone: 'UTC',
                        }),
                        triggerType: DataSyncTriggerType.Schedule,
                    },
                });
            },
            {timeout: 3000}
        );
    });

    it('saves a cadence changed back to the one written on the switch to scheduled', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        renderStep(DataSyncTriggerType.Manual);

        await user.click(screen.getByLabelText('Scheduled'));

        const initialInput = mutateMock.mock.lastCall?.[0].input;

        await user.click(screen.getByLabelText('Frequency'));
        await user.click(await screen.findByRole('option', {name: 'Hourly'}));

        await user.clear(screen.getByLabelText(/minute of hour/i));
        await user.type(screen.getByLabelText(/minute of hour/i), '15');

        await waitFor(
            () => expect(mutateMock.mock.lastCall?.[0].input.triggerParameters.frequencyKind).toBe('HOURLY'),
            {timeout: 3000}
        );

        await user.click(screen.getByLabelText('Frequency'));
        await user.click(await screen.findByRole('option', {name: 'Daily'}));

        await waitFor(() => expect(mutateMock.mock.lastCall?.[0].input.triggerParameters.frequencyKind).toBe('DAILY'), {
            timeout: 3000,
        });

        expect(mutateMock.mock.lastCall?.[0].input.triggerParameters.expression).toBe(
            initialInput.triggerParameters.expression
        );
    });

    it('never persists a stored cadence that fails validation', async () => {
        renderStep(DataSyncTriggerType.Schedule, {frequencyKind: 'WEEKLY', timeOfDay: '09:00'});

        expect(screen.getByText('A day of the week is required.')).toBeInTheDocument();

        await new Promise((resolve) => setTimeout(resolve, 700));

        expect(mutateMock).not.toHaveBeenCalled();
    });

    it('marks an invalid schedule as not saved until it is switched to manual', async () => {
        const user = userEvent.setup();

        renderStep(DataSyncTriggerType.Schedule, {frequencyKind: 'WEEKLY', timeOfDay: '09:00'});

        expect(useDataSyncSaveStateStore.getState().targets['10:trigger:validity']?.status).toBe('invalid');

        await user.click(screen.getByLabelText('Manual'));

        await waitFor(() =>
            expect(useDataSyncSaveStateStore.getState().targets['10:trigger:validity']).toBeUndefined()
        );
    });

    describe('when the stored trigger changes outside the step', () => {
        const dailyParameters = {
            expression: '0 9 * * ?',
            frequencyKind: 'DAILY',
            timeOfDay: '09:00',
            timezone: 'UTC',
        };
        const hourlyParameters = {
            expression: '15 * * * ?',
            frequencyKind: 'HOURLY',
            minuteOfHour: '15',
            timezone: 'Europe/Zagreb',
        };

        const renderStoredStep = (
            initialTriggerType: DataSyncTriggerType,
            initialTriggerParameters: Record<string, unknown> | null
        ) => {
            const queryClient = new QueryClient();

            const toStep = (triggerType: DataSyncTriggerType, triggerParameters: Record<string, unknown> | null) => (
                <QueryClientProvider client={queryClient}>
                    <DataSyncTriggerStep dataSync={{id: '10', triggerParameters, triggerType} as never} />
                </QueryClientProvider>
            );

            const {rerender} = render(toStep(initialTriggerType, initialTriggerParameters));

            return (triggerType: DataSyncTriggerType, triggerParameters: Record<string, unknown> | null) =>
                rerender(toStep(triggerType, triggerParameters));
        };

        it('shows the new schedule and does not save it again', async () => {
            const changeStoredTrigger = renderStoredStep(DataSyncTriggerType.Manual, null);

            changeStoredTrigger(DataSyncTriggerType.Schedule, hourlyParameters);

            expect(screen.getByLabelText('Scheduled')).toBeChecked();
            expect(screen.getByLabelText(/minute of hour/i)).toHaveValue(15);
            expect(screen.getByLabelText('Timezone')).toHaveTextContent('Europe/Zagreb');

            await new Promise((resolve) => setTimeout(resolve, 700));

            expect(mutateMock).not.toHaveBeenCalled();
        });

        it('shows manual once the schedule is removed', () => {
            const changeStoredTrigger = renderStoredStep(DataSyncTriggerType.Schedule, dailyParameters);

            changeStoredTrigger(DataSyncTriggerType.Manual, null);

            expect(screen.getByLabelText('Manual')).toBeChecked();
        });

        it('saves the next edit on top of the new schedule', async () => {
            const user = userEvent.setup({pointerEventsCheck: 0});

            const changeStoredTrigger = renderStoredStep(DataSyncTriggerType.Schedule, dailyParameters);

            changeStoredTrigger(DataSyncTriggerType.Schedule, hourlyParameters);

            await user.clear(screen.getByLabelText(/minute of hour/i));
            await user.type(screen.getByLabelText(/minute of hour/i), '30');

            await waitFor(
                () =>
                    expect(mutateMock).toHaveBeenLastCalledWith({
                        input: {
                            id: '10',
                            triggerParameters: {
                                expression: '30 * * * ?',
                                frequencyKind: 'HOURLY',
                                minuteOfHour: '30',
                                timezone: 'Europe/Zagreb',
                            },
                            triggerType: DataSyncTriggerType.Schedule,
                        },
                    }),
                {timeout: 3000}
            );
        });

        it('keeps an edit that is not saved yet', async () => {
            const user = userEvent.setup({pointerEventsCheck: 0});

            const changeStoredTrigger = renderStoredStep(DataSyncTriggerType.Schedule, hourlyParameters);

            await user.clear(screen.getByLabelText(/minute of hour/i));
            await user.type(screen.getByLabelText(/minute of hour/i), '30');

            changeStoredTrigger(DataSyncTriggerType.Schedule, dailyParameters);

            expect(screen.getByLabelText(/minute of hour/i)).toHaveValue(30);
        });

        it('ignores an older stored value while its own save is running', async () => {
            const user = userEvent.setup();

            mutateMock.mockImplementationOnce(() => new Promise(() => {}));

            const changeStoredTrigger = renderStoredStep(DataSyncTriggerType.Schedule, dailyParameters);

            await user.click(screen.getByLabelText('Manual'));

            changeStoredTrigger(DataSyncTriggerType.Manual, null);
            changeStoredTrigger(DataSyncTriggerType.Schedule, dailyParameters);

            expect(screen.getByLabelText('Manual')).toBeChecked();
        });
    });
});

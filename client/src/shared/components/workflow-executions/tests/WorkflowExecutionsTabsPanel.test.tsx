import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {Job, TaskExecution, TriggerExecution} from '@/shared/middleware/automation/workflow/execution';
import {render as testingLibraryRender, screen, within} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {ReactElement} from 'react';
import {describe, expect, it, vi} from 'vitest';

import WorkflowExecutionsTabsPanel from '../WorkflowExecutionsTabsPanel';

const {jobFileLogsQueryMock, logsContentMock} = vi.hoisted(() => ({
    jobFileLogsQueryMock: vi.fn(),
    logsContentMock: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useEditorJobFileLogsQuery: () => ({data: undefined, isLoading: false}),
    useJobFileLogsQuery: (variables: unknown, options: {enabled: boolean}) =>
        jobFileLogsQueryMock(variables, options) ?? {data: undefined, isLoading: false},
}));

vi.mock('@/shared/components/workflow-executions/WorkflowExecutionLogsContent', () => ({
    default: (props: Record<string, unknown>) => {
        logsContentMock(props);

        return <div data-testid="logs-content" />;
    },
}));

vi.mock('@/shared/components/JsonView', () => ({
    default: ({src}: {src: object}) => <div data-testid="json-view">{JSON.stringify(src)}</div>,
}));

const triggerExecution = {
    id: '77',
    output: {orderId: '42'},
    startDate: new Date('2026-09-04T10:00:00Z'),
    workflowTrigger: {name: 'trigger_1'},
} as unknown as TriggerExecution;

const taskExecution = {
    id: '10',
    output: {rows: 3},
    startDate: new Date('2026-09-04T10:00:01Z'),
    workflowTask: {name: 'task_1'},
} as unknown as TaskExecution;

const job = {id: '5', inputs: {trigger_1: {orderId: '42', signature: 'abc'}}} as unknown as Job;

const renderPanel = (props: Partial<Parameters<typeof WorkflowExecutionsTabsPanel>[0]>) =>
    render(
        <WorkflowExecutionsTabsPanel
            activeTab="logs"
            selectedItem={triggerExecution}
            setActiveTab={vi.fn()}
            triggerExecution={triggerExecution}
            {...props}
        />
    );

const render = (ui: ReactElement) => testingLibraryRender(ui, {wrapper: TooltipProvider});

describe('WorkflowExecutionsTabsPanel', () => {
    it('reads the trigger execution logs for a row that never produced a job', () => {
        logsContentMock.mockClear();

        renderPanel({activeTab: 'logs'});

        expect(screen.getByTestId('logs-content')).toBeInTheDocument();
        expect(logsContentMock).toHaveBeenCalledWith(
            expect.objectContaining({jobId: undefined, triggerExecutionId: '77'})
        );
    });

    it('reads the job logs, scoped to the selected task, for a task of a job', () => {
        logsContentMock.mockClear();

        renderPanel({activeTab: 'logs', job, selectedItem: taskExecution});

        expect(logsContentMock).toHaveBeenCalledWith(
            expect.objectContaining({jobId: '5', taskExecutionId: '10', triggerExecutionId: undefined})
        );
    });

    it("asks for a call row's logs by its call and task execution", () => {
        logsContentMock.mockClear();

        const callExecution = {
            ...taskExecution,
            clusterElementCallId: 'a',
            id: '10:a',
            parentTaskExecutionId: '10',
        } as unknown as TaskExecution;

        renderPanel({activeTab: 'logs', job, selectedItem: callExecution});

        expect(logsContentMock).toHaveBeenCalledWith(
            expect.objectContaining({clusterElementCallId: 'a', jobId: '5', taskExecutionId: '10'})
        );
    });

    it("shows a stored call row's input and output from its tool log entries, even split across a resume", () => {
        jobFileLogsQueryMock.mockImplementation((_variables, options: {enabled: boolean}) =>
            options.enabled
                ? {
                      data: {
                          jobFileLogs: {
                              content: [
                                  {
                                      message: JSON.stringify({
                                          inputs: {url: 'https://example.com'},
                                          output: null,
                                          toolName: 'get',
                                      }),
                                  },
                                  {message: 'Fetching https://example.com'},
                                  {
                                      message: JSON.stringify({
                                          inputs: null,
                                          output: '{"status":200}',
                                          toolName: 'get',
                                      }),
                                  },
                              ],
                          },
                      },
                      isLoading: false,
                  }
                : undefined
        );

        const callExecution = {
            ...taskExecution,
            clusterElementCallId: 'a',
            id: '10:a',
            output: undefined,
            parentTaskExecutionId: '10',
        } as unknown as TaskExecution;

        renderPanel({activeTab: 'input', job, selectedItem: callExecution});

        expect(jobFileLogsQueryMock).toHaveBeenCalledWith(
            expect.objectContaining({
                filter: {clusterElementCallId: 'a', searchText: '"toolName":', taskExecutionId: '10'},
                jobId: '5',
            }),
            {enabled: true}
        );
        expect(screen.getByTestId('json-view')).toHaveTextContent('example.com');

        renderPanel({activeTab: 'output', job, selectedItem: callExecution});

        expect(screen.getAllByTestId('json-view')[1]).toHaveTextContent('200');

        jobFileLogsQueryMock.mockReset();
    });

    it("reads a foreground sub-agent run's input and output from its Task call's log entry", () => {
        jobFileLogsQueryMock.mockImplementation(
            (variables: {filter: {clusterElementCallId: string} | null}, options: {enabled: boolean}) => {
                if (!options.enabled) {
                    return undefined;
                }

                if (variables.filter?.clusterElementCallId === 's') {
                    return {data: {jobFileLogs: {content: []}}, isLoading: false};
                }

                return {
                    data: {
                        jobFileLogs: {
                            content: [
                                {
                                    message: JSON.stringify({
                                        inputs: {description: 'Find it', prompt: 'Find the thing'},
                                        output: '"found it"',
                                        toolName: 'Task',
                                    }),
                                },
                            ],
                        },
                    },
                    isLoading: false,
                };
            }
        );

        const subagentRun = {
            ...taskExecution,
            clusterElementCallId: 's',
            id: 's',
            output: undefined,
            parentTaskExecutionId: '10',
            subagentTaskCallId: 't',
        } as unknown as TaskExecution;

        renderPanel({activeTab: 'input', job, selectedItem: subagentRun});

        expect(jobFileLogsQueryMock).toHaveBeenCalledWith(
            expect.objectContaining({
                filter: {clusterElementCallId: 't', searchText: '"toolName":', taskExecutionId: '10'},
            }),
            {enabled: true}
        );
        expect(screen.getByTestId('json-view')).toHaveTextContent('{"prompt":"Find the thing"}');

        renderPanel({activeTab: 'output', job, selectedItem: subagentRun});

        expect(screen.getAllByText('found it')).not.toHaveLength(0);

        jobFileLogsQueryMock.mockReset();
    });

    it('has no logs to read when there is neither a job nor a trigger execution', () => {
        renderPanel({activeTab: 'logs', selectedItem: undefined, triggerExecution: undefined});

        expect(screen.queryByTestId('logs-content')).not.toBeInTheDocument();
    });

    it('widens the expanded output dialog past the default dialog width', () => {
        renderPanel({activeTab: 'output', dialogOpen: true, job, selectedItem: taskExecution, setDialogOpen: vi.fn()});

        const dialog = screen.getByRole('dialog');

        // The width comes from DialogContent's xl size token rather than a bespoke class; the family
        // applies it on the sm variant so it wins over the base width at that breakpoint.
        expect(dialog).toHaveClass('sm:w-[1000px]');
    });

    it('gives the expanded output dialog a close control', () => {
        renderPanel({activeTab: 'output', dialogOpen: true, job, selectedItem: taskExecution, setDialogOpen: vi.fn()});

        expect(screen.getByRole('button', {name: 'Close'})).toBeInTheDocument();
    });

    it('shows what the trigger handed the job on the output tab', () => {
        renderPanel({activeTab: 'output', job});

        expect(screen.getByTestId('json-view')).toHaveTextContent('signature');
    });

    it('shows a task output as it is on the output tab', () => {
        renderPanel({activeTab: 'output', job, selectedItem: taskExecution});

        expect(screen.getByTestId('json-view')).toHaveTextContent('rows');
    });

    it('keeps the expand and copy controls for a task whose output is loaded separately from its row', () => {
        const rowWithoutValues = {...taskExecution, input: undefined, output: undefined} as TaskExecution;

        renderPanel({
            activeTab: 'output',
            dialogOpen: true,
            job,
            selectedItem: rowWithoutValues,
            selectedItemInput: {table: 'orders'},
            selectedItemOutput: {loadedRows: 21},
            setDialogOpen: vi.fn(),
        });

        expect(screen.getByRole('dialog')).toHaveTextContent('loadedRows');
    });

    it('offers no expand dialog when the caller does not manage one', () => {
        renderPanel({activeTab: 'output', job, selectedItem: taskExecution});

        expect(screen.getByRole('button', {name: 'Copy to clipboard'})).toBeInTheDocument();
        expect(screen.getAllByRole('button')).toHaveLength(1);
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });

    describe('idempotency key', () => {
        const idempotencyKey = '5f1d7a84-0c3e-8b52-9d6a-2e4b7c901f33';

        const keyedTaskExecution = {...taskExecution, idempotencyKey} as TaskExecution;

        it('shows the key of a step with a button that copies it', async () => {
            const user = userEvent.setup();
            const writeTextSpy = vi.spyOn(navigator.clipboard, 'writeText');

            renderPanel({activeTab: 'output', job, selectedItem: keyedTaskExecution});

            const idempotencyKeyGroup = screen.getByRole('group', {name: 'Idempotency key'});

            expect(within(idempotencyKeyGroup).getByText('Idempotency key')).toBeInTheDocument();
            expect(within(idempotencyKeyGroup).getByText(idempotencyKey)).toBeInTheDocument();

            await user.click(within(idempotencyKeyGroup).getByRole('button', {name: 'Copy to clipboard'}));

            expect(writeTextSpy).toHaveBeenCalledWith(idempotencyKey);
        });

        it.each<[string, TaskExecution | TriggerExecution]>([
            ['a trigger', {...triggerExecution, idempotencyKey} as TriggerExecution],
            [
                'a cluster element call',
                {
                    ...keyedTaskExecution,
                    clusterElementCallId: 'a',
                    id: '10:a',
                    parentTaskExecutionId: '10',
                } as TaskExecution,
            ],
            ['a step without a key', taskExecution],
        ])('shows no key for %s', (_description, selectedItem) => {
            renderPanel({activeTab: 'output', job, selectedItem});

            expect(screen.queryByText('Idempotency key')).not.toBeInTheDocument();
        });
    });

    describe('cluster element call rows', () => {
        const outcomeExecution = {
            ...taskExecution,
            clusterElementCallId: 'a',
            clusterElementCallOutcome: 'BLOCKED',
            id: '10:a',
            output: {matchCount: 2, side: 'INPUT'},
            parentTaskExecutionId: '10',
        } as unknown as TaskExecution;

        it('shows Details instead of Input and Output for an outcome row', () => {
            renderPanel({activeTab: 'details', job, selectedItem: outcomeExecution});

            expect(screen.getByRole('tab', {name: 'Details'})).toBeInTheDocument();
            expect(screen.queryByRole('tab', {name: 'Input'})).not.toBeInTheDocument();
            expect(screen.queryByRole('tab', {name: 'Output'})).not.toBeInTheDocument();
            expect(screen.getByRole('tab', {name: 'Logs'})).toBeInTheDocument();
            expect(screen.getByTestId('json-view')).toHaveTextContent('matchCount');
        });

        it('keeps Input and Output for a tool call row', () => {
            const toolCallExecution = {
                ...taskExecution,
                clusterElementCallId: 'a',
                id: '10:a',
                parentTaskExecutionId: '10',
            } as unknown as TaskExecution;

            renderPanel({activeTab: 'output', job, selectedItem: toolCallExecution});

            expect(screen.getByRole('tab', {name: 'Input'})).toBeInTheDocument();
            expect(screen.getByRole('tab', {name: 'Output'})).toBeInTheDocument();
            expect(screen.queryByRole('tab', {name: 'Details'})).not.toBeInTheDocument();
        });
    });

    describe('a trigger execution and a task execution with the same id', () => {
        const sameIdTriggerExecution = {
            id: '34',
            output: {orderId: '42'},
            startDate: new Date('2026-11-05T10:00:00Z'),
            workflowTrigger: {label: 'Webhook', name: 'trigger_1'},
        } as unknown as TriggerExecution;

        const sameIdTaskExecution = {
            id: '34',
            jobId: '5',
            output: {value: 'task output'},
            startDate: new Date('2026-11-05T10:00:01Z'),
            workflowTask: {label: 'Var', name: 'var_1'},
        } as unknown as TaskExecution;

        it('titles the selected task by its own node and shows its own output', () => {
            renderPanel({
                activeTab: 'output',
                job,
                selectedItem: sameIdTaskExecution,
                triggerExecution: sameIdTriggerExecution,
            });

            expect(screen.getByText('Var')).toBeInTheDocument();
            expect(screen.getByText('(var_1)')).toBeInTheDocument();
            expect(screen.queryByText('(trigger_1)')).not.toBeInTheDocument();
            expect(screen.getAllByTestId('json-view')[0]).toHaveTextContent('task output');
        });

        it('asks for the logs of the selected task, not of the trigger', () => {
            logsContentMock.mockClear();

            renderPanel({
                activeTab: 'logs',
                job,
                selectedItem: sameIdTaskExecution,
                triggerExecution: sameIdTriggerExecution,
            });

            expect(logsContentMock).toHaveBeenCalledWith(
                expect.objectContaining({jobId: '5', taskExecutionId: '34', triggerExecutionId: undefined})
            );
        });
    });
});

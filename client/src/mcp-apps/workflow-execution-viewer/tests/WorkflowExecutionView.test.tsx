import {render, screen, within} from '@testing-library/react';
import {describe, expect, it} from 'vitest';

import WorkflowExecutionView from '../WorkflowExecutionView';
import {formatDuration, getTimelineSpan} from '../executionTiming';
import {extractWorkflowExecutionData} from '../extractWorkflowExecutionData';
import {SAMPLE_WORKFLOW_EXECUTION} from '../fixtures/sampleWorkflowExecution';

describe('extractWorkflowExecutionData', () => {
    it('reads the execution and its task executions', () => {
        const data = extractWorkflowExecutionData({
            id: 5,
            status: 'COMPLETED',
            taskExecutions: [{executionTime: 12, input: {a: 1}, name: 'step', output: null, status: 'COMPLETED'}, 'x'],
            trigger: null,
            workflowLabel: 'Flow',
        });

        expect(data?.id).toBe(5);
        expect(data?.trigger).toBeUndefined();
        expect(data?.taskExecutions).toEqual([
            {
                endDate: undefined,
                error: undefined,
                executionTime: 12,
                input: {a: 1},
                name: 'step',
                output: undefined,
                startDate: undefined,
                status: 'COMPLETED',
                type: undefined,
            },
        ]);
    });

    it('rejects content without task executions', () => {
        expect(extractWorkflowExecutionData(undefined)).toBeUndefined();
        expect(extractWorkflowExecutionData({error: 'Workflow execution 5 not found'})).toBeUndefined();
    });
});

describe('executionTiming', () => {
    it('formats durations', () => {
        expect(formatDuration(undefined)).toBeUndefined();
        expect(formatDuration(250)).toBe('250 ms');
        expect(formatDuration(1500)).toBe('1.5 s');
        expect(formatDuration(125_000)).toBe('2 min 5 s');
    });

    it('places a task on the job timeline', () => {
        const jobStart = Date.parse('2026-12-01T10:00:00.000Z');
        const jobEnd = Date.parse('2026-12-01T10:00:04.000Z');

        expect(getTimelineSpan(jobStart, jobEnd, '2026-12-01T10:00:01.000Z', '2026-12-01T10:00:04.000Z')).toEqual({
            offsetPercent: 25,
            widthPercent: 75,
        });
        expect(getTimelineSpan(jobStart, jobEnd, undefined, undefined)).toBeUndefined();
    });
});

describe('WorkflowExecutionView', () => {
    it('renders the job summary and a timeline row per task', () => {
        render(<WorkflowExecutionView data={SAMPLE_WORKFLOW_EXECUTION} />);

        expect(screen.getByRole('heading', {name: 'Route new leads'})).toBeInTheDocument();
        expect(screen.getByText('Lead Routing')).toBeInTheDocument();
        expect(screen.getByText('Execution #1024')).toBeInTheDocument();
        expect(screen.getByText('Took 4.0 s')).toBeInTheDocument();
        expect(screen.getByText('Task getUser failed')).toBeInTheDocument();
        expect(screen.getByText(/webhook\/v1\/autoRespondWithHTTP200/)).toBeInTheDocument();

        const tasks = within(screen.getByRole('region', {name: 'Tasks'})).getAllByRole('listitem');

        expect(tasks).toHaveLength(2);
        expect(within(tasks[0]).getByText('Check score')).toBeInTheDocument();
        expect(within(tasks[0]).getByText('1.0 s')).toBeInTheDocument();
        expect(within(tasks[1]).getByText('404 Not Found')).toBeInTheDocument();
        expect(within(tasks[1]).getByText(/api\.example\.com\/users\/42/)).toBeInTheDocument();
        expect(within(tasks[1]).getByRole('img', {name: 'Get user timeline'})).toBeInTheDocument();
    });

    it('renders an execution without tasks or dates', () => {
        render(<WorkflowExecutionView data={{id: 9, status: 'CREATED', taskExecutions: []}} />);

        expect(screen.getByRole('heading', {name: 'Workflow execution 9'})).toBeInTheDocument();
        expect(screen.getByText('CREATED')).toBeInTheDocument();
        expect(screen.getByText('No tasks ran.')).toBeInTheDocument();
        expect(screen.queryByRole('img')).not.toBeInTheDocument();
    });
});

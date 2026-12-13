import {render, screen} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ApprovalTasks from '../ApprovalTasks';

const hoisted = vi.hoisted(() => ({
    hasNoApprovalTasks: false,
}));

vi.mock('../hooks/useApprovalTasks', () => ({
    useApprovalTasks: () => ({hasNoApprovalTasks: hoisted.hasNoApprovalTasks}),
}));

vi.mock('../components/ApprovalTaskList', () => ({default: () => <div>Approval task list</div>}));
vi.mock('../components/ApprovalTaskDetail', () => ({default: () => <div>Approval task detail</div>}));

describe('ApprovalTasks', () => {
    beforeEach(() => {
        hoisted.hasNoApprovalTasks = false;
    });

    it('shows the first-run card with a docs link when there are no approval tasks', () => {
        hoisted.hasNoApprovalTasks = true;

        render(<ApprovalTasks />);

        expect(screen.getByText('No approval tasks yet')).toBeInTheDocument();
        expect(screen.getByRole('link', {name: /How approvals work/})).toHaveAttribute(
            'href',
            'https://docs.bytechef.io/platform/automation/build/workflows/human-in-the-loop#approval-tasks-inbox'
        );
        expect(screen.queryByText('Approval task detail')).not.toBeInTheDocument();
        expect(screen.getByText('Approval task list')).toBeInTheDocument();
    });

    it('shows the task detail pane when there are approval tasks', () => {
        render(<ApprovalTasks />);

        expect(screen.getByText('Approval task detail')).toBeInTheDocument();
        expect(screen.queryByText('No approval tasks yet')).not.toBeInTheDocument();
    });
});

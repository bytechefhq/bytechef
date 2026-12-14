import {render, screen} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ApprovalTaskDetail from '../ApprovalTaskDetail';

import type {ApprovalTaskI} from '../../types/types';

const {approvalTaskRef} = vi.hoisted(() => ({
    approvalTaskRef: {current: undefined as Partial<ApprovalTaskI> | undefined},
}));

vi.mock('../hooks/useApprovalTaskDetail', () => ({
    useApprovalTaskDetail: () => ({approvalTask: approvalTaskRef.current, availableAssigneeOptions: []}),
}));

vi.mock('../ApprovalTaskDecision', () => ({
    default: ({approvalTaskId, jobResumeId}: {approvalTaskId: string; jobResumeId: string}) => (
        <span>{`Decision ${approvalTaskId} ${jobResumeId}`}</span>
    ),
}));

describe('ApprovalTaskDetail', () => {
    beforeEach(() => {
        approvalTaskRef.current = {
            id: '5',
            jobResumeId: 'token',
            priority: 'medium',
            status: 'open',
            title: 'Approve tool call',
        };
    });

    it('decides an open task by its id', () => {
        render(<ApprovalTaskDetail />);

        expect(screen.getByText('Decision 5 token')).toBeInTheDocument();
    });

    it.each(['completed', 'expired'] as const)('offers no decision for a task that is %s', (status) => {
        approvalTaskRef.current = {...approvalTaskRef.current, status};

        render(<ApprovalTaskDetail />);

        expect(screen.queryByText('Decision 5 token')).not.toBeInTheDocument();
    });
});

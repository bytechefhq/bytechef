import {AUTHORITIES} from '@/shared/constants';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {render, screen} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import ApprovalTaskDetail from '../ApprovalTaskDetail';

import type {UserI} from '@/shared/models/user.model';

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

const signIn = (authority: string) =>
    authenticationStore.setState({
        account: {authorities: [authority]} as unknown as UserI,
        authenticated: true,
    });

describe('ApprovalTaskDetail', () => {
    afterEach(() => {
        authenticationStore.setState({account: undefined, authenticated: false});
    });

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

    it('shows the values of a task as text to its assignee', () => {
        signIn(AUTHORITIES.USER);

        approvalTaskRef.current = {
            ...approvalTaskRef.current,
            assignee: 'Ana Test',
            assigneeId: '7',
            dueDate: '2099-03-05T12:00:00Z',
            status: 'in-progress',
        };

        render(<ApprovalTaskDetail />);

        expect(screen.queryByRole('combobox')).not.toBeInTheDocument();
        expect(screen.queryByRole('button')).not.toBeInTheDocument();
        expect(screen.getByText('in progress')).toBeInTheDocument();
        expect(screen.getByText('medium')).toBeInTheDocument();
        expect(screen.getByText('Ana Test')).toBeInTheDocument();
        expect(screen.getByText('Mar 5, 2099')).toBeInTheDocument();
        expect(screen.getByText('Decision 5 token')).toBeInTheDocument();
    });

    it('keeps the controls of an administrator', () => {
        signIn(AUTHORITIES.ADMIN);

        render(<ApprovalTaskDetail />);

        expect(screen.getAllByRole('combobox')).toHaveLength(3);
        expect(screen.getByRole('button')).toBeInTheDocument();
        expect(screen.queryByText('No due date')).not.toBeInTheDocument();
    });
});

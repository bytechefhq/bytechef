import {ApprovalResolutionContext} from '@/shared/components/ai-chat/approvalResolutionContext';
import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {ComponentProps, ReactNode} from 'react';
import {describe, expect, it, vi} from 'vitest';

import ToolApprovalRequestMessage, {ToolApprovalRequestDataI} from '../ToolApprovalRequestMessage';

type ToolApprovalRequestPropsType = ComponentProps<typeof ToolApprovalRequestMessage>;

const toProps = (data: object) => ({data}) as unknown as ToolApprovalRequestPropsType;

const withResolution = (
    resolveToolApproval: (
        approvalId: number,
        approved: boolean,
        comment?: string
    ) => Promise<{executionError?: string | null; resolutionNote?: string | null; status: string}>
) =>
    function Wrapper({children}: {children: ReactNode}) {
        return (
            <ApprovalResolutionContext.Provider value={{resolveToolApproval}}>
                {children}
            </ApprovalResolutionContext.Provider>
        );
    };

describe('ToolApprovalRequestMessage', () => {
    it('renders the tool name and arguments', () => {
        render(<ToolApprovalRequestMessage {...toProps(data())} />, {wrapper: withResolution(vi.fn())});

        expect(screen.getByText('sendEmail')).toBeInTheDocument();
        expect(screen.getByText('to')).toBeInTheDocument();
        expect(screen.getByText('a@b.c')).toBeInTheDocument();
    });

    it('prefixes the tool name with the component of a component tool', () => {
        render(<ToolApprovalRequestMessage {...toProps({...data(), componentName: 'slack'})} />, {
            wrapper: withResolution(vi.fn()),
        });

        expect(screen.getByText('slack/sendEmail')).toBeInTheDocument();
    });

    it('approves through the context', async () => {
        const resolveToolApproval = vi.fn().mockResolvedValue({status: 'APPROVED'});

        render(<ToolApprovalRequestMessage {...toProps(data())} />, {
            wrapper: withResolution(resolveToolApproval),
        });

        await userEvent.click(screen.getByRole('button', {name: 'Approve'}));

        expect(resolveToolApproval).toHaveBeenCalledWith(1234, true, undefined);
    });

    it('shows the approved state once the decision is stamped on the card', () => {
        render(<ToolApprovalRequestMessage {...toProps({...data(), resolvedStatus: 'APPROVED'})} />, {
            wrapper: withResolution(vi.fn()),
        });

        expect(screen.getByText(/Approved/)).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Approve'})).not.toBeInTheDocument();
    });

    it('shows the failed state when the resolved approval failed to execute', () => {
        render(
            <ToolApprovalRequestMessage {...toProps({...data(), executionError: 'boom', resolvedStatus: 'FAILED'})} />,
            {wrapper: withResolution(vi.fn())}
        );

        expect(screen.getByText(/Failed: boom/)).toBeInTheDocument();
        expect(screen.queryByText(/^Approved/)).not.toBeInTheDocument();
    });

    it('rejects with a comment', async () => {
        const resolveToolApproval = vi.fn().mockResolvedValue({status: 'REJECTED'});

        render(<ToolApprovalRequestMessage {...toProps(data())} />, {
            wrapper: withResolution(resolveToolApproval),
        });

        await userEvent.type(screen.getByLabelText(/Comment/), 'not now');
        await userEvent.click(screen.getByRole('button', {name: 'Reject'}));

        expect(resolveToolApproval).toHaveBeenCalledWith(1234, false, 'not now');
    });

    it('renders a resolved overlay when the status is known', () => {
        render(<ToolApprovalRequestMessage {...toProps({...data(), resolvedStatus: 'SUPERSEDED'})} />, {
            wrapper: withResolution(vi.fn()),
        });

        expect(screen.getByText(/Superseded/)).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Approve'})).not.toBeInTheDocument();
    });

    it('shows the stamped resolution note in place of the status line', () => {
        render(
            <ToolApprovalRequestMessage
                {...toProps({
                    ...data(),
                    resolutionNote: 'This approval can no longer be decided: Approval 1234 has expired',
                    resolvedStatus: 'SUPERSEDED',
                })}
            />,
            {wrapper: withResolution(vi.fn())}
        );

        expect(screen.getByRole('status')).toHaveTextContent(
            'This approval can no longer be decided: Approval 1234 has expired'
        );
        expect(screen.queryByText('Superseded by a newer message.')).not.toBeInTheDocument();
    });
});

const data = (): ToolApprovalRequestDataI => ({
    approvalId: 1234,
    arguments: {to: 'a@b.c'},
    awaitingApproval: true,
    kind: 'tool-approval-request',
    toolName: 'sendEmail',
});

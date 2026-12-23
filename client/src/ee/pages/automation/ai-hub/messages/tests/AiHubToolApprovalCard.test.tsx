import {type ToolApprovalArtifactI, toToolApproval} from '@/ee/pages/automation/ai-hub/chats/toolApprovalToolCallPart';
import {type ToolApprovalResponse} from '@assistant-ui/react';
import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {useState} from 'react';
import {type Mock, describe, expect, it, vi} from 'vitest';

import AiHubToolApprovalCard from '../AiHubToolApprovalCard';
import {type ToolApprovalBodyProps} from '../toolApprovalBodies';

vi.mock('../toolApprovalBodies', () => ({
    TOOL_APPROVAL_BODIES: {
        createByteChefApp: ({blockedReasonId, onBlockedChange, resolved}: ToolApprovalBodyProps) => (
            <div>
                <p id={blockedReasonId}>{resolved ? 'Decided plan' : 'Checking the plan.'}</p>

                <button onClick={() => onBlockedChange(false)}>Finish the check</button>

                <button onClick={() => onBlockedChange(true)}>Find a problem</button>
            </div>
        ),
        updateByteChefAppPlan: function FailingBody({onBlockedChange, resolved}: ToolApprovalBodyProps) {
            const [failed, setFailed] = useState(resolved);

            if (failed) {
                throw new Error('No chunk');
            }

            return (
                <button
                    onClick={() => {
                        onBlockedChange(false);
                        setFailed(true);
                    }}
                >
                    Unblock and fail
                </button>
            );
        },
    },
}));

type RespondToApprovalType = (response: ToolApprovalResponse) => Promise<void>;

const APPROVAL_ID = 1234;

const artifact = (overrides: Partial<ToolApprovalArtifactI> = {}): ToolApprovalArtifactI => ({
    kind: 'tool-approval',
    ...overrides,
});

const renderCard = ({
    artifactOverrides = {},
    respondToApproval = vi.fn<RespondToApprovalType>().mockResolvedValue(undefined),
    toolName = 'sendEmail',
}: {
    artifactOverrides?: Partial<ToolApprovalArtifactI>;
    respondToApproval?: Mock<RespondToApprovalType>;
    toolName?: string;
} = {}) => {
    render(
        <AiHubToolApprovalCard
            approval={toToolApproval(APPROVAL_ID, artifactOverrides.resolvedStatus)}
            args={{to: 'a@b.c'}}
            artifact={artifact(artifactOverrides)}
            respondToApproval={respondToApproval}
            toolName={toolName}
        />
    );

    return respondToApproval;
};

describe('AiHubToolApprovalCard', () => {
    it('renders the tool name and arguments', () => {
        renderCard();

        expect(screen.getByText('sendEmail')).toBeInTheDocument();
        expect(screen.getByText('to')).toBeInTheDocument();
        expect(screen.getByText('a@b.c')).toBeInTheDocument();
    });

    it('prefixes the tool name with the component of a component tool', () => {
        renderCard({artifactOverrides: {componentName: 'slack'}});

        expect(screen.getByText('slack/sendEmail')).toBeInTheDocument();
    });

    it('allows through the library approval response', async () => {
        const respondToApproval = renderCard();

        await userEvent.click(screen.getByRole('button', {name: 'Allow'}));

        expect(respondToApproval).toHaveBeenCalledWith({approved: true, reason: undefined});
    });

    it('denies with the comment as the reason', async () => {
        const respondToApproval = renderCard();

        await userEvent.type(screen.getByLabelText(/Comment/), 'not now');
        await userEvent.click(screen.getByRole('button', {name: 'Deny'}));

        expect(respondToApproval).toHaveBeenCalledWith({approved: false, reason: 'not now'});
    });

    it('shows the error and offers the buttons again when the decision fails', async () => {
        const respondToApproval = renderCard({
            respondToApproval: vi.fn<RespondToApprovalType>().mockRejectedValueOnce(new Error('Access denied')),
        });

        await userEvent.click(screen.getByRole('button', {name: 'Allow'}));

        expect(await screen.findByRole('alert')).toHaveTextContent('Access denied');
        expect(screen.getByRole('button', {name: 'Allow'})).toBeEnabled();

        respondToApproval.mockResolvedValueOnce(undefined);

        await userEvent.click(screen.getByRole('button', {name: 'Allow'}));

        expect(respondToApproval).toHaveBeenCalledTimes(2);
    });

    it('shows the approved state once the decision is stamped on the card', () => {
        renderCard({artifactOverrides: {resolvedBy: 'admin@localhost.com', resolvedStatus: 'APPROVED'}});

        expect(screen.getByRole('status')).toHaveTextContent('Approved - the tool ran. by admin@localhost.com');
        expect(screen.queryByRole('button', {name: 'Allow'})).not.toBeInTheDocument();
    });

    it('shows the failed state when the resolved approval failed to execute', () => {
        renderCard({artifactOverrides: {executionError: 'boom', resolvedStatus: 'FAILED'}});

        expect(screen.getByRole('status')).toHaveTextContent('Failed: boom');
    });

    it('shows the superseded state', () => {
        renderCard({artifactOverrides: {resolvedStatus: 'SUPERSEDED'}});

        expect(screen.getByRole('status')).toHaveTextContent('Superseded by a newer message.');
        expect(screen.queryByRole('button', {name: 'Deny'})).not.toBeInTheDocument();
    });

    it('shows the stamped resolution note in place of the status line', () => {
        renderCard({
            artifactOverrides: {
                resolutionNote: 'This approval can no longer be decided: Approval 1234 has expired',
                resolvedStatus: 'SUPERSEDED',
            },
        });

        expect(screen.getByRole('status')).toHaveTextContent(
            'This approval can no longer be decided: Approval 1234 has expired'
        );
    });

    describe('for a tool with a body of its own', () => {
        it('replaces the list of arguments', () => {
            renderCard({toolName: 'createByteChefApp'});

            expect(screen.getByText('Checking the plan.')).toBeInTheDocument();
            expect(screen.queryByText('a@b.c')).not.toBeInTheDocument();
        });

        it('keeps Allow off, with the reason tied to it, until the body unblocks it', async () => {
            const respondToApproval = renderCard({toolName: 'createByteChefApp'});

            const allowButton = screen.getByRole('button', {name: 'Allow'});

            expect(allowButton).toBeDisabled();
            expect(allowButton).toHaveAccessibleDescription('Checking the plan.');

            await userEvent.click(screen.getByRole('button', {name: 'Finish the check'}));

            expect(allowButton).toBeEnabled();

            await userEvent.click(screen.getByRole('button', {name: 'Find a problem'}));

            expect(allowButton).toBeDisabled();

            await userEvent.click(screen.getByRole('button', {name: 'Finish the check'}));
            await userEvent.click(allowButton);

            expect(respondToApproval).toHaveBeenCalledWith({approved: true, reason: undefined});
        });

        it('lets the person deny while Allow is off', async () => {
            const respondToApproval = renderCard({toolName: 'createByteChefApp'});

            await userEvent.type(screen.getByLabelText(/Comment/), 'too much');
            await userEvent.click(screen.getByRole('button', {name: 'Deny'}));

            expect(respondToApproval).toHaveBeenCalledWith({approved: false, reason: 'too much'});
            expect(screen.queryByRole('button', {name: 'Deny'})).toBeDisabled();
        });

        it('offers the buttons again when the decision fails', async () => {
            renderCard({
                respondToApproval: vi.fn<RespondToApprovalType>().mockRejectedValueOnce(new Error('Access denied')),
                toolName: 'createByteChefApp',
            });

            await userEvent.click(screen.getByRole('button', {name: 'Deny'}));

            expect(await screen.findByRole('alert')).toHaveTextContent('Access denied');
            expect(screen.getByRole('button', {name: 'Deny'})).toBeEnabled();
        });

        it('keeps Allow off with a reason and Deny working when the body fails', async () => {
            vi.spyOn(console, 'error').mockImplementation(() => {});

            const respondToApproval = renderCard({toolName: 'updateByteChefAppPlan'});

            await userEvent.click(screen.getByRole('button', {name: 'Unblock and fail'}));

            const allowButton = screen.getByRole('button', {name: 'Allow'});

            expect(allowButton).toBeDisabled();
            expect(allowButton).toHaveAccessibleDescription(
                'This request could not be shown, so it cannot be allowed. Reload the page.'
            );

            await userEvent.click(screen.getByRole('button', {name: 'Deny'}));

            expect(respondToApproval).toHaveBeenCalledWith({approved: false, reason: undefined});
        });

        it('still shows the decision when the body of a resolved card fails', () => {
            vi.spyOn(console, 'error').mockImplementation(() => {});

            renderCard({artifactOverrides: {resolvedStatus: 'REJECTED'}, toolName: 'updateByteChefAppPlan'});

            expect(screen.getByText('Rejected.')).toBeInTheDocument();
            expect(screen.getByText('This request could not be shown.')).toBeInTheDocument();
        });

        it('tells the body that the card is resolved', () => {
            renderCard({artifactOverrides: {resolvedStatus: 'REJECTED'}, toolName: 'createByteChefApp'});

            expect(screen.getByText('Decided plan')).toBeInTheDocument();
            expect(screen.queryByRole('button', {name: 'Allow'})).not.toBeInTheDocument();
        });

        it('leaves a component tool of the same name and inherited names on the list of arguments', () => {
            renderCard({artifactOverrides: {componentName: 'custom'}, toolName: 'createByteChefApp'});

            expect(screen.getByText('a@b.c')).toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Allow'})).toBeEnabled();
        });

        it('does not take an inherited property for a body', () => {
            renderCard({toolName: 'constructor'});

            expect(screen.getByText('a@b.c')).toBeInTheDocument();
        });
    });
});

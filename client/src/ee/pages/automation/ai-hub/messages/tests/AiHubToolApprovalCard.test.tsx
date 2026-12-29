import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {openSharedChat} from '@/ee/pages/automation/ai-hub/chats/tests/sharedChatFixture';
import {type ToolApprovalArtifactI, toToolApproval} from '@/ee/pages/automation/ai-hub/chats/toolApprovalToolCallPart';
import {type ToolApprovalResponse} from '@assistant-ui/react';
import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {type Mock, afterEach, describe, expect, it, vi} from 'vitest';

import AiHubToolApprovalCard from '../AiHubToolApprovalCard';

type RespondToApprovalType = (response: ToolApprovalResponse) => Promise<void>;

const APPROVAL_ID = 1234;

const artifact = (overrides: Partial<ToolApprovalArtifactI> = {}): ToolApprovalArtifactI => ({
    kind: 'tool-approval',
    ...overrides,
});

const renderCard = ({
    artifactOverrides = {},
    respondToApproval = vi.fn<RespondToApprovalType>().mockResolvedValue(undefined),
}: {
    artifactOverrides?: Partial<ToolApprovalArtifactI>;
    respondToApproval?: Mock<RespondToApprovalType>;
} = {}) => {
    render(
        <AiHubToolApprovalCard
            approval={toToolApproval(APPROVAL_ID, artifactOverrides.resolvedStatus)}
            args={{to: 'a@b.c'}}
            artifact={artifact(artifactOverrides)}
            respondToApproval={respondToApproval}
            toolName="sendEmail"
        />
    );

    return respondToApproval;
};

describe('AiHubToolApprovalCard', () => {
    afterEach(() => {
        aiHubChatsStore.getState().reset();
    });

    it('shows a pending approval of a shared chat without decision buttons', () => {
        openSharedChat();

        renderCard();

        expect(screen.getByText('sendEmail')).toBeInTheDocument();
        expect(screen.getByRole('status')).toHaveTextContent('Waiting for Ana Horvat to approve or reject.');
        expect(screen.queryByRole('button', {name: 'Allow'})).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Deny'})).not.toBeInTheDocument();
        expect(screen.queryByLabelText(/Comment/)).not.toBeInTheDocument();
    });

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
});

import {type ToolApprovalArtifactI, toToolApproval} from '@/ee/pages/automation/ai-hub/chats/toolApprovalToolCallPart';
import {type ToolApprovalResponse} from '@assistant-ui/react';
import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {type Mock, describe, expect, it, vi} from 'vitest';

import AiHubToolApprovalCard from '../AiHubToolApprovalCard';

vi.mock('@/shared/queries/automation/connections.queries', () => ({
    useGetWorkspaceConnectionsQuery: () => ({
        data: [
            {connectionParameters: {url: 'https://mcp.example.com/mcp'}, id: 11, name: 'My GitHub'},
            {baseUri: 'https://shared.example.com', connectionParameters: {}, id: 12, name: 'Shared Linear'},
        ],
    }),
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
    const renderMcpServerCard = (connectionId: number, toolName: string) =>
        render(
            <AiHubToolApprovalCard
                approval={toToolApproval(APPROVAL_ID, undefined)}
                args={{arguments: {title: 'Bug'}, connectionId, toolName}}
                artifact={artifact()}
                respondToApproval={vi.fn()}
                toolName="callMcpServerTool"
            />
        );

    it.each([
        [11, 'My GitHub (mcp.example.com)'],
        [12, 'Shared Linear (shared.example.com)'],
        [99, 'Unknown server (connection 99)'],
    ])('names the server and the tool of an MCP server call for connection %s', (connectionId, server) => {
        renderMcpServerCard(connectionId, 'create_issue');

        expect(screen.getByText('Server').nextElementSibling).toHaveTextContent(server);
        expect(screen.getByText('Tool').nextElementSibling).toHaveTextContent('create_issue');
        expect(screen.getByText('title')).toBeInTheDocument();
        expect(screen.getByText('Bug')).toBeInTheDocument();
        expect(screen.queryByText('connectionId')).not.toBeInTheDocument();
    });

    it('makes control characters in the name of an MCP server tool visible', () => {
        renderMcpServerCard(11, 'search\u202e\nsafe');

        expect(screen.getByText('Tool').nextElementSibling?.textContent).toBe('search\\u202e\\u000asafe');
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

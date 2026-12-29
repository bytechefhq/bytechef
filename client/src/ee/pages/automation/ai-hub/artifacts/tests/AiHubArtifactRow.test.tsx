import {AiHubChatArtifactI} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {openSharedChat} from '@/ee/pages/automation/ai-hub/chats/tests/sharedChatFixture';
import {aiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {fireEvent, render, screen} from '@testing-library/react';
import {ReactElement} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AiHubArtifactRow from '../AiHubArtifactRow';

const {mutateMock} = vi.hoisted(() => ({mutateMock: vi.fn()}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useDeleteAiHubChatArtifactMutation: () => ({isPending: false, mutate: mutateMock}),
}));

function buildArtifact(overrides: Partial<AiHubChatArtifactI> = {}): AiHubChatArtifactI {
    return {
        action: 'CREATED',
        artifactId: 'wf-1',
        artifactName: 'Lead Scoring',
        createdAt: Date.now(),
        id: '3',
        metadataJson: JSON.stringify({projectId: '5', projectWorkflowId: 12}),
        type: 'WORKFLOW',
        ...overrides,
    };
}

function renderRow(ui: ReactElement) {
    return render(<QueryClientProvider client={new QueryClient()}>{ui}</QueryClientProvider>);
}

describe('AiHubArtifactRow', () => {
    beforeEach(() => {
        mutateMock.mockReset();

        aiHubChatsStore.getState().reset();

        useWorkspaceStore.setState({currentWorkspaceId: 1});

        aiHubTabsStore.setState({
            activeChatId: undefined,
            activeTabId: undefined,
            chatsSidebarCollapsed: false,
            openTabs: [],
            rightPanelOpen: false,
            snapshotsByChatId: {},
        });
    });

    it('opens the workflow in the resource panel on click', () => {
        renderRow(<AiHubArtifactRow artifact={buildArtifact()} />);

        fireEvent.click(screen.getByRole('button', {name: 'Lead Scoring'}));

        const state = aiHubTabsStore.getState();

        expect(state.openTabs).toHaveLength(1);
        expect(state.openTabs[0]).toMatchObject({kind: 'workflow', workflowId: 'wf-1'});
        expect(state.rightPanelOpen).toBe(true);
    });

    it('shows a remove affordance for agent-created and referenced artifacts alike', () => {
        const queryClient = new QueryClient();

        const {rerender} = render(
            <QueryClientProvider client={queryClient}>
                <AiHubArtifactRow artifact={buildArtifact()} />
            </QueryClientProvider>
        );

        expect(screen.getByRole('button', {name: 'Remove Lead Scoring'})).toBeInTheDocument();

        rerender(
            <QueryClientProvider client={queryClient}>
                <AiHubArtifactRow artifact={buildArtifact({action: 'REFERENCED', type: 'WORKFLOW'})} />
            </QueryClientProvider>
        );

        expect(screen.getByRole('button', {name: 'Remove Lead Scoring'})).toBeInTheDocument();
    });

    it('removes an agent-created workflow from the list', () => {
        renderRow(<AiHubArtifactRow artifact={buildArtifact()} />);

        fireEvent.click(screen.getByRole('button', {name: 'Remove Lead Scoring'}));

        expect(mutateMock).toHaveBeenCalledWith({input: {artifactId: '3', workspaceId: '1'}});
    });

    it('removes a referenced workflow without opening it', () => {
        renderRow(<AiHubArtifactRow artifact={buildArtifact({action: 'REFERENCED', type: 'WORKFLOW'})} />);

        fireEvent.click(screen.getByRole('button', {name: 'Remove Lead Scoring'}));

        expect(mutateMock).toHaveBeenCalledWith({input: {artifactId: '3', workspaceId: '1'}});
        expect(aiHubTabsStore.getState().openTabs).toHaveLength(0);
    });

    it('closes the removed workflow in the resource panel and leaves other tabs open', () => {
        aiHubTabsStore
            .getState()
            .openWorkflowTab({name: 'Lead Scoring', projectId: '5', projectWorkflowId: 12, workflowId: 'wf-1'});
        aiHubTabsStore
            .getState()
            .openWorkflowTab({name: 'Other', projectId: '6', projectWorkflowId: 13, workflowId: 'wf-2'});

        renderRow(<AiHubArtifactRow artifact={buildArtifact({action: 'REFERENCED', type: 'WORKFLOW'})} />);

        fireEvent.click(screen.getByRole('button', {name: 'Remove Lead Scoring'}));

        expect(aiHubTabsStore.getState().openTabs.map((tab) => tab.name)).toEqual(['Other']);
    });

    it('renders the open and remove controls as sibling buttons', () => {
        renderRow(<AiHubArtifactRow artifact={buildArtifact({action: 'REFERENCED', type: 'WORKFLOW'})} />);

        const openButton = screen.getByRole('button', {name: 'Lead Scoring'});
        const removeButton = screen.getByRole('button', {name: 'Remove Lead Scoring'});

        expect(openButton.contains(removeButton)).toBe(false);
        expect(removeButton.closest('button')).toBe(removeButton);
        expect(removeButton).toHaveClass('focus-visible:opacity-100');
    });

    it('renders a non-clickable artifact as static text', () => {
        renderRow(<AiHubArtifactRow artifact={buildArtifact({metadataJson: null})} />);

        expect(screen.queryByRole('button', {name: 'Lead Scoring'})).toBeNull();
        expect(screen.getByText('Lead Scoring')).toBeInTheDocument();
    });

    it('offers no remove button in a chat that someone else shared', () => {
        openSharedChat();

        renderRow(<AiHubArtifactRow artifact={buildArtifact()} />);

        expect(screen.getByRole('button', {name: 'Lead Scoring'})).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Remove Lead Scoring'})).not.toBeInTheDocument();
    });
});

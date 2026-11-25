import {AiHubChatArtifactI} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import useAiHubSettingsStore from '@/ee/pages/automation/ai-hub/stores/useAiHubSettingsStore';
import {aiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {AiHubChatKind} from '@/shared/middleware/graphql';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {fireEvent, render, screen} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AiHubArtifactsCard from '../AiHubArtifactsCard';

const {currentChatKindRef, mockUseAiHubChatArtifactsQuery} = vi.hoisted(() => ({
    currentChatKindRef: {current: 'STANDARD' as string},
    mockUseAiHubChatArtifactsQuery: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useAiHubChatArtifactsByAiHubChatQuery: (
        _variables: unknown,
        options: {
            enabled: boolean;
            select: (data: {aiHubChatArtifactsByAiHubChat: AiHubChatArtifactI[]}) => AiHubChatArtifactI[];
        }
    ) => {
        const result = mockUseAiHubChatArtifactsQuery(options);

        return {data: result.data ? options.select({aiHubChatArtifactsByAiHubChat: result.data}) : undefined};
    },
    useDeleteAiHubChatArtifactMutation: () => ({isPending: false, mutate: vi.fn()}),
}));

vi.mock('@/ee/pages/automation/ai-hub/chats/hooks/useCurrentAiHubChat', () => ({
    default: () => ({id: 7, kind: currentChatKindRef.current}),
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: {currentWorkspaceId: number}) => unknown) =>
        selector({currentWorkspaceId: 1}),
}));

const buildArtifact = (overrides: Partial<AiHubChatArtifactI>): AiHubChatArtifactI => ({
    action: 'CREATED',
    artifactId: 'wf-1',
    artifactName: 'Workflow',
    createdAt: Date.parse('2026-10-18T00:00:00Z'),
    id: '1',
    metadataJson: JSON.stringify({projectId: '5', projectWorkflowId: 12}),
    type: 'WORKFLOW',
    ...overrides,
});

const WORKFLOW_ARTIFACTS: AiHubChatArtifactI[] = [
    buildArtifact({action: 'CREATED', artifactId: 'wf-1', artifactName: 'Created Flow', id: '1', type: 'WORKFLOW'}),
    buildArtifact({
        action: 'UPDATED',
        artifactId: 'wf-2',
        artifactName: 'Updated Flow',
        id: '2',
        metadataJson: JSON.stringify({projectId: '6', projectWorkflowId: 13}),
        type: 'WORKFLOW',
    }),
    buildArtifact({
        action: 'REFERENCED',
        artifactId: 'wf-3',
        artifactName: 'Referenced Flow',
        id: '3',
        metadataJson: JSON.stringify({projectId: '7', projectWorkflowId: 14}),
        type: 'WORKFLOW',
    }),
];

const renderCard = () =>
    render(
        <QueryClientProvider client={new QueryClient()}>
            <AiHubArtifactsCard />
        </QueryClientProvider>
    );

describe('AiHubArtifactsCard', () => {
    beforeEach(() => {
        currentChatKindRef.current = AiHubChatKind.Standard;
        mockUseAiHubChatArtifactsQuery.mockReturnValue({data: WORKFLOW_ARTIFACTS});

        aiHubChatsStore.setState({currentChatId: 7});
        useAiHubSettingsStore.setState({artifactsCardCollapsed: false, artifactsCardHidden: false});
        aiHubTabsStore.setState({
            activeChatId: 7,
            activeTabId: undefined,
            openTabs: [],
            rightPanelOpen: false,
            snapshotsByChatId: {},
        });
    });

    it('lists the created, updated and referenced workflow rows of the active chat', () => {
        renderCard();

        expect(screen.getByText('Artifacts')).toBeInTheDocument();
        expect(screen.getByText('3')).toBeInTheDocument();
        expect(screen.getByText('Created Flow')).toBeInTheDocument();
        expect(screen.getByText('Updated Flow')).toBeInTheDocument();
        expect(screen.getByText('Referenced Flow')).toBeInTheDocument();
    });

    it('opens the workflow tab when a row is clicked', () => {
        renderCard();

        fireEvent.click(screen.getByRole('button', {name: /Updated Flow/}));

        const state = aiHubTabsStore.getState();

        expect(state.openTabs).toEqual([
            expect.objectContaining({
                name: 'Updated Flow',
                projectId: '6',
                projectWorkflowId: 13,
                workflowId: 'wf-2',
            }),
        ]);
        expect(state.activeTabId).toBe(state.openTabs[0]!.id);
        expect(state.rightPanelOpen).toBe(true);
    });

    it('collapses to its header', () => {
        renderCard();

        fireEvent.click(screen.getByRole('button', {name: /Artifacts/}));

        expect(screen.queryByText('Created Flow')).toBeNull();
        expect(useAiHubSettingsStore.getState().artifactsCardCollapsed).toBe(true);
    });

    it('renders nothing while hidden from the header', () => {
        useAiHubSettingsStore.setState({artifactsCardHidden: true});

        const {container} = renderCard();

        expect(container).toBeEmptyDOMElement();
    });

    it('renders nothing while the resource panel is open', () => {
        aiHubTabsStore.setState({rightPanelOpen: true});

        const {container} = renderCard();

        expect(container).toBeEmptyDOMElement();
    });

    it('renders nothing when the chat has no artifacts', () => {
        mockUseAiHubChatArtifactsQuery.mockReturnValue({data: []});

        const {container} = renderCard();

        expect(container).toBeEmptyDOMElement();
    });

    it('renders nothing on the home view, where no chat is active', () => {
        aiHubChatsStore.setState({currentChatId: undefined});

        const {container} = renderCard();

        expect(container).toBeEmptyDOMElement();
    });

    it('renders nothing and does not load artifacts for a workflow chat', () => {
        currentChatKindRef.current = AiHubChatKind.WorkflowChat;

        const {container} = renderCard();

        expect(container).toBeEmptyDOMElement();
        expect(mockUseAiHubChatArtifactsQuery).toHaveBeenLastCalledWith(expect.objectContaining({enabled: false}));
    });
});

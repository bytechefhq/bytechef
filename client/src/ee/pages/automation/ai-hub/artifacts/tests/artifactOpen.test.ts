import {AiHubChatArtifactI} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {aiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {beforeEach, describe, expect, it} from 'vitest';

import {handleArtifactQuickOpen, isArtifactClickable, isArtifactRemovable} from '../artifactOpen';

function buildArtifact(overrides: Partial<AiHubChatArtifactI> = {}): AiHubChatArtifactI {
    return {
        action: 'CREATED',
        artifactId: 'wf-1',
        artifactName: 'Lead Scoring',
        createdAt: Date.now(),
        id: '1',
        metadataJson: JSON.stringify({projectId: '5', projectWorkflowId: 12}),
        type: 'WORKFLOW',
        ...overrides,
    };
}

describe('artifactOpen', () => {
    beforeEach(() => {
        aiHubTabsStore.setState({
            activeChatId: undefined,
            activeTabId: undefined,
            chatsSidebarCollapsed: false,
            openTabs: [],
            rightPanelOpen: false,
            snapshotsByChatId: {},
        });
    });

    it.each(['CREATED', 'UPDATED', 'REFERENCED'] as const)(
        'opens a workflow tab for a %s workflow artifact from its metadata',
        (action) => {
            handleArtifactQuickOpen(buildArtifact({action}));

            const state = aiHubTabsStore.getState();

            expect(state.openTabs).toHaveLength(1);
            expect(state.openTabs[0]).toMatchObject({
                name: 'Lead Scoring',
                projectId: '5',
                projectWorkflowId: 12,
                workflowId: 'wf-1',
            });
            expect(state.rightPanelOpen).toBe(true);
        }
    );

    it('does nothing for a workflow artifact without a projectId', () => {
        handleArtifactQuickOpen(buildArtifact({metadataJson: null}));

        expect(aiHubTabsStore.getState().openTabs).toHaveLength(0);
    });

    it('does nothing for a non-workflow kind', () => {
        handleArtifactQuickOpen(buildArtifact({action: 'CREATED', type: 'FILE'}));

        expect(aiHubTabsStore.getState().openTabs).toHaveLength(0);
    });

    it('treats unparseable metadata as missing', () => {
        expect(isArtifactClickable(buildArtifact({metadataJson: '{not json'}))).toBe(false);
    });

    it('is clickable only for a workflow kind that carries a projectId', () => {
        expect(isArtifactClickable(buildArtifact())).toBe(true);
        expect(isArtifactClickable(buildArtifact({action: 'REFERENCED', type: 'WORKFLOW'}))).toBe(true);
        expect(isArtifactClickable(buildArtifact({metadataJson: null}))).toBe(false);
        expect(isArtifactClickable(buildArtifact({action: 'CREATED', type: 'FILE'}))).toBe(false);
    });

    it('is removable only for a REFERENCED action', () => {
        expect(isArtifactRemovable(buildArtifact({action: 'REFERENCED', type: 'WORKFLOW'}))).toBe(true);
        expect(isArtifactRemovable(buildArtifact({action: 'CREATED', type: 'WORKFLOW'}))).toBe(false);
        expect(isArtifactRemovable(buildArtifact({action: 'UPDATED', type: 'WORKFLOW'}))).toBe(false);
    });
});

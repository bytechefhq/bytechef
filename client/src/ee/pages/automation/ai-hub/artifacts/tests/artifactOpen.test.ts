import {AiHubChatArtifactI} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {aiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import {closeArtifactTab, handleArtifactQuickOpen, isArtifactClickable} from '../artifactOpen';

const hoisted = vi.hoisted(() => ({
    getProject: vi.fn(),
}));

vi.mock('@/shared/middleware/automation/configuration', () => ({
    ProjectApi: class {
        getProject = hoisted.getProject;
    },
}));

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

    it('opens an AI Agent tab for a referenced AI_AGENT artifact', () => {
        handleArtifactQuickOpen(
            buildArtifact({
                action: 'REFERENCED',
                artifactId: '42',
                artifactName: 'Support Agent',
                metadataJson: null,
                type: 'AI_AGENT',
            })
        );

        const state = aiHubTabsStore.getState();

        expect(state.openTabs).toHaveLength(1);
        expect(state.openTabs[0]).toMatchObject({aiAgentId: '42', kind: 'aiAgent', name: 'Support Agent'});
    });

    it('opens a custom component tab for a referenced CUSTOM_COMPONENT artifact', () => {
        handleArtifactQuickOpen(
            buildArtifact({
                action: 'REFERENCED',
                artifactId: '9',
                artifactName: 'My Component',
                metadataJson: null,
                type: 'CUSTOM_COMPONENT',
            })
        );

        expect(aiHubTabsStore.getState().openTabs[0]).toMatchObject({
            customComponentId: '9',
            kind: 'customComponent',
            name: 'My Component',
        });
    });

    it('opens a code workflow tab with the project language for a referenced CODE_WORKFLOW artifact', async () => {
        hoisted.getProject.mockResolvedValue({codeWorkflowLanguage: 'PYTHON'});

        handleArtifactQuickOpen(
            buildArtifact({
                action: 'REFERENCED',
                artifactId: '11',
                artifactName: 'My Code Workflow',
                metadataJson: null,
                type: 'CODE_WORKFLOW',
            })
        );

        await vi.waitFor(() => expect(aiHubTabsStore.getState().openTabs).toHaveLength(1));

        expect(hoisted.getProject).toHaveBeenCalledWith({id: 11});
        expect(aiHubTabsStore.getState().openTabs[0]).toMatchObject({
            kind: 'codeWorkflow',
            language: 'PYTHON',
            name: 'My Code Workflow',
            projectId: '11',
        });
    });

    it('is clickable for the custom component and code workflow references', () => {
        const customComponentArtifact = buildArtifact({
            action: 'REFERENCED',
            metadataJson: null,
            type: 'CUSTOM_COMPONENT',
        });
        const codeWorkflowArtifact = buildArtifact({
            action: 'REFERENCED',
            metadataJson: null,
            type: 'CODE_WORKFLOW',
        });

        expect(isArtifactClickable(customComponentArtifact)).toBe(true);
        expect(isArtifactClickable(codeWorkflowArtifact)).toBe(true);
    });

    it('opens a data table tab in the environment the artifact was recorded in', () => {
        handleArtifactQuickOpen(
            buildArtifact({
                action: 'UPDATED',
                artifactId: '5',
                artifactName: 'orders',
                metadataJson: JSON.stringify({environmentId: 2}),
                type: 'DATA_TABLE',
            })
        );

        expect(aiHubTabsStore.getState().openTabs[0]).toMatchObject({
            dataTableId: '5',
            environmentId: 2,
            kind: 'dataTable',
            name: 'orders',
        });
    });

    it('is clickable for a data table artifact only when it carries an environment', () => {
        expect(
            isArtifactClickable(buildArtifact({metadataJson: JSON.stringify({environmentId: 2}), type: 'DATA_TABLE'}))
        ).toBe(true);
        expect(isArtifactClickable(buildArtifact({metadataJson: null, type: 'DATA_TABLE'}))).toBe(false);
    });

    it('does nothing for a workflow artifact without a projectId', () => {
        handleArtifactQuickOpen(buildArtifact({metadataJson: null}));

        expect(aiHubTabsStore.getState().openTabs).toHaveLength(0);
    });

    it.each([
        ['A2A_SERVER', 'a2aServer'],
        ['API_COLLECTION', 'apiCollection'],
        ['BINARY_FILE', 'file'],
        ['DATA_SYNC', 'dataSync'],
        ['FILE', 'file'],
        ['KNOWLEDGE_BASE', 'knowledgeBase'],
        ['MCP_SERVER', 'mcpServer'],
        ['PROJECT_DEPLOYMENT', 'projectDeployment'],
        ['WORKFLOW_EXECUTION', 'workflowExecution'],
    ])('opens and closes the tab of a %s artifact', (type, kind) => {
        const artifact = buildArtifact({artifactId: '9', artifactName: 'Orders', metadataJson: null, type});

        expect(isArtifactClickable(artifact)).toBe(true);

        handleArtifactQuickOpen(artifact);

        expect(aiHubTabsStore.getState().openTabs).toEqual([
            expect.objectContaining({excludedFromContext: true, kind, name: 'Orders', resourceId: '9'}),
        ]);

        closeArtifactTab(artifact);

        expect(aiHubTabsStore.getState().openTabs).toHaveLength(0);
    });

    it('does nothing for a type that has no tab', () => {
        handleArtifactQuickOpen(buildArtifact({action: 'CREATED', type: 'PROJECT'}));

        expect(aiHubTabsStore.getState().openTabs).toHaveLength(0);
    });

    it('treats unparseable metadata as missing', () => {
        expect(isArtifactClickable(buildArtifact({metadataJson: '{not json'}))).toBe(false);
    });

    it('is clickable only for a workflow artifact that carries a projectId', () => {
        expect(isArtifactClickable(buildArtifact())).toBe(true);
        expect(isArtifactClickable(buildArtifact({action: 'REFERENCED', type: 'WORKFLOW'}))).toBe(true);
        expect(isArtifactClickable(buildArtifact({metadataJson: null}))).toBe(false);
        expect(isArtifactClickable(buildArtifact({action: 'CREATED', type: 'PROJECT'}))).toBe(false);
    });

    it('is clickable for a referenced AI_AGENT artifact', () => {
        const aiAgentArtifact = buildArtifact({
            action: 'REFERENCED',
            artifactId: '42',
            metadataJson: null,
            type: 'AI_AGENT',
        });

        expect(isArtifactClickable(aiAgentArtifact)).toBe(true);
    });
});

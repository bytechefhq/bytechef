import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {aiHubComposerStore} from '@/ee/pages/automation/ai-hub/composer/stores/useAiHubComposerStore';
import {aiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {fireEvent, render, screen} from '@testing-library/react';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AiHubComposer from '../AiHubComposer';

import type {ResourcePickerSelectionType} from '@/ee/pages/automation/ai-hub/resource-picker/ResourcePickerMenu';

vi.mock('@/ee/pages/automation/ai-hub/resource-picker/ResourcePickerMenu', () => ({
    default: ({
        onSelect,
        trigger,
    }: {
        onSelect: (selection: ResourcePickerSelectionType) => void;
        trigger: ReactNode;
    }) => (
        <div data-testid="resource-picker-menu">
            {trigger}

            <button onClick={() => onSelect({id: '42', kind: 'aiAgent', name: 'Support Agent'})} type="button">
                Pick agent
            </button>
        </div>
    ),
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: vi.fn(() => 1),
}));

const renderComposer = () =>
    render(
        <TooltipProvider>
            <AiHubComposer />
        </TooltipProvider>
    );

describe('AiHubComposer', () => {
    beforeEach(() => {
        aiHubComposerStore.setState({resourcePickerOpen: false});
        aiHubTabsStore.getState().reset();
    });

    it('opens the agent tab when an AI Agent is picked', () => {
        renderComposer();

        fireEvent.click(screen.getByText('Pick agent'));

        const {activeTabId, openTabs} = aiHubTabsStore.getState();

        expect(openTabs).toHaveLength(1);
        expect(openTabs[0]).toMatchObject({aiAgentId: '42', kind: 'aiAgent', name: 'Support Agent'});
        expect(activeTabId).toBe(openTabs[0].id);
    });

    it('renders the "Add resources" trigger button', () => {
        renderComposer();

        expect(screen.getByRole('button', {name: /add resources/i})).toBeInTheDocument();
    });

    it('shows no count badge when no workflow tab is open', () => {
        renderComposer();

        expect(screen.getByRole('button', {name: /add resources/i})).toHaveTextContent('');
    });

    it('shows the open workflow tab count on the trigger button', () => {
        aiHubTabsStore
            .getState()
            .openWorkflowTab({name: 'Lead Sync', projectId: '1', projectWorkflowId: 1, workflowId: 'wf-1'});
        aiHubTabsStore
            .getState()
            .openWorkflowTab({name: 'Invoice Sync', projectId: '2', projectWorkflowId: 2, workflowId: 'wf-2'});

        renderComposer();

        expect(screen.getByRole('button', {name: /add resources/i})).toHaveTextContent('2');
    });
});

import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {aiHubComposerStore} from '@/ee/pages/automation/ai-hub/composer/stores/useAiHubComposerStore';
import {aiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {render, screen} from '@testing-library/react';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AiHubComposer from '../AiHubComposer';

vi.mock('@/ee/pages/automation/ai-hub/resource-picker/ResourcePickerMenu', () => ({
    default: ({trigger}: {trigger: ReactNode}) => <div data-testid="resource-picker-menu">{trigger}</div>,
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

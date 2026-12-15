import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {aiHubComposerStore} from '@/ee/pages/automation/ai-hub/composer/stores/useAiHubComposerStore';
import {type ResourcePickerSelectionType} from '@/ee/pages/automation/ai-hub/resource-picker/ResourcePickerMenu';
import {AI_HUB_RESOURCE_KINDS} from '@/ee/pages/automation/ai-hub/resources/aiHubResources';
import {aiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {act, render, waitFor} from '@testing-library/react';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AiHubComposer from '../AiHubComposer';

const {resourcePickerOnSelectRef, resourcePickerOpenRef, resourcePickerWorkspaceIdRef} = vi.hoisted(() => ({
    resourcePickerOnSelectRef: {current: null as ((selection: ResourcePickerSelectionType) => void) | null},
    resourcePickerOpenRef: {current: undefined as boolean | undefined},
    resourcePickerWorkspaceIdRef: {current: undefined as number | undefined},
}));

vi.mock('@/ee/pages/automation/ai-hub/resource-picker/ResourcePickerMenu', () => ({
    default: ({
        onSelect,
        open,
        trigger,
        workspaceId,
    }: {
        onSelect: (selection: ResourcePickerSelectionType) => void;
        open?: boolean;
        trigger: ReactNode;
        workspaceId: number;
    }) => {
        resourcePickerOnSelectRef.current = onSelect;
        resourcePickerOpenRef.current = open;
        resourcePickerWorkspaceIdRef.current = workspaceId;

        return <div data-testid="resource-picker-menu">{trigger}</div>;
    },
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: vi.fn(() => 5),
}));

const LEAD_SYNC: ResourcePickerSelectionType = {
    id: 'wf-3',
    kind: 'workflow',
    name: 'Lead Sync',
    projectId: 'project-9',
    projectWorkflowId: 42,
};

const renderComposer = () =>
    render(
        <TooltipProvider>
            <AiHubComposer />
        </TooltipProvider>
    );

const select = (selection: ResourcePickerSelectionType) => {
    act(() => {
        resourcePickerOnSelectRef.current!(selection);
    });
};

beforeEach(() => {
    aiHubComposerStore.setState({resourcePickerOpen: false});
    aiHubTabsStore.getState().reset();

    resourcePickerOnSelectRef.current = null;
    resourcePickerOpenRef.current = undefined;
    resourcePickerWorkspaceIdRef.current = undefined;
});

describe('AiHubComposer ResourcePickerMenu wiring', () => {
    it('passes the current workspace to the picker', () => {
        renderComposer();

        expect(resourcePickerWorkspaceIdRef.current).toBe(5);
    });

    it('opens a workflow pick as a workflow tab', () => {
        renderComposer();

        select(LEAD_SYNC);

        const {openTabs, rightPanelOpen} = aiHubTabsStore.getState();

        expect(openTabs).toHaveLength(1);
        expect(openTabs[0]).toMatchObject({
            name: 'Lead Sync',
            projectId: 'project-9',
            projectWorkflowId: 42,
            workflowId: 'wf-3',
        });
        expect(rightPanelOpen).toBe(true);
    });

    it.each(AI_HUB_RESOURCE_KINDS)('opens a picked %s in its own tab', (kind) => {
        renderComposer();

        select({id: '9', kind, name: 'Orders'});

        const {openTabs, rightPanelOpen} = aiHubTabsStore.getState();

        expect(openTabs).toHaveLength(1);
        expect(openTabs[0]).toMatchObject({kind, name: 'Orders', resourceId: '9'});
        expect(rightPanelOpen).toBe(true);
    });

    it('re-points the project tab when another workflow of the same project is picked', () => {
        renderComposer();

        select(LEAD_SYNC);
        select({...LEAD_SYNC, id: 'wf-4', name: 'Lead Cleanup', projectWorkflowId: 43});

        const {openTabs} = aiHubTabsStore.getState();

        expect(openTabs).toHaveLength(1);
        expect(openTabs[0]).toMatchObject({workflowId: 'wf-4'});
    });

    it('passes the store-held picker open flag down to ResourcePickerMenu', async () => {
        renderComposer();

        expect(resourcePickerOpenRef.current).toBe(false);

        act(() => {
            aiHubComposerStore.getState().setResourcePickerOpen(true);
        });

        await waitFor(() => {
            expect(resourcePickerOpenRef.current).toBe(true);
        });
    });
});

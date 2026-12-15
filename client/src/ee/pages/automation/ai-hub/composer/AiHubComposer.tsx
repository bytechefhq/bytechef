import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {useAiHubComposerStore} from '@/ee/pages/automation/ai-hub/composer/stores/useAiHubComposerStore';
import ResourcePickerMenu, {
    ResourcePickerSelectionType,
} from '@/ee/pages/automation/ai-hub/resource-picker/ResourcePickerMenu';
import {aiHubTabsStore, useAiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {PlusIcon} from 'lucide-react';

const AiHubComposer = () => {
    const resourcePickerOpen = useAiHubComposerStore((state) => state.resourcePickerOpen);
    const setResourcePickerOpen = useAiHubComposerStore((state) => state.setResourcePickerOpen);
    const openTabCount = useAiHubTabsStore((state) => state.openTabs.length);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const handleResourceSelect = (selection: ResourcePickerSelectionType) => {
        if (selection.kind === 'aiAgent') {
            aiHubTabsStore.getState().openAiAgentTab({aiAgentId: selection.id, name: selection.name});

            return;
        }

        if (selection.kind !== 'workflow') {
            aiHubTabsStore
                .getState()
                .openResourceTab({kind: selection.kind, name: selection.name, resourceId: selection.id});

            return;
        }

        aiHubTabsStore.getState().openWorkflowTab({
            name: selection.name,
            projectId: selection.projectId,
            projectWorkflowId: selection.projectWorkflowId,
            workflowId: selection.id,
        });
    };

    return (
        <Tooltip>
            <ResourcePickerMenu
                onOpenChange={setResourcePickerOpen}
                onSelect={handleResourceSelect}
                open={resourcePickerOpen}
                trigger={
                    <TooltipTrigger asChild>
                        <button
                            aria-label="Add resources"
                            className="flex h-7 min-w-7 items-center justify-center gap-1 rounded-full px-1.5 text-muted-foreground hover:bg-accent hover:text-foreground"
                            type="button"
                        >
                            <PlusIcon className="size-4" />

                            {openTabCount > 0 && <span className="text-xs tabular-nums">{openTabCount}</span>}
                        </button>
                    </TooltipTrigger>
                }
                workspaceId={currentWorkspaceId ?? 0}
            />

            <TooltipContent side="bottom">Add resources and choose tools</TooltipContent>
        </Tooltip>
    );
};

export default AiHubComposer;

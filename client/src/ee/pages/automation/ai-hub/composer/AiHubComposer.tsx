import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {useAiHubComposerStore} from '@/ee/pages/automation/ai-hub/composer/stores/useAiHubComposerStore';
import ResourcePickerMenu from '@/ee/pages/automation/ai-hub/resource-picker/ResourcePickerMenu';
import openPickedResource from '@/ee/pages/automation/ai-hub/resource-picker/openPickedResource';
import {useAiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {PlusIcon} from 'lucide-react';

const AiHubComposer = () => {
    const resourcePickerOpen = useAiHubComposerStore((state) => state.resourcePickerOpen);
    const setResourcePickerOpen = useAiHubComposerStore((state) => state.setResourcePickerOpen);
    const openTabCount = useAiHubTabsStore((state) => state.openTabs.length);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    return (
        <Tooltip>
            <ResourcePickerMenu
                onOpenChange={setResourcePickerOpen}
                onSelect={openPickedResource}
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

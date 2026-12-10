import {
    REFERENCED_RESOURCE_KIND_LABELS,
    toReferencedResources,
} from '@/ee/pages/automation/ai-hub/messages/referencedResources';
import {useAuiState} from '@assistant-ui/react';
import {FC, useMemo} from 'react';

const AiHubMessageResources: FC = () => {
    const referencedResourcesValue = useAuiState((state) => state.message.metadata?.custom?.referencedResources);

    const referencedResources = useMemo(
        () => toReferencedResources(referencedResourcesValue),
        [referencedResourcesValue]
    );

    if (referencedResources.length === 0) {
        return null;
    }

    return (
        <div className="flex max-w-full flex-wrap justify-end gap-1.5" data-testid="message-resources">
            {referencedResources.map((resource) => (
                <div
                    className="flex max-w-80 min-w-0 items-center gap-1 rounded-md bg-muted/60 px-2 py-0.5 text-xs text-muted-foreground"
                    key={`${resource.kind}:${resource.id}`}
                >
                    <span className="shrink-0 font-medium">
                        {REFERENCED_RESOURCE_KIND_LABELS[resource.kind] || resource.kind}:
                    </span>

                    <span className="min-w-0 truncate" title={resource.name}>
                        {resource.name}
                    </span>
                </div>
            ))}
        </div>
    );
};

export default AiHubMessageResources;

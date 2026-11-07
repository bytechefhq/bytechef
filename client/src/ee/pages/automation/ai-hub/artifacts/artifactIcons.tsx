import {BlocksIcon, BotIcon, CodeIcon, TableIcon, WorkflowIcon, WrenchIcon} from 'lucide-react';

import {
    isAiAgentArtifactType,
    isCodeWorkflowArtifactType,
    isCustomComponentArtifactType,
    isDataTableArtifactType,
    isWorkflowArtifactType,
} from './artifactOpen';

export function getArtifactIcon(type: string) {
    if (isAiAgentArtifactType(type)) {
        return <BotIcon className="size-3.5 shrink-0 text-muted-foreground" />;
    }

    if (isCustomComponentArtifactType(type)) {
        return <BlocksIcon className="size-3.5 shrink-0 text-muted-foreground" />;
    }

    if (isCodeWorkflowArtifactType(type)) {
        return <CodeIcon className="size-3.5 shrink-0 text-muted-foreground" />;
    }

    if (isDataTableArtifactType(type)) {
        return <TableIcon className="size-3.5 shrink-0 text-muted-foreground" />;
    }

    if (isWorkflowArtifactType(type)) {
        return <WorkflowIcon className="size-3.5 shrink-0 text-muted-foreground" />;
    }

    return <WrenchIcon className="size-3.5 shrink-0 text-muted-foreground" />;
}

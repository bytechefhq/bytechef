import {BotIcon, TableIcon, WorkflowIcon, WrenchIcon} from 'lucide-react';

import {isAiAgentArtifactType, isDataTableArtifactType, isWorkflowArtifactType} from './artifactOpen';

export function getArtifactIcon(type: string) {
    if (isAiAgentArtifactType(type)) {
        return <BotIcon className="size-3.5 shrink-0 text-muted-foreground" />;
    }

    if (isDataTableArtifactType(type)) {
        return <TableIcon className="size-3.5 shrink-0 text-muted-foreground" />;
    }

    if (isWorkflowArtifactType(type)) {
        return <WorkflowIcon className="size-3.5 shrink-0 text-muted-foreground" />;
    }

    return <WrenchIcon className="size-3.5 shrink-0 text-muted-foreground" />;
}

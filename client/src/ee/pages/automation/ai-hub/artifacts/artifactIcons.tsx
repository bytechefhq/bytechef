import {BotIcon, WorkflowIcon, WrenchIcon} from 'lucide-react';

import {isAiAgentArtifactKind, isWorkflowArtifactKind} from './artifactOpen';

export function getArtifactIcon(kind: string) {
    if (isAiAgentArtifactKind(kind)) {
        return <BotIcon className="size-3.5 shrink-0 text-muted-foreground" />;
    }

    if (isWorkflowArtifactKind(kind)) {
        return <WorkflowIcon className="size-3.5 shrink-0 text-muted-foreground" />;
    }

    return <WrenchIcon className="size-3.5 shrink-0 text-muted-foreground" />;
}

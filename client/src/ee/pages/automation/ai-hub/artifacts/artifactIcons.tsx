import {WorkflowIcon, WrenchIcon} from 'lucide-react';

import {isWorkflowArtifactType} from './artifactOpen';

export function getArtifactIcon(type: string) {
    if (isWorkflowArtifactType(type)) {
        return <WorkflowIcon className="size-3.5 shrink-0 text-muted-foreground" />;
    }

    return <WrenchIcon className="size-3.5 shrink-0 text-muted-foreground" />;
}

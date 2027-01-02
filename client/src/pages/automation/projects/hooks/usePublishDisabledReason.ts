import useEeEdition from '@/shared/edition/useEeEdition';
import {Project} from '@/shared/middleware/automation/configuration';

export default function usePublishDisabledReason(project: Pick<Project, 'projectWorkflowIds' | 'publishable'>) {
    const eeEdition = useEeEdition();

    if (project.publishable ?? !!project.projectWorkflowIds?.length) {
        return undefined;
    }

    return eeEdition
        ? 'Add a workflow or accept an app before publishing the project.'
        : 'Add a workflow before publishing the project.';
}

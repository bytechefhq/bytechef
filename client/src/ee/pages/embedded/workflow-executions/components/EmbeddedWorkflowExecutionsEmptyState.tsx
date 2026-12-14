import EmptyState from '@/components/EmptyState/EmptyState';
import JourneySteps from '@/components/JourneySteps/JourneySteps';
import {EMBEDDED_WORKFLOW_EXECUTIONS_DOCUMENTATION_URL} from '@/ee/pages/embedded/embeddedDocumentationUrls';
import {ActivityIcon} from 'lucide-react';

const WORKFLOW_EXECUTION_STEPS = [
    {id: 'publishIntegration', label: 'Publish an integration', status: 'current' as const},
    {id: 'enableWorkflow', label: 'Enable a workflow for a connected user', status: 'upcoming' as const},
    {id: 'runWorkflow', label: 'Run it', status: 'upcoming' as const},
];

const EmbeddedWorkflowExecutionsEmptyState = () => (
    <EmptyState
        description="Each time an integration or automation workflow runs for a connected user, the run is recorded here with its status, timing and the output of each step."
        docsLink={{href: EMBEDDED_WORKFLOW_EXECUTIONS_DOCUMENTATION_URL, label: 'How executions work'}}
        icon={<ActivityIcon />}
        title="No workflow executions yet"
    >
        <JourneySteps aria-label="Getting started" steps={WORKFLOW_EXECUTION_STEPS} />
    </EmptyState>
);

export default EmbeddedWorkflowExecutionsEmptyState;

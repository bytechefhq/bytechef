import EmptyState from '@/components/EmptyState/EmptyState';
import {APPROVAL_TASKS_DOCUMENTATION_URL} from '@/pages/automation/journey/automationJourneySteps';
import {ClipboardCheckIcon} from 'lucide-react';

const ApprovalTasksEmptyState = () => (
    <EmptyState
        className="h-full"
        description="When a workflow step asks for approval through the Approval Task channel, or asks you because you are on its Who Can Answer list, the request shows up here. Approve or reject it, or fill in its form, and the workflow continues."
        docsLink={{href: APPROVAL_TASKS_DOCUMENTATION_URL, label: 'How approvals work'}}
        icon={<ClipboardCheckIcon />}
        title="No approval tasks yet"
    />
);

export default ApprovalTasksEmptyState;

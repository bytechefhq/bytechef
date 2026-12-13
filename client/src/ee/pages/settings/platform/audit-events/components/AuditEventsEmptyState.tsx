import EmptyState from '@/components/EmptyState/EmptyState';
import {AUDIT_EVENTS_DOCUMENTATION_URL} from '@/pages/settings/settingsDocumentationUrls';
import {ScrollTextIcon} from 'lucide-react';

const AuditEventsEmptyState = () => (
    <EmptyState
        description="Events show up here as soon as they are recorded."
        docsLink={{href: AUDIT_EVENTS_DOCUMENTATION_URL, label: 'How audit events work'}}
        icon={<ScrollTextIcon />}
        title="No audit events yet"
    />
);

export default AuditEventsEmptyState;

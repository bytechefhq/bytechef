import EmptyState from '@/components/EmptyState/EmptyState';
import {IDENTITY_PROVIDERS_DOCUMENTATION_URL} from '@/pages/settings/settingsDocumentationUrls';
import {ShieldCheckIcon} from 'lucide-react';
import {ReactNode} from 'react';

interface IdentityProvidersEmptyStateProps {
    actions: ReactNode;
}

const IdentityProvidersEmptyState = ({actions}: IdentityProvidersEmptyStateProps) => (
    <EmptyState
        actions={actions}
        description="Add an OIDC or SAML identity provider so people can sign in with their company account."
        docsLink={{href: IDENTITY_PROVIDERS_DOCUMENTATION_URL, label: 'How identity providers work'}}
        icon={<ShieldCheckIcon />}
        title="No Identity Providers"
    />
);

export default IdentityProvidersEmptyState;

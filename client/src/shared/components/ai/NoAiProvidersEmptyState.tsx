import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import {AI_PROVIDERS_DOCUMENTATION_URL} from '@/pages/settings/settingsDocumentationUrls';
import {AI_PROVIDERS_LINK_LABEL} from '@/shared/constants';
import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';
import {AI_PROVIDERS_SETTINGS_PATH} from '@/shared/navigation/settingsPaths';
import {BrainCircuitIcon} from 'lucide-react';
import {ReactNode} from 'react';
import {useNavigate} from 'react-router-dom';

interface NoAiProvidersEmptyStateProps {
    children?: ReactNode;
    className?: string;
    description: ReactNode;
    title?: string;
}

const NoAiProvidersEmptyState = ({
    children,
    className,
    description,
    title = 'No AI provider set up',
}: NoAiProvidersEmptyStateProps) => {
    const isTenantAdmin = useIsTenantAdmin();

    const navigate = useNavigate();

    return (
        <EmptyState
            actions={
                isTenantAdmin ? (
                    <Button label={AI_PROVIDERS_LINK_LABEL} onClick={() => void navigate(AI_PROVIDERS_SETTINGS_PATH)} />
                ) : undefined
            }
            className={className}
            description={description}
            docsLink={{href: AI_PROVIDERS_DOCUMENTATION_URL, label: 'How to set up AI providers'}}
            icon={<BrainCircuitIcon />}
            note={isTenantAdmin ? undefined : 'Ask an administrator to set up an AI provider.'}
            title={title}
        >
            {children}
        </EmptyState>
    );
};

export default NoAiProvidersEmptyState;

import PageLoader from '@/components/PageLoader';
import GuardrailsForm from '@/ee/pages/settings/automation/ai/guardrails/components/GuardrailsForm';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useWorkspaceGuardrailsSettingsQuery} from '@/shared/middleware/graphql';

const GuardrailsPanel = () => {
    const workspaceId = useWorkspaceStore((state) => state.currentWorkspaceId)?.toString();

    const {data, error, isLoading} = useWorkspaceGuardrailsSettingsQuery(
        {workspaceId: workspaceId ?? ''},
        {enabled: workspaceId !== undefined}
    );

    return (
        <PageLoader errors={[error]} loading={isLoading || workspaceId === undefined}>
            {data && workspaceId !== undefined && (
                <GuardrailsForm
                    key={workspaceId}
                    savedSettings={data.workspaceGuardrailsSettings}
                    workspaceId={workspaceId}
                />
            )}
        </PageLoader>
    );
};

export default GuardrailsPanel;

import useCustomComponentComposer from '@/ee/pages/settings/platform/custom-components/components/hooks/useCustomComponentComposer';
import CopilotComposer from '@/shared/components/copilot/CopilotComposer';
import CopilotComposerLayout from '@/shared/components/copilot/CopilotComposerLayout';
import {type CopilotSuggestionType} from '@/shared/components/copilot/copilotSuggestions';
import {ContextType, MODE, Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {CUSTOM_COMPONENTS_SETTINGS_PATH} from '@/shared/navigation/settingsPaths';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {Navigate} from 'react-router-dom';

const CUSTOM_COMPONENT_COMPOSER_COPILOT_CONTEXT: ContextType = {
    environmentId: DEVELOPMENT_ENVIRONMENT,
    mode: MODE.BUILD,
    parameters: {},
    source: Source.CUSTOM_COMPONENT,
};

const CUSTOM_COMPONENT_COMPOSER_PLACEHOLDER = 'Describe the component you want to create...';

const CUSTOM_COMPONENT_COMPOSER_SUGGESTIONS: CopilotSuggestionType[] = [
    {
        label: 'with actions and an API key connection',
        prompt: 'Create a component for a REST API with an API key connection and an action that fetches a record by id.',
        title: 'Connect a REST API',
    },
    {
        label: 'that starts a workflow on new records',
        prompt: 'Create a component with a polling trigger that starts a workflow for each new record an API returns.',
        title: 'Add a polling trigger',
    },
    {
        label: 'that AI agents can call',
        prompt: 'Create a component with an action that AI agents can also call as a tool.',
        title: 'Build an AI agent tool',
    },
];

const CustomComponentComposer = () => {
    const copilotEnabled = useApplicationInfoStore((state) => state.ai.copilot.enabled);

    const {handleClose} = useCustomComponentComposer();

    if (!copilotEnabled) {
        return <Navigate replace to={CUSTOM_COMPONENTS_SETTINGS_PATH} />;
    }

    return (
        <CopilotComposerLayout
            backLabel="Back to custom components"
            description="Describe a component and refine it with Copilot."
            onBack={handleClose}
            title="Create Custom Component With AI"
        >
            <div className="flex min-h-0 flex-1 justify-center">
                <CopilotComposer
                    composerPlaceholder={CUSTOM_COMPONENT_COMPOSER_PLACEHOLDER}
                    context={CUSTOM_COMPONENT_COMPOSER_COPILOT_CONTEXT}
                    hidePanelHeader
                    onClose={handleClose}
                    panelClassName="max-w-none"
                    suggestions={CUSTOM_COMPONENT_COMPOSER_SUGGESTIONS}
                />
            </div>
        </CopilotComposerLayout>
    );
};

export default CustomComponentComposer;

import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import useCodeWorkflowHeaderStore from '@/pages/platform/code-workflow/stores/useCodeWorkflowHeaderStore';
import CopilotIconButton from '@/shared/components/copilot/CopilotIconButton';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {SaveIcon, Settings2Icon} from 'lucide-react';
import {useShallow} from 'zustand/react/shallow';

const CodeWorkflowHeaderActions = () => {
    const {onCopilotClick, onSaveClick, onTestConfigurationClick, testConfigurationDisabled} =
        useCodeWorkflowHeaderStore(
            useShallow((state) => ({
                onCopilotClick: state.onCopilotClick,
                onSaveClick: state.onSaveClick,
                onTestConfigurationClick: state.onTestConfigurationClick,
                testConfigurationDisabled: state.testConfigurationDisabled,
            }))
        );

    const copilotEnabled = useApplicationInfoStore((state) => state.ai.copilot.enabled);

    if (!onSaveClick) {
        return null;
    }

    return (
        <div className="flex items-center gap-2">
            {copilotEnabled && onCopilotClick && (
                <CopilotIconButton ariaLabel="Open Copilot panel" onClick={onCopilotClick} />
            )}

            {onTestConfigurationClick && (
                <Tooltip>
                    <TooltipTrigger asChild>
                        <span tabIndex={0}>
                            <Button
                                aria-label="Test Configuration"
                                disabled={testConfigurationDisabled}
                                icon={<Settings2Icon />}
                                onClick={onTestConfigurationClick}
                                size="iconSm"
                                variant="secondary"
                            />
                        </span>
                    </TooltipTrigger>

                    <TooltipContent>
                        {testConfigurationDisabled
                            ? 'Declare a connection or an input in the source to enable test configuration.'
                            : 'Set the workflow test configuration.'}
                    </TooltipContent>
                </Tooltip>
            )}
        </div>
    );
};

export const CodeWorkflowSaveButton = () => {
    const {dirty, onSaveClick, saving} = useCodeWorkflowHeaderStore(
        useShallow((state) => ({
            dirty: state.dirty,
            onSaveClick: state.onSaveClick,
            saving: state.saving,
        }))
    );

    if (!onSaveClick) {
        return null;
    }

    return (
        <Button
            className="rounded-r-none"
            disabled={!dirty || saving}
            icon={<SaveIcon />}
            onClick={onSaveClick}
            size="icon"
        />
    );
};

export default CodeWorkflowHeaderActions;

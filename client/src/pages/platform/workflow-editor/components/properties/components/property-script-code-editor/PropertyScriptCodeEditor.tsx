import Button from '@/components/Button/Button';
import RequiredMark from '@/components/RequiredMark';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Label} from '@/components/ui/label';
import PropertyScriptCodeEditorDialog from '@/pages/platform/workflow-editor/components/properties/components/property-script-code-editor/property-script-code-editor-dialog/PropertyScriptCodeEditorDialog';
import {useWorkflowEditorReadOnly} from '@/pages/platform/workflow-editor/providers/workflowEditorReadOnlyContext';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import {ERROR_MESSAGES} from '@/shared/errorMessages';
import {Workflow} from '@/shared/middleware/platform/configuration';
import {CircleQuestionMarkIcon} from 'lucide-react';
import {ReactNode, forwardRef} from 'react';
import {twMerge} from 'tailwind-merge';
import {useShallow} from 'zustand/shallow';

interface PropertyScriptCodeEditorProps {
    defaultValue?: string;
    description?: string;
    dynamicSwitch?: ReactNode;
    error?: boolean;
    errorMessage?: string;
    formulaSwitch?: ReactNode;
    label?: string;
    language: string;
    leadingIcon?: ReactNode;
    onChange: (value: string | undefined) => void;
    required?: boolean;
    name: string;
    value: string;
    workflow: Workflow;
    workflowNodeName: string;
}

const PropertyScriptCodeEditor = forwardRef<HTMLButtonElement, PropertyScriptCodeEditorProps>(
    (
        {
            defaultValue,
            description,
            dynamicSwitch,
            error,
            errorMessage,
            formulaSwitch,
            label,
            language,
            leadingIcon,
            name,
            onChange,
            required,
            value,
            workflow,
            workflowNodeName,
        },
        ref
    ) => {
        const {setShowPropertyScriptCodeEditorSheet, showPropertyScriptCodeEditorSheet} = useWorkflowEditorStore(
            useShallow((state) => ({
                setShowPropertyScriptCodeEditorSheet: state.setShowPropertyScriptCodeEditorSheet,
                showPropertyScriptCodeEditorSheet: state.showPropertyScriptCodeEditorSheet,
            }))
        );

        const readOnly = useWorkflowEditorReadOnly();

        return (
            <>
                <fieldset className="mb-3 w-full">
                    {label && (
                        <div className="flex items-center">
                            <Label className={twMerge(description && 'mr-1', 'gap-0 leading-normal')} htmlFor={name}>
                                {label}

                                {required && <RequiredMark />}
                            </Label>

                            {description && (
                                <Tooltip>
                                    <TooltipTrigger>
                                        <CircleQuestionMarkIcon className="ml-1 size-4 text-muted-foreground" />
                                    </TooltipTrigger>

                                    <TooltipContent>{description}</TooltipContent>
                                </Tooltip>
                            )}

                            {(dynamicSwitch || formulaSwitch) && (
                                <div className="ml-auto flex items-center gap-1">
                                    {dynamicSwitch}

                                    {formulaSwitch}
                                </div>
                            )}
                        </div>
                    )}

                    <div className={twMerge([label && 'mt-1', leadingIcon && 'relative'])}>
                        <div className={twMerge(leadingIcon && 'relative flex w-full rounded-md')}>
                            {leadingIcon && (
                                <div className="pointer-events-none absolute inset-y-0 left-0 flex items-center rounded-l-md border border-input bg-surface-neutral-secondary px-3">
                                    {leadingIcon}
                                </div>
                            )}

                            {readOnly ? (
                                <span
                                    className="ml-10 inline-flex h-9 flex-1 cursor-pointer items-center justify-center rounded-md rounded-l-none border border-input bg-background px-4 text-sm font-medium hover:bg-surface-neutral-primary-hover"
                                    onClick={() => setShowPropertyScriptCodeEditorSheet(true)}
                                    onKeyDown={(event) => {
                                        if (event.key === 'Enter' || event.key === ' ') {
                                            setShowPropertyScriptCodeEditorSheet(true);
                                        }
                                    }}
                                    role="button"
                                    tabIndex={0}
                                >
                                    View Code
                                </span>
                            ) : (
                                <Button
                                    className="ml-10 flex-1 rounded-l-none"
                                    label="Open Code Editor"
                                    onClick={() => setShowPropertyScriptCodeEditorSheet(true)}
                                    ref={ref}
                                    variant="outline"
                                />
                            )}
                        </div>
                    </div>

                    {error && (
                        <p className="mt-2 text-sm text-destructive" id={`${name}-error`} role="alert">
                            {errorMessage || ERROR_MESSAGES.PROPERTY.FIELD_REQUIRED}
                        </p>
                    )}
                </fieldset>

                {showPropertyScriptCodeEditorSheet && (
                    <PropertyScriptCodeEditorDialog
                        language={language}
                        onChange={onChange}
                        onClose={() => setShowPropertyScriptCodeEditorSheet(false)}
                        value={value || defaultValue}
                        workflow={workflow}
                        workflowNodeName={workflowNodeName}
                    />
                )}
            </>
        );
    }
);

PropertyScriptCodeEditor.displayName = 'PropertyScriptCodeEditor';

export default PropertyScriptCodeEditor;

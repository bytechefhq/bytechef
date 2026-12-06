import CopyButton from '@/components/CopyButton/CopyButton';
import LoadingDots from '@/components/LoadingDots';
import {usePropertyScriptCodeEditorDialogStore} from '@/pages/platform/workflow-editor/components/properties/components/property-script-code-editor/property-script-code-editor-dialog/stores/usePropertyScriptCodeEditorDialogStore';
import JsonView from '@/shared/components/JsonView';
import {RefreshCwIcon} from 'lucide-react';
import {useMemo} from 'react';
import {useShallow} from 'zustand/react/shallow';

const PropertyScriptCodeEditorDialogExecutionOutput = () => {
    const {scriptIsRunning, scriptTestExecution} = usePropertyScriptCodeEditorDialogStore(
        useShallow((state) => ({
            scriptIsRunning: state.scriptIsRunning,
            scriptTestExecution: state.scriptTestExecution,
        }))
    );

    const unwrappedOutput = useMemo(() => {
        if (!scriptTestExecution?.output) {
            return undefined;
        }

        const output = scriptTestExecution.output as Record<string, unknown>;

        const keys = Object.keys(output);

        return keys.length === 1 && keys[0] === 'value' ? output.value : output;
    }, [scriptTestExecution]);

    const copyValue = useMemo(() => {
        if (scriptIsRunning || !scriptTestExecution) {
            return undefined;
        }

        if (scriptTestExecution.output) {
            return typeof unwrappedOutput === 'object' && unwrappedOutput !== null
                ? JSON.stringify(unwrappedOutput, null, 2)
                : String(unwrappedOutput);
        }

        return scriptTestExecution.error?.message;
    }, [scriptIsRunning, scriptTestExecution, unwrappedOutput]);

    const renderContent = () => {
        if (scriptIsRunning) {
            return (
                <div className="flex items-center gap-x-1">
                    <span className="flex animate-spin text-content-neutral-tertiary">
                        <RefreshCwIcon className="size-4" />
                    </span>

                    <span className="text-muted-foreground">Script is running...</span>
                </div>
            );
        }

        if (!scriptTestExecution) {
            return (
                <div className="flex items-center gap-x-1 text-muted-foreground">
                    <span>The script has not yet been executed.</span>
                </div>
            );
        }

        if (scriptTestExecution.output) {
            if (typeof unwrappedOutput === 'object' && unwrappedOutput !== null) {
                return (
                    <JsonView
                        fallback={<LoadingDots />}
                        sortKeys={true}
                        src={unwrappedOutput as object}
                        style={{fontSize: '12px'}}
                    />
                );
            }

            return <pre className="mt-2 text-xs">{String(unwrappedOutput)}</pre>;
        }

        if (scriptTestExecution.error) {
            return (
                <div className="space-y-4">
                    <div className="space-y-2">
                        <div className="font-semibold text-destructive">Error</div>

                        <div>{scriptTestExecution.error.message}</div>
                    </div>
                </div>
            );
        }

        return <span className="text-muted-foreground">No defined output.</span>;
    };

    return (
        <div className="relative size-full">
            <div className="size-full overflow-y-auto p-4 text-sm">{renderContent()}</div>

            {copyValue && (
                <CopyButton
                    className="absolute top-2 right-5 bg-surface-neutral-primary"
                    size="iconSm"
                    tooltip="Copy output"
                    value={copyValue}
                    variant="ghost"
                />
            )}
        </div>
    );
};

export default PropertyScriptCodeEditorDialogExecutionOutput;

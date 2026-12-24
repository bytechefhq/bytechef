import {isExternalTaskRunner} from '@/pages/platform/workflow-editor/components/properties/components/property-script-code-editor/property-script-code-editor-dialog/utils/isExternalTaskRunner';
import {isGraalVmLanguage} from '@/pages/platform/workflow-editor/components/properties/components/property-script-code-editor/property-script-code-editor-dialog/utils/isGraalVmLanguage';
import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {TriangleAlertIcon} from 'lucide-react';
import {useMemo} from 'react';

interface PropertyScriptCodeEditorDialogRightPanelConnectionsDeliveryProps {
    language: string;
}

const PropertyScriptCodeEditorDialogRightPanelConnectionsDelivery = ({
    language,
}: PropertyScriptCodeEditorDialogRightPanelConnectionsDeliveryProps) => {
    const injectConnections = useApplicationInfoStore((state) => state.script.injectConnections);
    const currentNodeParameters = useWorkflowNodeDetailsPanelStore((state) => state.currentNode?.parameters);

    const graalVmLanguage = isGraalVmLanguage(language);

    const externalTaskRunner = useMemo(
        () => isExternalTaskRunner(language, currentNodeParameters),
        [currentNodeParameters, language]
    );

    if (!externalTaskRunner || injectConnections) {
        return null;
    }

    return (
        <div
            className="mb-3 flex gap-2 rounded-md bg-surface-warning-secondary p-3 text-sm text-content-neutral-primary"
            role="alert"
        >
            <TriangleAlertIcon aria-hidden="true" className="mt-0.5 size-4 shrink-0" />

            <p>
                This server does not pass connections to external task runners, so the script will not receive them.
                {graalVmLanguage
                    ? 'Turn on bytechef.script.inject-connections or run the script in the GraalVM task runner.'
                    : 'Turn on bytechef.script.inject-connections.'}
            </p>
        </div>
    );
};

export default PropertyScriptCodeEditorDialogRightPanelConnectionsDelivery;

import {ResizableHandle, ResizablePanel, ResizablePanelGroup} from '@/components/ui/resizable';
import PropertyScriptCodeEditorDialogRightPanelConnections from '@/pages/platform/workflow-editor/components/properties/components/property-script-code-editor/property-script-code-editor-dialog/PropertyScriptCodeEditorDialogRightPanelConnections';
import PropertyScriptCodeEditorDialogRightPanelInput from '@/pages/platform/workflow-editor/components/properties/components/property-script-code-editor/property-script-code-editor-dialog/PropertyScriptCodeEditorDialogRightPanelInput';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import {resolveMainClusterRootName} from '@/pages/platform/workflow-editor/utils/resolveClusterRootId';
import {
    useClusterElementComponentConnectionsQuery,
    useClusterElementScriptInputQuery,
    useWorkflowNodeComponentConnectionsQuery,
    useWorkflowNodeScriptInputQuery,
} from '@/shared/middleware/graphql';
import {Workflow} from '@/shared/middleware/platform/configuration';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useEffect, useMemo} from 'react';
import {useShallow} from 'zustand/react/shallow';

import {usePropertyScriptCodeEditorDialogStore} from './stores/usePropertyScriptCodeEditorDialogStore';

interface PropertyScriptCodeEditorDialogConnectionsSheetRightPanelProps {
    language: string;
    workflow: Workflow;
    workflowNodeName: string;
}

const PropertyScriptCodeEditorDialogRightPanel = ({
    language,
    workflow,
    workflowNodeName,
}: PropertyScriptCodeEditorDialogConnectionsSheetRightPanelProps) => {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentNode = useWorkflowNodeDetailsPanelStore((state) => state.currentNode);
    const rootClusterElementNodeData = useWorkflowEditorStore(useShallow((state) => state.rootClusterElementNodeData));
    const {setComponentConnections, setScriptInput} = usePropertyScriptCodeEditorDialogStore(
        useShallow((state) => ({
            setComponentConnections: state.setComponentConnections,
            setScriptInput: state.setScriptInput,
        }))
    );

    const mainClusterRootName = resolveMainClusterRootName(currentNode, rootClusterElementNodeData);
    const isClusterElement = currentNode?.clusterElementType && mainClusterRootName;

    const {data: clusterElementScriptInputData} = useClusterElementScriptInputQuery(
        {
            clusterElementType: currentNode?.clusterElementType ?? '',
            clusterElementWorkflowNodeName: currentNode?.name ?? '',
            environmentId: currentEnvironmentId!,
            workflowId: workflow.id!,
            workflowNodeName: mainClusterRootName ?? '',
        },
        {
            enabled: !!isClusterElement && currentEnvironmentId != null && !!workflow.id,
        }
    );

    const {data: workflowNodeScriptInputData} = useWorkflowNodeScriptInputQuery(
        {
            environmentId: currentEnvironmentId!,
            workflowId: workflow.id!,
            workflowNodeName,
        },
        {
            enabled: !isClusterElement && currentEnvironmentId != null && !!workflow.id,
        }
    );

    const clusterElementConnectionsQueryEnabled = !!isClusterElement && !!workflow.id;
    const workflowNodeConnectionsQueryEnabled = !isClusterElement && !!workflow.id;

    const {data: clusterElementComponentConnectionsData} = useClusterElementComponentConnectionsQuery(
        {
            clusterElementType: currentNode?.clusterElementType ?? '',
            clusterElementWorkflowNodeName: currentNode?.name ?? '',
            workflowId: workflow.id!,
            workflowNodeName: mainClusterRootName ?? '',
        },
        {
            enabled: clusterElementConnectionsQueryEnabled,
        }
    );

    const {data: workflowNodeComponentConnectionsData} = useWorkflowNodeComponentConnectionsQuery(
        {
            workflowId: workflow.id!,
            workflowNodeName,
        },
        {
            enabled: workflowNodeConnectionsQueryEnabled,
        }
    );

    const input = useMemo(
        () =>
            isClusterElement
                ? (clusterElementScriptInputData?.clusterElementScriptInput ?? {})
                : (workflowNodeScriptInputData?.workflowNodeScriptInput ?? {}),
        [
            clusterElementScriptInputData?.clusterElementScriptInput,
            isClusterElement,
            workflowNodeScriptInputData?.workflowNodeScriptInput,
        ]
    );

    const componentConnections = useMemo(
        () =>
            isClusterElement
                ? (clusterElementComponentConnectionsData?.clusterElementComponentConnections ?? [])
                : (workflowNodeComponentConnectionsData?.workflowNodeComponentConnections ?? []),
        [
            clusterElementComponentConnectionsData?.clusterElementComponentConnections,
            isClusterElement,
            workflowNodeComponentConnectionsData?.workflowNodeComponentConnections,
        ]
    );

    useEffect(() => {
        setComponentConnections(
            componentConnections.map((connection) => ({
                componentName: connection.componentName,
                componentVersion: connection.componentVersion,
                name: connection.key,
            }))
        );
    }, [componentConnections, setComponentConnections]);

    useEffect(() => {
        setScriptInput(input as Record<string, unknown>);
    }, [input, setScriptInput]);

    return (
        <ResizablePanelGroup orientation="vertical">
            <ResizablePanel className="overflow-auto rounded-lg bg-surface-neutral-primary" minSize={120}>
                <PropertyScriptCodeEditorDialogRightPanelInput input={input} />
            </ResizablePanel>

            <ResizableHandle className="bg-transparent aria-[orientation=horizontal]:h-1.5" />

            <ResizablePanel className="overflow-auto rounded-lg bg-surface-neutral-primary" minSize={120}>
                <PropertyScriptCodeEditorDialogRightPanelConnections
                    componentConnections={componentConnections}
                    language={language}
                    workflow={workflow}
                    workflowNodeName={workflowNodeName}
                />
            </ResizablePanel>
        </ResizablePanelGroup>
    );
};

export default PropertyScriptCodeEditorDialogRightPanel;

import McpComponentDialogServerSelectionStep from '@/shared/components/mcp-server/McpComponentDialogServerSelectionStep';
import McpComponentDialogShell, {
    type McpComponentDialogProps,
} from '@/shared/components/mcp-server/McpComponentDialogShell';

import McpComponentDialogComponentSelectionStep from './McpComponentDialogComponentSelectionStep';
import McpComponentDialogToolSelectionStep from './McpComponentDialogToolSelectionStep';
import useMcpComponentDialog from './hooks/useMcpComponentDialog';

const McpComponentDialog = ({
    mcpComponent,
    mcpServerId,
    mode = 'components',
    onOpenChange,
    open,
    triggerNode,
}: McpComponentDialogProps) => {
    const {
        aiValuesByTool,
        catalogEntrySlug,
        connectionRequired,
        currentStep,
        existingTools,
        handleBack,
        handleComponentSelect,
        handleMcpServerSelect,
        handleOpenChange,
        handleSave,
        isConnectionMissing,
        isSavePending,
        registerToolForm,
        savedParametersByToolName,
        selectedComponent,
        selectedConnection,
        selectedTools,
        setSelectedConnection,
        setSelectedTools,
    } = useMcpComponentDialog({mcpComponent, mcpServerId, mode, onOpenChange, open});

    return (
        <McpComponentDialogShell
            currentStep={currentStep}
            editing={!!mcpComponent}
            isSavePending={isSavePending}
            onBack={handleBack}
            onOpenChange={handleOpenChange}
            onSave={handleSave}
            open={open}
            saveDisabled={isConnectionMissing}
            selectedComponent={selectedComponent}
            selectedToolCount={selectedTools.length}
            triggerNode={triggerNode}
        >
            {currentStep === 'components' && (
                <McpComponentDialogComponentSelectionStep
                    mcpServerId={mcpServerId}
                    onComponentSelect={handleComponentSelect}
                    open={open ?? true}
                />
            )}

            {currentStep === 'servers' && (
                <McpComponentDialogServerSelectionStep onMcpServerSelect={handleMcpServerSelect} open={open ?? true} />
            )}

            {currentStep === 'tools' && (
                <McpComponentDialogToolSelectionStep
                    aiValuesByTool={aiValuesByTool}
                    catalogEntrySlug={catalogEntrySlug}
                    catalogMode={mode === 'servers'}
                    connectionRequired={connectionRequired}
                    existingTools={existingTools}
                    mcpComponent={mcpComponent}
                    mcpServerId={mcpServerId}
                    onConnectionChange={setSelectedConnection}
                    onToolFormChange={registerToolForm}
                    onToolsChange={setSelectedTools}
                    open={open ?? true}
                    savedParametersByToolName={savedParametersByToolName}
                    selectedComponent={selectedComponent}
                    selectedConnection={selectedConnection}
                    selectedTools={selectedTools}
                />
            )}
        </McpComponentDialogShell>
    );
};

export default McpComponentDialog;

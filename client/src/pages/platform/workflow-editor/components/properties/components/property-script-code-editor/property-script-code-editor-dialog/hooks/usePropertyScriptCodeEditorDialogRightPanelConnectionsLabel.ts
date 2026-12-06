import {ComponentConnection} from '@/shared/middleware/platform/configuration';
import {useGetComponentDefinitionQuery} from '@/shared/queries/platform/componentDefinitions.queries';

interface UsePropertyScriptCodeEditorDialogRightPanelConnectionsLabelProps {
    componentConnection: ComponentConnection;
}

const usePropertyScriptCodeEditorDialogRightPanelConnectionsLabel = ({
    componentConnection,
}: UsePropertyScriptCodeEditorDialogRightPanelConnectionsLabelProps) => {
    const {data: componentDefinition} = useGetComponentDefinitionQuery({
        componentName: componentConnection.componentName,
        componentVersion: componentConnection.componentVersion,
    });

    return {
        componentDefinition,
    };
};

export default usePropertyScriptCodeEditorDialogRightPanelConnectionsLabel;

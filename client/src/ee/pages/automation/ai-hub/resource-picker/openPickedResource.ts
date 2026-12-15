import {type ResourcePickerSelectionType} from '@/ee/pages/automation/ai-hub/resource-picker/ResourcePickerMenu';
import {aiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';

export default function openPickedResource(selection: ResourcePickerSelectionType): void {
    const {
        openAiAgentTab,
        openCodeWorkflowTab,
        openCustomComponentTab,
        openDataTableTab,
        openResourceTab,
        openWorkflowTab,
    } = aiHubTabsStore.getState();

    const {id, name} = selection;

    switch (selection.kind) {
        case 'aiAgent':
            openAiAgentTab({aiAgentId: id, name});

            break;
        case 'codeWorkflow':
            openCodeWorkflowTab({language: selection.language, name, projectId: id});

            break;
        case 'customComponent':
            openCustomComponentTab({customComponentId: id, name});

            break;
        case 'dataTable':
            openDataTableTab({dataTableId: id, environmentId: environmentStore.getState().currentEnvironmentId, name});

            break;
        case 'workflow':
            openWorkflowTab({
                name,
                projectId: selection.projectId,
                projectWorkflowId: selection.projectWorkflowId,
                workflowId: id,
            });

            break;
        default:
            openResourceTab({kind: selection.kind, name, resourceId: id});
    }
}

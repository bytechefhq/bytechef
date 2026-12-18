import openPickedResource from '@/ee/pages/automation/ai-hub/resource-picker/openPickedResource';
import {aiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {beforeEach, describe, expect, it} from 'vitest';

describe('openPickedResource', () => {
    beforeEach(() => {
        aiHubTabsStore.setState({activeTabId: undefined, openTabs: []});
        environmentStore.setState({currentEnvironmentId: 2});
    });

    it.each([
        [
            {id: '1', kind: 'aiAgent' as const, name: 'Helper'},
            {aiAgentId: '1', kind: 'aiAgent', name: 'Helper'},
        ],
        [
            {id: '2', kind: 'codeWorkflow' as const, language: 'JAVASCRIPT', name: 'Scripted'},
            {kind: 'codeWorkflow', language: 'JAVASCRIPT', name: 'Scripted', projectId: '2'},
        ],
        [
            {id: '3', kind: 'customComponent' as const, name: 'Weather'},
            {customComponentId: '3', kind: 'customComponent', name: 'Weather'},
        ],
        [
            {id: '4', kind: 'dataTable' as const, name: 'customers'},
            {dataTableId: '4', environmentId: 2, kind: 'dataTable', name: 'customers'},
        ],
        [
            {id: 'wf-5', kind: 'workflow' as const, name: 'Sync', projectId: '6', projectWorkflowId: 7},
            {kind: 'workflow', name: 'Sync', projectId: '6', projectWorkflowId: 7, workflowId: 'wf-5'},
        ],
        [
            {id: '8', kind: 'apiConnector' as const, name: 'Petstore'},
            {kind: 'apiConnector', name: 'Petstore', resourceId: '8'},
        ],
    ])('opens %o in a tab', (selection, tab) => {
        openPickedResource(selection);

        expect(aiHubTabsStore.getState().openTabs).toEqual([expect.objectContaining(tab)]);
    });
});

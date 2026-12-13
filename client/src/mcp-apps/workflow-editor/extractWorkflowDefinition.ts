import {toRecord} from '../shared/toRecord';
import {WorkflowDefinitionI} from './buildWidgetGraph';

export function extractWorkflowDefinition(structuredContent: unknown): WorkflowDefinitionI | undefined {
    const definition = toRecord(structuredContent)?.definition;

    if (typeof definition === 'string') {
        try {
            return JSON.parse(definition) as WorkflowDefinitionI;
        } catch {
            return undefined;
        }
    }

    if (definition && typeof definition === 'object') {
        return definition as WorkflowDefinitionI;
    }

    return undefined;
}

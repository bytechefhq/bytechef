import {COPILOT_SUGGESTIONS, getCopilotSuggestions} from '@/shared/components/copilot/copilotSuggestions';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {describe, expect, it} from 'vitest';

const WORKFLOW_EDITOR_SOURCES = [
    Source.WORKFLOW_EDITOR,
    Source.WORKFLOW_EDITOR_EMBEDDED,
    Source.WORKFLOW_EDITOR_EMBEDDED_AUTOMATION,
    Source.WORKFLOW_BUILDER_EMBEDDED,
];

const prompts = (source: Source | undefined) => getCopilotSuggestions(source).map((suggestion) => suggestion.prompt);

describe('getCopilotSuggestions', () => {
    it('keeps the workflow editor suggestions for the workflow editor', () => {
        expect(prompts(Source.WORKFLOW_EDITOR)).toEqual([
            'Describe what this workflow does end-to-end.',
            'Which properties of this action are required?',
            'Search for an action that can send an email',
            'How do I implement conditional branching in workflows?',
        ]);
    });

    it('shares the workflow editor suggestions with the embedded workflow editor', () => {
        expect(getCopilotSuggestions(Source.WORKFLOW_EDITOR_EMBEDDED)).toBe(
            getCopilotSuggestions(Source.WORKFLOW_EDITOR)
        );
    });

    it('offers agent suggestions on the AI Agent page', () => {
        expect(prompts(Source.AI_AGENT)).toContain('Explain what this agent does and which tools it uses.');
    });

    it('offers Data Sync suggestions on the Data Sync page', () => {
        expect(prompts(Source.DATA_SYNC)).toContain('Is this Data Sync ready to run, and what is still missing?');
    });

    it('offers evaluation suggestions in the evals of an agent', () => {
        expect(prompts(Source.AI_AGENT_EVAL)).toContain('Which judges should this agent have?');
    });

    it('offers schema suggestions in the JSON schema builder', () => {
        expect(prompts(Source.JSON_SCHEMA_BUILDER)).toContain('Explain this schema field by field.');
        expect(prompts(Source.JSON_SCHEMA_BUILDER)).toContain('Add a required email property to this schema.');
    });

    it('keeps the skill details suggestions about the open skill', () => {
        expect(prompts(Source.SKILLS)).toEqual([
            'Summarize what this skill does and when it triggers.',
            'Review this skill for weak triggers or vague instructions.',
            "Tighten this skill's description so agents pick it up for the right requests and skip it otherwise.",
            'What makes a good skill description?',
        ]);
    });

    it('offers sample data suggestions for sample output', () => {
        expect(prompts(Source.SAMPLE_OUTPUT)).toEqual([
            'Generate a realistic sample output for this step.',
            'Add a few more items to this array.',
            'Explain the structure of this sample output.',
        ]);
    });

    it('never offers workflow editor suggestions outside the workflow editor', () => {
        const workflowEditorPrompts = prompts(Source.WORKFLOW_EDITOR);

        Object.entries(COPILOT_SUGGESTIONS)
            .filter(([source]) => !WORKFLOW_EDITOR_SOURCES.includes(source as Source))
            .forEach(([, suggestions]) => {
                suggestions?.forEach((suggestion) => {
                    expect(workflowEditorPrompts).not.toContain(suggestion.prompt);
                });
            });
    });

    it('gives every source with suggestions three or four of them, each split into title and label', () => {
        Object.values(COPILOT_SUGGESTIONS).forEach((suggestions) => {
            expect(suggestions?.length).toBeGreaterThanOrEqual(3);
            expect(suggestions?.length).toBeLessThanOrEqual(4);

            suggestions?.forEach((suggestion) => {
                expect(suggestion.title).toBeTruthy();
                expect(suggestion.label).toBeTruthy();
                expect(suggestion.prompt).toBeTruthy();
            });
        });
    });

    it('shares the workflow editor suggestions with the embedded automation editor', () => {
        expect(getCopilotSuggestions(Source.WORKFLOW_EDITOR_EMBEDDED_AUTOMATION)).toBe(
            getCopilotSuggestions(Source.WORKFLOW_EDITOR)
        );
    });

    it('shares the workflow editor suggestions with the embedded workflow builder', () => {
        expect(getCopilotSuggestions(Source.WORKFLOW_BUILDER_EMBEDDED)).toBe(
            getCopilotSuggestions(Source.WORKFLOW_EDITOR)
        );
    });

    it('offers suggestions on the project, deployment, data table, knowledge base and file pages', () => {
        [
            Source.ASSET_FILE,
            Source.DATA_TABLE,
            Source.KNOWLEDGE_BASE,
            Source.PROJECT,
            Source.PROJECT_DEPLOYMENT,
        ].forEach((source) => {
            expect(getCopilotSuggestions(source).length).toBeGreaterThanOrEqual(3);
        });

        expect(prompts(Source.DATA_TABLE)).toContain('Describe the columns of this table.');
    });

    it('offers suggestions on the API collection, API connector and component rule pages', () => {
        expect(prompts(Source.API_COLLECTION)).toContain('List the endpoints of this collection.');
        expect(prompts(Source.API_CONNECTOR)).toContain('Create an API connector from a documentation URL.');
        expect(prompts(Source.COMPONENT_RULE)).toContain('When should a rule run in the AFTER phase?');
    });

    it('offers code suggestions for code workflows and custom components', () => {
        expect(getCopilotSuggestions(Source.CODE_WORKFLOW_EMBEDDED)).toBe(getCopilotSuggestions(Source.CODE_WORKFLOW));
        expect(getCopilotSuggestions(Source.CODE_WORKFLOW_EMBEDDED_AUTOMATION)).toBe(
            getCopilotSuggestions(Source.CODE_WORKFLOW)
        );
        expect(prompts(Source.CUSTOM_COMPONENT)).toContain('Explain what this component does.');
    });

    it('offers suggestions on the A2A server and Embedded MCP server panels', () => {
        expect(prompts(Source.A2A_SERVER)).toContain('List the skills this A2A server exposes.');
        expect(prompts(Source.MCP_SERVER_EMBEDDED)).toContain('List the tools this MCP server exposes.');
    });

    it('returns no suggestions for a source without an entry', () => {
        expect(getCopilotSuggestions(Source.DEPLOYMENT)).toEqual([]);
    });

    it('returns no suggestions without a source', () => {
        expect(getCopilotSuggestions(undefined)).toEqual([]);
    });
});

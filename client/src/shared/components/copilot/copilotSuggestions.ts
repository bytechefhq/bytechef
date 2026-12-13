import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {type SuggestionConfig} from '@assistant-ui/react';

export type CopilotSuggestionType = Exclude<SuggestionConfig, string>;

const NO_SUGGESTIONS: CopilotSuggestionType[] = [];

const WORKFLOW_EDITOR_SUGGESTIONS: CopilotSuggestionType[] = [
    {
        label: 'does end-to-end.',
        prompt: 'Describe what this workflow does end-to-end.',
        title: 'Describe what this workflow',
    },
    {
        label: 'of this action are required?',
        prompt: 'Which properties of this action are required?',
        title: 'Which properties',
    },
    {
        label: 'that can send an email',
        prompt: 'Search for an action that can send an email',
        title: 'Search for an action',
    },
    {
        label: 'conditional branching in workflows?',
        prompt: 'How do I implement conditional branching in workflows?',
        title: 'How do I implement',
    },
];

const WORKFLOW_EXECUTION_SUGGESTIONS: CopilotSuggestionType[] = [
    {
        label: 'this execution fail?',
        prompt: 'Why did this execution fail?',
        title: 'Why did',
    },
    {
        label: 'each task did in this run',
        prompt: 'Summarize what each task did in this run.',
        title: 'Summarize what',
    },
    {
        label: 'of the task that failed',
        prompt: 'Show me the input and output of the task that failed.',
        title: 'Show the input and output',
    },
    {
        label: 'this error next time?',
        prompt: 'How can I prevent this error next time?',
        title: 'How can I prevent',
    },
];

export const COPILOT_SUGGESTIONS: Partial<Record<Source, CopilotSuggestionType[]>> = {
    [Source.AI_AGENT]: [
        {
            label: 'does and which tools it uses.',
            prompt: 'Explain what this agent does and which tools it uses.',
            title: 'Explain what this agent',
        },
        {
            label: "to this agent's instructions",
            prompt: "Suggest improvements to this agent's instructions.",
            title: 'Suggest improvements',
        },
        {
            label: 'would help this agent?',
            prompt: 'Which tools would help this agent do its job?',
            title: 'Which tools',
        },
        {
            label: 'on a schedule?',
            prompt: 'How do I run this agent on a schedule?',
            title: 'How do I run this agent',
        },
    ],
    [Source.JSON_SCHEMA_BUILDER]: [
        {
            label: 'field by field',
            prompt: 'Explain this schema field by field.',
            title: 'Explain this schema',
        },
        {
            label: 'for missing types or required fields',
            prompt: 'Review this schema for missing types or required fields.',
            title: 'Review this schema',
        },
        {
            label: 'to this schema',
            prompt: 'Add a required email property to this schema.',
            title: 'Add a required email property',
        },
        {
            label: 'for the properties of this schema',
            prompt: 'Suggest descriptions for the properties of this schema.',
            title: 'Suggest descriptions',
        },
    ],
    [Source.MCP_SERVER]: [
        {
            label: 'the tools of this MCP server',
            prompt: 'Name and describe the tools of this MCP server.',
            title: 'Name and describe',
        },
        {
            label: 'so an AI agent knows when to call each tool',
            prompt: 'Rewrite the tool descriptions so an AI agent knows when to call each tool.',
            title: 'Rewrite the tool descriptions',
        },
        {
            label: 'that start with a verb',
            prompt: 'Use snake_case tool names that start with a verb.',
            title: 'Use snake_case tool names',
        },
    ],
    [Source.SAMPLE_OUTPUT]: [
        {
            label: 'for this step',
            prompt: 'Generate a realistic sample output for this step.',
            title: 'Generate a realistic sample output',
        },
        {
            label: 'to this array',
            prompt: 'Add a few more items to this array.',
            title: 'Add a few more items',
        },
        {
            label: 'of this sample output',
            prompt: 'Explain the structure of this sample output.',
            title: 'Explain the structure',
        },
    ],
    [Source.SCRIPT_CODE_EDITOR]: [
        {
            label: 'this script does',
            prompt: 'Explain what this script does.',
            title: 'Explain what',
        },
        {
            label: 'in this script',
            prompt: 'Find bugs in this script.',
            title: 'Find bugs',
        },
        {
            label: 'the input values in this script?',
            prompt: 'How do I read the input values in this script?',
            title: 'How do I read',
        },
        {
            label: 'from this script?',
            prompt: 'How do I make an HTTP request from this script?',
            title: 'How do I make an HTTP request',
        },
    ],
    [Source.SKILLS]: [
        {
            label: 'does and when it triggers',
            prompt: 'Summarize what this skill does and when it triggers.',
            title: 'Summarize what this skill',
        },
        {
            label: 'for weak triggers or vague instructions',
            prompt: 'Review this skill for weak triggers or vague instructions.',
            title: 'Review this skill',
        },
        {
            label: 'so it triggers reliably',
            prompt: "Tighten this skill's description so agents pick it up for the right requests and skip it otherwise.",
            title: "Tighten this skill's description",
        },
        {
            label: 'a good skill description?',
            prompt: 'What makes a good skill description?',
            title: 'What makes',
        },
    ],
    [Source.WORKFLOW_BUILDER_EMBEDDED]: WORKFLOW_EDITOR_SUGGESTIONS,
    [Source.WORKFLOW_CODE_EDITOR]: [
        {
            label: 'step by step',
            prompt: 'Explain this workflow definition step by step.',
            title: 'Explain this workflow definition',
        },
        {
            label: 'and list any errors',
            prompt: 'Validate this workflow definition and list any errors.',
            title: 'Validate this definition',
        },
        {
            label: 'the output of a previous task?',
            prompt: 'How do I reference the output of a previous task?',
            title: 'How do I reference',
        },
    ],
    [Source.WORKFLOW_EDITOR]: WORKFLOW_EDITOR_SUGGESTIONS,
    [Source.WORKFLOW_EDITOR_EMBEDDED]: WORKFLOW_EDITOR_SUGGESTIONS,
    [Source.WORKFLOW_EDITOR_EMBEDDED_AUTOMATION]: WORKFLOW_EDITOR_SUGGESTIONS,
    [Source.WORKFLOW_EXECUTION]: WORKFLOW_EXECUTION_SUGGESTIONS,
    [Source.WORKFLOW_EXECUTION_EMBEDDED]: WORKFLOW_EXECUTION_SUGGESTIONS,
};

export const getCopilotSuggestions = (source: Source | undefined): CopilotSuggestionType[] =>
    (source && COPILOT_SUGGESTIONS[source]) || NO_SUGGESTIONS;

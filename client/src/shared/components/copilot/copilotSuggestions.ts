import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {type SuggestionConfig} from '@assistant-ui/react';

export type CopilotSuggestionType = Exclude<SuggestionConfig, string>;

const NO_SUGGESTIONS: CopilotSuggestionType[] = [];

const CODE_WORKFLOW_SUGGESTIONS: CopilotSuggestionType[] = [
    {
        label: 'this code workflow does',
        prompt: 'Explain what this code workflow does.',
        title: 'Explain what',
    },
    {
        label: 'in this code workflow',
        prompt: 'Find bugs in this code workflow.',
        title: 'Find bugs',
    },
    {
        label: 'a component action from code?',
        prompt: 'How do I call a component action from code?',
        title: 'How do I call',
    },
    {
        label: 'that posts the result to Slack',
        prompt: 'Add a task that posts the result to Slack.',
        title: 'Add a task',
    },
];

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
    [Source.A2A_SERVER]: [
        {
            label: 'this A2A server exposes',
            prompt: 'List the skills this A2A server exposes.',
            title: 'List the skills',
        },
        {
            label: 'so other agents know when to call them',
            prompt: 'Rewrite the skill descriptions so other agents know when to call them.',
            title: 'Rewrite the skill descriptions',
        },
        {
            label: 'from a published project',
            prompt: 'Add workflows from a published project as skills.',
            title: 'Add workflows',
        },
    ],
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
    [Source.AI_AGENT_EVAL]: [
        {
            label: 'for this agent',
            prompt: 'Suggest test scenarios for this agent, including edge cases.',
            title: 'Suggest test scenarios',
        },
        {
            label: 'should this agent have?',
            prompt: 'Which judges should this agent have?',
            title: 'Which judges',
        },
        {
            label: 'in the latest run fail?',
            prompt: 'Why did scenarios in the latest run fail, and how can I fix them?',
            title: 'Why did scenarios',
        },
        {
            label: 'with the one before it',
            prompt: 'Compare the latest run with the one before it and list any regressions.',
            title: 'Compare the latest run',
        },
    ],
    [Source.API_COLLECTION]: [
        {
            label: 'of this collection',
            prompt: 'List the endpoints of this collection.',
            title: 'List the endpoints',
        },
        {
            label: 'are disabled?',
            prompt: 'Which endpoints of this collection are disabled?',
            title: 'Which endpoints',
        },
        {
            label: 'does each endpoint run?',
            prompt: 'Which workflow does each endpoint of this collection run?',
            title: 'Which workflow',
        },
        {
            label: 'for a project',
            prompt: 'Create an API collection for a project.',
            title: 'Create an API collection',
        },
    ],
    [Source.API_CONNECTOR]: [
        {
            label: 'of this connector',
            prompt: 'List the endpoints of this connector.',
            title: 'List the endpoints',
        },
        {
            label: 'from a documentation URL',
            prompt: 'Create an API connector from a documentation URL.',
            title: 'Create an API connector',
        },
        {
            label: 'to this connector',
            prompt: 'Add an endpoint to this connector.',
            title: 'Add an endpoint',
        },
        {
            label: 'from documentation fail?',
            prompt: 'Why can generating a connector from documentation fail?',
            title: 'Why can generating a connector',
        },
    ],
    [Source.ASSET_FILE]: [
        {
            label: 'with their sizes and types',
            prompt: 'List my files with their sizes and types.',
            title: 'List my files',
        },
        {
            label: 'of this file',
            prompt: 'Summarize the contents of this file.',
            title: 'Summarize the contents',
        },
        {
            label: 'were added this week?',
            prompt: 'Which files were added this week?',
            title: 'Which files',
        },
        {
            label: 'from a URL',
            prompt: 'Create a file from a URL.',
            title: 'Create a file',
        },
    ],
    [Source.CODE_WORKFLOW]: CODE_WORKFLOW_SUGGESTIONS,
    [Source.CODE_WORKFLOW_EMBEDDED]: CODE_WORKFLOW_SUGGESTIONS,
    [Source.CODE_WORKFLOW_EMBEDDED_AUTOMATION]: CODE_WORKFLOW_SUGGESTIONS,
    [Source.COMPONENT_RULE]: [
        {
            label: 'between BLOCK, REQUIRE_APPROVAL and TAG',
            prompt: 'Explain the difference between BLOCK, REQUIRE_APPROVAL and TAG.',
            title: 'Explain the difference',
        },
        {
            label: 'to external domains',
            prompt: 'Write a rule that blocks Gmail sends to external domains.',
            title: 'Block Gmail sends',
        },
        {
            label: 'before a Slack message is sent',
            prompt: 'Write a rule that requires approval before a Slack message is sent.',
            title: 'Require approval',
        },
        {
            label: 'run in the AFTER phase?',
            prompt: 'When should a rule run in the AFTER phase?',
            title: 'When should a rule',
        },
    ],
    [Source.CUSTOM_COMPONENT]: [
        {
            label: 'this component does',
            prompt: 'Explain what this component does.',
            title: 'Explain what',
        },
        {
            label: 'that fetches a record by id',
            prompt: 'Add an action that fetches a record by id.',
            title: 'Add an action',
        },
        {
            label: 'that uses an API key',
            prompt: 'Add a connection that uses an API key.',
            title: 'Add a connection',
        },
        {
            label: 'to publish this component?',
            prompt: 'What do I need to publish this component?',
            title: 'What do I need',
        },
    ],
    [Source.DATA_SYNC]: [
        {
            label: 'does and when it runs',
            prompt: 'Explain what this Data Sync copies and when it runs.',
            title: 'Explain what this Data Sync',
        },
        {
            label: 'ready to run?',
            prompt: 'Is this Data Sync ready to run, and what is still missing?',
            title: 'Is this Data Sync',
        },
        {
            label: 'with matching names',
            prompt: 'Map the source fields to the destination fields with matching names.',
            title: 'Map the fields',
        },
        {
            label: 'every morning',
            prompt: 'Run this Data Sync every morning at 8.',
            title: 'Run this Data Sync',
        },
    ],
    [Source.DATA_TABLE]: [
        {
            label: 'with their columns',
            prompt: 'List my data tables with their columns.',
            title: 'List my data tables',
        },
        {
            label: 'of this table',
            prompt: 'Describe the columns of this table.',
            title: 'Describe the columns',
        },
        {
            label: 'in this table',
            prompt: 'Count the rows in this table.',
            title: 'Count the rows',
        },
        {
            label: 'with name and email columns',
            prompt: 'Create a contacts table with name and email columns.',
            title: 'Create a contacts table',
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
    [Source.KNOWLEDGE_BASE]: [
        {
            label: 'are in this knowledge base?',
            prompt: 'What documents are in this knowledge base?',
            title: 'What documents',
        },
        {
            label: 'this knowledge base covers',
            prompt: 'Summarize what this knowledge base covers.',
            title: 'Summarize what',
        },
        {
            label: 'for our refund policy',
            prompt: 'Search this knowledge base for our refund policy.',
            title: 'Search this knowledge base',
        },
        {
            label: 'for product documentation',
            prompt: 'Create a knowledge base for product documentation.',
            title: 'Create a knowledge base',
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
    [Source.MCP_SERVER_EMBEDDED]: [
        {
            label: 'this MCP server exposes',
            prompt: 'List the tools this MCP server exposes.',
            title: 'List the tools',
        },
        {
            label: 'to this MCP server',
            prompt: 'Add the workflows of an integration instance configuration to this MCP server.',
            title: 'Add workflows',
        },
        {
            label: 'from users of this MCP server',
            prompt: 'Require MCP clients to authenticate as a connected user.',
            title: 'Require authentication',
        },
    ],
    [Source.PROJECT]: [
        {
            label: 'with their workflows',
            prompt: 'List my projects with their workflows.',
            title: 'List my projects',
        },
        {
            label: 'are not published yet?',
            prompt: 'Which projects are not published yet?',
            title: 'Which projects',
        },
        {
            label: 'that handles new leads',
            prompt: 'Find the workflow that handles new leads.',
            title: 'Find the workflow',
        },
        {
            label: 'for onboarding new customers',
            prompt: 'Create a project for onboarding new customers.',
            title: 'Create a project',
        },
    ],
    [Source.PROJECT_DEPLOYMENT]: [
        {
            label: 'and their environments',
            prompt: 'List my project deployments and their environments.',
            title: 'List my deployments',
        },
        {
            label: 'are disabled?',
            prompt: 'Which deployments are disabled?',
            title: 'Which deployments',
        },
        {
            label: 'of each project is deployed?',
            prompt: 'Which version of each project is deployed?',
            title: 'Which version',
        },
        {
            label: 'of a project to production',
            prompt: 'Deploy the latest version of a project to production.',
            title: 'Deploy the latest version',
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

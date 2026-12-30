import AppLinkTexts from '@/pages/automation/apps/components/AppLinkTexts';
import {AppAgentType} from '@/pages/automation/apps/hooks/useAppAgents';
import {AppLinkTextI} from '@/pages/automation/apps/utils/appLinkTexts';
import {
    AppAgentApproval,
    AppAgentBlock,
    AppAgentSource,
    AppAgentState,
    AppAgentToolKind,
} from '@/shared/middleware/graphql';
import {toVisibleName} from '@/shared/util/visible-text-utils';

export type AppAgentAbilitiesType = AppAgentType['abilities'];

type AppAgentToolType = AppAgentAbilitiesType['tools'][number];

interface ToolNodeI {
    children: ToolNodeI[];
    tool: AppAgentToolType;
}

const FAILED_TEXT = 'What this agent can do could not be loaded.';

const HIDDEN_TEXT = 'You cannot see what this agent can do.';

const UNAVAILABLE_TEXT = 'This agent is not available.';

const APPROVAL_TEXTS: Record<AppAgentApproval, string> = {
    [AppAgentApproval.Asks]: 'asks first',
    [AppAgentApproval.MayAsk]: 'may ask first',
    [AppAgentApproval.None]: '',
};

const BLOCK_TEXTS: Record<AppAgentBlock, string> = {
    [AppAgentBlock.Always]: 'blocked',
    [AppAgentBlock.May]: 'may be blocked',
    [AppAgentBlock.Never]: '',
};

const STATE_TEXTS: Record<AppAgentState, string> = {
    [AppAgentState.Available]: '',
    [AppAgentState.Hidden]: HIDDEN_TEXT,
    [AppAgentState.Unavailable]: UNAVAILABLE_TEXT,
    [AppAgentState.Unreadable]: FAILED_TEXT,
};

const toToolNodes = (tools: AppAgentToolType[]): ToolNodeI[] => {
    const toolNodes: ToolNodeI[] = [];
    const openAgentNodes: ToolNodeI[] = [];

    for (const tool of tools) {
        openAgentNodes.length = Math.min(openAgentNodes.length, tool.depth);

        const toolNode: ToolNodeI = {children: [], tool};

        (openAgentNodes[openAgentNodes.length - 1]?.children ?? toolNodes).push(toolNode);

        if (tool.kind === AppAgentToolKind.Agent) {
            openAgentNodes.push(toolNode);
        }
    }

    return toolNodes;
};

const getToolLabel = ({kind, label}: AppAgentToolType) => {
    const visibleLabel = toVisibleName(label);

    if (kind === AppAgentToolKind.Agent) {
        return `Through the agent ${visibleLabel}:`;
    }

    return kind === AppAgentToolKind.McpServer ? `Tools of the MCP server ${visibleLabel}` : visibleLabel;
};

const getToolRestrictions = ({approval, block}: AppAgentToolType) =>
    (block === AppAgentBlock.Always ? [BLOCK_TEXTS[block]] : [APPROVAL_TEXTS[approval], BLOCK_TEXTS[block]])
        .filter(Boolean)
        .join(', ');

const ToolList = ({ariaLabel, toolNodes}: {ariaLabel?: string; toolNodes: ToolNodeI[]}) => (
    <ul aria-label={ariaLabel} className="list-disc space-y-1 pl-5">
        {toolNodes.map(({children, tool}, index) => {
            const restrictions = getToolRestrictions(tool);

            return (
                <li className="break-words" key={`${index}:${tool.label}`}>
                    <bdi>{getToolLabel(tool)}</bdi>

                    {restrictions && <span className="text-content-warning-primary">{` (${restrictions})`}</span>}

                    {STATE_TEXTS[tool.state] && <span>{` ${STATE_TEXTS[tool.state]}`}</span>}

                    {children.length > 0 && <ToolList toolNodes={children} />}
                </li>
            );
        })}
    </ul>
);

const getTexts = (abilities: AppAgentAbilitiesType, preview: boolean): AppLinkTextI[] => {
    const hasTools = abilities.tools.length > 0;

    return [
        {shown: hasTools, text: 'Everyone who can open this app can use it through the agent.', warning: true},
        {shown: hasTools && preview, text: "In the preview the agent's tools act for real.", warning: true},
        {
            shown: !abilities.rulesRead,
            text: 'The agent rules could not be read. Some tools may ask first or be blocked.',
            warning: true,
        },
        {
            shown: abilities.source === AppAgentSource.Draft,
            text: 'These are the tools of the draft. The app gets them when the project is deployed.',
        },
        {shown: abilities.mayAskByItself, text: 'It may ask for an approval by itself.'},
        {shown: !abilities.chatMemory, text: 'This agent does not remember earlier messages.'},
        {
            shown: abilities.notesAndSkillChangesOff,
            text: 'In this app it keeps no notes between conversations and cannot change skills.',
        },
    ]
        .filter(({shown}) => shown)
        .map(({text, warning = false}) => ({text, warning}));
};

interface AppAgentAbilitiesProps {
    abilities?: AppAgentAbilitiesType;
    failed?: boolean;
    preview?: boolean;
}

const AppAgentAbilities = ({abilities, failed = false, preview = false}: AppAgentAbilitiesProps) => {
    if (!abilities) {
        return failed ? <p className="text-sm text-content-neutral-secondary">{FAILED_TEXT}</p> : null;
    }

    if (abilities.state !== AppAgentState.Available) {
        return <p className="text-sm text-content-neutral-secondary">{STATE_TEXTS[abilities.state]}</p>;
    }

    return (
        <div className="space-y-1 text-sm text-content-neutral-secondary">
            {abilities.tools.length > 0 ? (
                <ToolList ariaLabel="What the agent can do" toolNodes={toToolNodes(abilities.tools)} />
            ) : (
                <p>This agent has no tools.</p>
            )}

            <AppLinkTexts ariaLabel="About the agent" texts={getTexts(abilities, preview)} />
        </div>
    );
};

export default AppAgentAbilities;

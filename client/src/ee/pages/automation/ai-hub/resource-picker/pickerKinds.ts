import {AI_HUB_RESOURCES} from '@/ee/pages/automation/ai-hub/resources/aiHubResources';
import {type AiHubResourceTabKindType} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {
    BlocksIcon,
    BotIcon,
    CodeIcon,
    GlobeIcon,
    LayersIcon,
    type LucideIcon,
    SlidersHorizontalIcon,
    TableIcon,
    WorkflowIcon,
    WrenchIcon,
} from 'lucide-react';

export type PickerKindType = AiHubResourceTabKindType | 'codeWorkflow' | 'customComponent' | 'dataTable';

export type PickerGroupType = 'apisAndServers' | 'customize' | 'data' | 'workflows';

export type PickerEntryType = PickerGroupType | PickerKindType | 'aiAgents' | 'tools';

interface PickerKindI {
    icon: LucideIcon;
    pluralLabel: string;
}

interface PickerGroupI extends PickerKindI {
    kinds: PickerKindType[];
}

export const PICKER_KINDS: Record<PickerKindType, PickerKindI> = {
    ...AI_HUB_RESOURCES,
    codeWorkflow: {icon: CodeIcon, pluralLabel: 'Code Workflows'},
    customComponent: {icon: BlocksIcon, pluralLabel: 'Custom Components'},
    dataTable: {icon: TableIcon, pluralLabel: 'Data Tables'},
};

export const SORTED_PICKER_KINDS = (Object.keys(PICKER_KINDS) as PickerKindType[]).sort((firstKind, secondKind) =>
    PICKER_KINDS[firstKind].pluralLabel.localeCompare(PICKER_KINDS[secondKind].pluralLabel)
);

export const PICKER_GROUPS: Record<PickerGroupType, PickerGroupI> = {
    apisAndServers: {
        icon: GlobeIcon,
        kinds: ['a2aServer', 'apiCollection', 'apiConnector', 'mcpServer'],
        pluralLabel: 'APIs and Servers',
    },
    customize: {
        icon: SlidersHorizontalIcon,
        kinds: ['componentRule', 'customComponent'],
        pluralLabel: 'Customize',
    },
    data: {
        icon: LayersIcon,
        kinds: ['dataSync', 'dataTable', 'knowledgeBase'],
        pluralLabel: 'Data',
    },
    workflows: {
        icon: WorkflowIcon,
        kinds: ['codeWorkflow', 'workflowExecution'],
        pluralLabel: 'Workflows',
    },
};

export const PICKER_ENTRIES: Record<PickerEntryType, PickerKindI> = {
    ...PICKER_KINDS,
    ...PICKER_GROUPS,
    aiAgents: {icon: BotIcon, pluralLabel: 'AI Agents'},
    tools: {icon: WrenchIcon, pluralLabel: 'Tools'},
};

export const ROOT_PICKER_ENTRIES: PickerEntryType[] = [
    'workflows',
    'aiAgents',
    'project',
    'projectDeployment',
    'file',
    'data',
    'apisAndServers',
    'customize',
    'tools',
];

export const isPickerGroup = (entry: unknown): entry is PickerGroupType =>
    typeof entry === 'string' && entry in PICKER_GROUPS;

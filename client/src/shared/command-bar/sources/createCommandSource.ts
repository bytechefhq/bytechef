import {isRedesignedListsEnabled} from '@/shared/command-bar/resourceCommandRoutes';
import {whenInAutomation} from '@/shared/command-bar/sources/whenInAutomation';
import {
    COMMAND_INTENT_KEYS,
    type CommandContextI,
    type CommandIntentKeyType,
    type CommandSourceI,
} from '@/shared/command-bar/types';
import {toRedesignedListPath} from '@/shared/navigation/automationNavigation';
import {FolderIcon, Link2Icon, type LucideIcon, Table2Icon, VectorSquareIcon} from 'lucide-react';

interface CreateCommandDescriptorI {
    available?: (context: CommandContextI) => boolean;
    group: string;
    icon: LucideIcon;
    id: string;
    intentKey: CommandIntentKeyType;
    title: string;
    to: string;
}

const CREATE_COMMAND_DESCRIPTORS: readonly CreateCommandDescriptorI[] = [
    {
        group: 'Projects',
        icon: FolderIcon,
        id: 'create.project',
        intentKey: COMMAND_INTENT_KEYS.projectCreate,
        title: 'Create project',
        to: '/automation/projects',
    },
    {
        group: 'Connections',
        icon: Link2Icon,
        id: 'create.connection',
        intentKey: COMMAND_INTENT_KEYS.connectionCreate,
        title: 'Create connection',
        to: '/automation/connections',
    },
    {
        group: 'Data Tables',
        icon: Table2Icon,
        id: 'create.dataTable',
        intentKey: COMMAND_INTENT_KEYS.dataTableCreate,
        title: 'Create data table',
        to: '/automation/datatables',
    },
    {
        available: (context) => context.knowledgeBaseEnabled,
        group: 'Knowledge Base',
        icon: VectorSquareIcon,
        id: 'create.knowledgeBase',
        intentKey: COMMAND_INTENT_KEYS.knowledgeBaseCreate,
        title: 'Create knowledge base',
        to: '/automation/knowledge-bases',
    },
];

export const createCommandSource: CommandSourceI = {
    getCommands: (context) =>
        CREATE_COMMAND_DESCRIPTORS.map((descriptor) => ({
            actions: [
                {
                    to: isRedesignedListsEnabled(context) ? toRedesignedListPath(descriptor.to) : descriptor.to,
                    type: 'navigate',
                },
                {key: descriptor.intentKey, type: 'intent'},
            ],
            group: descriptor.group,
            icon: descriptor.icon,
            id: descriptor.id,
            title: descriptor.title,
            when: whenInAutomation(descriptor.available),
        })),
    id: 'create',
};

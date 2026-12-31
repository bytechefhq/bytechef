import {AUTOMATION_GETTING_STARTED_PATH} from '@/pages/home/constants/platformModes';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {EditionType} from '@/shared/stores/useApplicationInfoStore';
import {
    ActivityIcon,
    AppWindowIcon,
    FileTextIcon,
    FolderIcon,
    HammerIcon,
    HistoryIcon,
    Layers3Icon,
    LayoutTemplateIcon,
    Link2Icon,
    LucideIcon,
    MessageSquareIcon,
    MessagesSquareIcon,
    NetworkIcon,
    RadioTowerIcon,
    RocketIcon,
    ServerIcon,
    Table2Icon,
    VectorSquareIcon,
} from 'lucide-react';

export type NavigationGroupType = {
    icon: LucideIcon;
    name: string;
};

export type NavigationType = {
    badge?: string;
    group?: NavigationGroupType;
    name: string;
    href: string;
    icon: LucideIcon;
};

export const executionsNavigationGroup: NavigationGroupType = {icon: ActivityIcon, name: 'Executions'};

const serversNavigationGroup: NavigationGroupType = {icon: RadioTowerIcon, name: 'Servers'};

export const automationNavigation: NavigationType[] = [
    {
        href: AUTOMATION_GETTING_STARTED_PATH,
        icon: RocketIcon,
        name: 'Getting Started',
    },
    {
        badge: 'Beta',
        href: '/automation/ai-hub',
        icon: MessagesSquareIcon,
        name: 'AI Hub',
    },
    {
        href: '/automation/projects',
        icon: FolderIcon,
        name: 'Projects',
    },
    {
        href: '/automation/deployments',
        icon: Layers3Icon,
        name: 'Project Deployments',
    },
    {
        group: serversNavigationGroup,
        href: '/automation/mcp-servers',
        icon: ServerIcon,
        name: 'MCP Servers',
    },
    {
        group: serversNavigationGroup,
        href: '/automation/a2a-servers',
        icon: NetworkIcon,
        name: 'A2A Servers',
    },
    {
        badge: 'Beta',
        href: '/automation/api-platform',
        icon: LayoutTemplateIcon,
        name: 'API Collections',
    },
    {
        href: '/automation/apps',
        icon: AppWindowIcon,
        name: 'Apps',
    },
    {
        group: executionsNavigationGroup,
        href: '/automation/workflow-executions',
        icon: HistoryIcon,
        name: 'Workflow Executions',
    },
    {
        group: executionsNavigationGroup,
        href: '/automation/external-invocations',
        icon: HammerIcon,
        name: 'External Invocations',
    },
    {href: '/automation/connections', icon: Link2Icon, name: 'Connections'},
    {
        href: '/automation/datatables',
        icon: Table2Icon,
        name: 'Data Tables',
    },
    {
        href: '/automation/knowledge-bases',
        icon: VectorSquareIcon,
        name: 'Knowledge Base',
    },
    {
        badge: 'Beta',
        href: '/automation/asset-files',
        icon: FileTextIcon,
        name: 'Files',
    },
    {href: '/automation/chats', icon: MessageSquareIcon, name: 'Chats'},
];

interface AutomationNavigationFilterI {
    aiHubEnabled: boolean;
    assetFileEnabled: boolean;
    currentEnvironmentId: number;
    edition: EditionType | undefined;
    gettingStartedVisible: boolean;
    knowledgeBaseEnabled: boolean;
    redesignedListsEnabled: boolean;
}

export const REDESIGNED_LIST_HREFS: Record<string, string> = {
    '/automation/a2a-servers': '/automation/a2a-servers2',
    '/automation/api-platform': '/automation/api-platform/api-collections2',
    '/automation/api-platform/api-clients': '/automation/api-platform/api-clients2',
    '/automation/api-platform/api-collections': '/automation/api-platform/api-collections2',
    '/automation/asset-files': '/automation/asset-files2',
    '/automation/connections': '/automation/connections2',
    '/automation/datatables': '/automation/datatables2',
    '/automation/deployments': '/automation/project-deployments2',
    '/automation/external-invocations': '/automation/external-invocations2',
    '/automation/knowledge-bases': '/automation/knowledge-bases2',
    '/automation/mcp-servers': '/automation/mcp-servers2',
    '/automation/projects': '/automation/projects2',
    '/automation/workflow-executions': '/automation/workflow-executions2',
};

export const toRedesignedListPath = (path: string): string => REDESIGNED_LIST_HREFS[path] ?? path;

export const filterAutomationNavigation = ({
    aiHubEnabled,
    assetFileEnabled,
    currentEnvironmentId,
    edition,
    gettingStartedVisible,
    knowledgeBaseEnabled,
    redesignedListsEnabled,
}: AutomationNavigationFilterI): NavigationType[] =>
    automationNavigation
        .filter((navItem) => {
            if (navItem.href === AUTOMATION_GETTING_STARTED_PATH) {
                return gettingStartedVisible;
            }

            if (
                currentEnvironmentId !== DEVELOPMENT_ENVIRONMENT &&
                edition === EditionType.EE &&
                navItem.href === '/automation/projects'
            ) {
                return false;
            }

            if (currentEnvironmentId === DEVELOPMENT_ENVIRONMENT && navItem.href === '/automation/deployments') {
                return false;
            }

            if (navItem.href === '/automation/ai-hub') {
                return edition === EditionType.EE && aiHubEnabled;
            }

            if (navItem.href === '/automation/chats') {
                return edition === EditionType.CE;
            }

            if (navItem.href === '/automation/api-platform') {
                return edition === EditionType.EE;
            }

            if (navItem.href === '/automation/apps') {
                return edition === EditionType.EE;
            }

            if (navItem.href === '/automation/knowledge-bases') {
                return knowledgeBaseEnabled;
            }

            if (navItem.href === '/automation/asset-files') {
                return assetFileEnabled;
            }

            if (navItem.href === '/automation/external-invocations') {
                return edition === EditionType.EE;
            }

            return true;
        })
        .map((navItem) =>
            redesignedListsEnabled && REDESIGNED_LIST_HREFS[navItem.href]
                ? {...navItem, href: REDESIGNED_LIST_HREFS[navItem.href]}
                : navItem
        );

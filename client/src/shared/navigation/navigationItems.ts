import {EMBEDDED_GETTING_STARTED_PATH} from '@/pages/home/constants/platformModes';
import {NavigationType, executionsNavigationGroup} from '@/shared/navigation/automationNavigation';
import {
    HammerIcon,
    HistoryIcon,
    Link2Icon,
    RocketIcon,
    SatelliteDishIcon,
    ServerIcon,
    Settings2Icon,
    SlidersHorizontalIcon,
    SquareIcon,
    UnplugIcon,
    UsersIcon,
    WorkflowIcon,
    ZapIcon,
} from 'lucide-react';

export const embeddedNavigation: NavigationType[] = [
    {href: EMBEDDED_GETTING_STARTED_PATH, icon: RocketIcon, name: 'Getting Started'},
    {
        href: '/embedded/integrations',
        icon: SquareIcon,
        name: 'Integrations',
    },
    {
        href: '/embedded/configurations',
        icon: Settings2Icon,
        name: 'Integration Configurations',
    },
    {
        href: '/embedded/automations',
        icon: WorkflowIcon,
        name: 'Automations',
    },
    {
        href: '/embedded/automation-configurations',
        icon: SlidersHorizontalIcon,
        name: 'Automation Configurations',
    },
    {href: '/embedded/app-events', icon: ZapIcon, name: 'App Events'},
    {href: '/embedded/mcp-servers', icon: ServerIcon, name: 'MCP Servers'},
    {
        href: '/embedded/trigger-subscriptions',
        icon: SatelliteDishIcon,
        name: 'Trigger Subscriptions',
    },
    {
        href: '/embedded/connected-users',
        icon: UsersIcon,
        name: 'Connected Users',
    },
    {
        group: executionsNavigationGroup,
        href: '/embedded/workflow-executions',
        icon: HistoryIcon,
        name: 'Workflow Executions',
    },
    {
        group: executionsNavigationGroup,
        href: '/embedded/external-invocations',
        icon: HammerIcon,
        name: 'External Invocations',
    },
    {href: '/embedded/connections', icon: Link2Icon, name: 'Connections'},
];

export const platformNavigation: NavigationType[] = [
    {
        href: '/platform/connectors',
        icon: UnplugIcon,
        name: 'Connectors',
    },
];

import {toRedesignedEmbeddedNavigation} from '@/shared/navigation/embeddedNavigation';
import {SquareIcon, ZapIcon} from 'lucide-react';
import {describe, expect, it} from 'vitest';

const NAVIGATION = [
    {href: '/embedded/integrations', icon: SquareIcon, name: 'Integrations'},
    {href: '/embedded/configurations', icon: SquareIcon, name: 'Configurations'},
    {href: '/embedded/mcp-servers', icon: SquareIcon, name: 'MCP Servers'},
    {href: '/embedded/connections', icon: SquareIcon, name: 'Connections'},
    {href: '/embedded/automations', icon: SquareIcon, name: 'Automations'},
    {href: '/embedded/app-events', icon: SquareIcon, name: 'App Events'},
    {href: '/embedded/trigger-subscriptions', icon: SquareIcon, name: 'Trigger Subscriptions'},
    {href: '/embedded/connected-users', icon: SquareIcon, name: 'Connected Users'},
    {href: '/embedded/getting-started', icon: ZapIcon, name: 'Getting Started'},
];

describe('toRedesignedEmbeddedNavigation', () => {
    it('opens the redesigned Integrations, Configurations, MCP Servers, Connections, Automations, App Events, Trigger Subscriptions and Connected Users pages when the redesigned lists are on', () => {
        expect(toRedesignedEmbeddedNavigation(NAVIGATION, true).map((navItem) => navItem.href)).toEqual([
            '/embedded/integrations2',
            '/embedded/configurations2',
            '/embedded/mcp-servers2',
            '/embedded/connections2',
            '/embedded/automations2',
            '/embedded/app-events2',
            '/embedded/trigger-subscriptions2',
            '/embedded/connected-users2',
            '/embedded/getting-started',
        ]);
    });

    it('keeps the current pages while the redesigned lists are off', () => {
        expect(toRedesignedEmbeddedNavigation(NAVIGATION, false)).toEqual(NAVIGATION);
    });
});

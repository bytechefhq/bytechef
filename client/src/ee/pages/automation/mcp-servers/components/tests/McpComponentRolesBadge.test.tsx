import {McpServer, WorkspaceRole} from '@/shared/middleware/graphql';
import {render, screen} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import McpComponentRolesBadge from '../McpComponentRolesBadge';

const hoisted = vi.hoisted(() => ({
    ceEdition: false,
    queryOptions: [] as {enabled: boolean}[],
    roles: [] as unknown[],
}));

vi.mock('@/shared/edition/useCeEdition', () => ({
    default: () => hoisted.ceEdition,
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useMcpComponentRequiredRolesQuery: (_variables: unknown, options: {enabled: boolean}) => {
        hoisted.queryOptions.push(options);

        return options.enabled
            ? {data: {mcpComponentRequiredRoles: [{mcpComponentId: '3', roles: hoisted.roles}]}}
            : {};
    },
}));

const mcpServer = {enforceToolAuthorization: true, id: '1'} as McpServer;

describe('McpComponentRolesBadge', () => {
    beforeEach(() => {
        hoisted.ceEdition = false;
        hoisted.queryOptions = [];
        hoisted.roles = [
            {builtInRole: WorkspaceRole.Editor, connectable: true, name: 'Editor'},
            {builtInRole: null, connectable: true, customRoleId: '7', name: 'Finance'},
        ];
    });

    it('names the roles', () => {
        render(<McpComponentRolesBadge mcpComponentId="3" mcpServer={mcpServer} />);

        expect(screen.getByText('Editor and above, Finance')).toBeInTheDocument();
    });

    it('says that a component without roles is for organization admins', () => {
        hoisted.roles = [];

        render(<McpComponentRolesBadge mcpComponentId="3" mcpServer={mcpServer} />);

        expect(screen.getByText('Organization admins only')).toBeInTheDocument();
    });

    it.each([
        ['the server has no limit', false, false],
        ['the edition is community', true, true],
    ])('shows nothing and asks nothing when %s', (_name, ceEdition, enforceToolAuthorization) => {
        hoisted.ceEdition = ceEdition;

        const {container} = render(
            <McpComponentRolesBadge mcpComponentId="3" mcpServer={{...mcpServer, enforceToolAuthorization}} />
        );

        expect(container).toBeEmptyDOMElement();
        expect(hoisted.queryOptions.every(({enabled}) => !enabled)).toBe(true);
    });
});

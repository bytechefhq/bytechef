import Badge from '@/components/Badge/Badge';
import useCeEdition from '@/shared/edition/useCeEdition';
import {McpServer, useMcpComponentRequiredRolesQuery} from '@/shared/middleware/graphql';

import {getRequiredRoleLabel} from './utils/mcpRequiredRoles';

interface McpComponentRolesBadgeProps {
    mcpComponentId: string;
    mcpServer: McpServer;
}

const McpComponentRolesBadge = ({mcpComponentId, mcpServer}: McpComponentRolesBadgeProps) => {
    const ceEdition = useCeEdition();

    const visible = !ceEdition && mcpServer.enforceToolAuthorization;

    const {data} = useMcpComponentRequiredRolesQuery({mcpServerId: mcpServer.id}, {enabled: visible});

    const requiredRoles = data?.mcpComponentRequiredRoles?.find(
        (mcpComponentRequiredRoles) => mcpComponentRequiredRoles.mcpComponentId.toString() === mcpComponentId.toString()
    );

    if (!visible || !requiredRoles) {
        return null;
    }

    const label = requiredRoles.roles.map(getRequiredRoleLabel).join(', ');

    return <Badge label={label || 'Organization admins only'} styleType="secondary-filled" weight="semibold" />;
};

export default McpComponentRolesBadge;

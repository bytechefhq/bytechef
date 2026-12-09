import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import ListItemDetailsSheet from '@/shared/components/list-item-details-sheet/ListItemDetailsSheet';
import {ServerIcon} from 'lucide-react';
import {useMemo} from 'react';

import McpServerTabs, {McpServerTabsProps} from './McpServerTabs';

interface McpServerSheetProps extends McpServerTabsProps {
    copilotSource?: Source;
    onOpenChange: (open: boolean) => void;
    open: boolean;
}

const McpServerSheet = ({copilotSource, onOpenChange, open, ...mcpServerTabsProps}: McpServerSheetProps) => {
    const {mcpServer} = mcpServerTabsProps;

    const copilotParameters = useMemo(() => ({mcpServerId: mcpServer.id}), [mcpServer.id]);

    return (
        <ListItemDetailsSheet
            copilotParameters={copilotParameters}
            copilotSource={copilotSource}
            icon={<ServerIcon className="shrink-0" />}
            onOpenChange={onOpenChange}
            open={open}
            title={mcpServer.name}
        >
            <McpServerTabs {...mcpServerTabsProps} />
        </ListItemDetailsSheet>
    );
};

export default McpServerSheet;

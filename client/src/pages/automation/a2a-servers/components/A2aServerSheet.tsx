import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import ListItemDetailsSheet from '@/shared/components/list-item-details-sheet/ListItemDetailsSheet';
import {A2aServer} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {NetworkIcon} from 'lucide-react';
import {useEffect, useMemo} from 'react';

import A2aServerTabs from './A2aServerTabs';

interface A2aServerSheetProps {
    a2aServer: A2aServer;
    onOpenChange: (open: boolean) => void;
    open: boolean;
}

const A2aServerSheet = ({a2aServer, onOpenChange, open}: A2aServerSheetProps) => {
    const registerPostTurn = useCopilotPostTurnRegistry((state) => state.register);

    const queryClient = useQueryClient();

    const copilotParameters = useMemo(() => ({a2aServerId: a2aServer.id}), [a2aServer.id]);

    useEffect(() => {
        return registerPostTurn(Source.A2A_SERVER, () => {
            void queryClient.invalidateQueries({queryKey: ['a2aServers']});
            void queryClient.invalidateQueries({queryKey: ['a2aProjects']});
            void queryClient.invalidateQueries({queryKey: ['a2aProjectsByServerId']});
            void queryClient.invalidateQueries({queryKey: ['a2aProjectWorkflowsByA2aProjectId']});
        });
    }, [queryClient, registerPostTurn]);

    return (
        <ListItemDetailsSheet
            copilotParameters={copilotParameters}
            copilotSource={Source.A2A_SERVER}
            icon={<NetworkIcon className="shrink-0" />}
            onOpenChange={onOpenChange}
            open={open}
            title={a2aServer.name}
        >
            <A2aServerTabs a2aServer={a2aServer} />
        </ListItemDetailsSheet>
    );
};

export default A2aServerSheet;

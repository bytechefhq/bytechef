import RowTagList from '@/shared/components/RowTagList';
import {Tag} from '@/shared/middleware/automation/configuration';
import {useUpdateConnectionTagsMutation} from '@/shared/mutations/automation/connectionTags.mutations';
import {ConnectionKeys} from '@/shared/queries/automation/connections.queries';
import {useQueryClient} from '@tanstack/react-query';

interface ConnectionRowTagsProps {
    connectionId: number;
    connectionName: string;
    editable?: boolean;
    remainingTags?: Tag[];
    tags: Tag[];
}

const ConnectionRowTags = (props: ConnectionRowTagsProps) => {
    const queryClient = useQueryClient();

    const updateConnectionTagsMutation = useUpdateConnectionTagsMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ConnectionKeys.connections});
            void queryClient.invalidateQueries({queryKey: ConnectionKeys.connectionTags});
        },
    });

    const {connectionId, connectionName, editable = true, remainingTags, tags} = props;

    return (
        <RowTagList
            editable={editable}
            itemId={connectionId}
            itemName={connectionName}
            remainingTags={remainingTags}
            tags={tags}
            updateTagsMutation={updateConnectionTagsMutation}
        />
    );
};

export default ConnectionRowTags;

import {Connection, Tag} from '@/shared/middleware/automation/configuration';
import {ComponentDefinitionBasic} from '@/shared/middleware/platform/configuration';

import ConnectionListItem from './ConnectionListItem';

const ConnectionList = ({
    arrivedConnectionId,
    componentDefinitions,
    connections,
    tags,
}: {
    arrivedConnectionId?: string;
    componentDefinitions: ComponentDefinitionBasic[];
    connections: Connection[];
    tags: Tag[];
}) => {
    return (
        <ul className="w-full self-start p-4 pt-0 3xl:mx-auto 3xl:w-4/5" role="list">
            {connections.map((connection) => {
                const connectionTagIds = connection.tags?.map((tag) => tag.id);

                return (
                    <ConnectionListItem
                        arrived={connection.id !== undefined && String(connection.id) === arrivedConnectionId}
                        componentDefinitions={componentDefinitions}
                        connection={connection}
                        key={connection.id}
                        remainingTags={tags?.filter((tag) => !connectionTagIds?.includes(tag.id))}
                    />
                );
            })}
        </ul>
    );
};

export default ConnectionList;

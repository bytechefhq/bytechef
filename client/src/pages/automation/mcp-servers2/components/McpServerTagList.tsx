import TagList from '@/shared/components/TagList';
import {McpServer, Tag} from '@/shared/middleware/graphql';
import {type ComponentProps} from 'react';

interface McpServerTagListProps {
    mcpServer: McpServer;
    readOnly?: boolean;
    tags?: Tag[];
    updateTagsMutation: ComponentProps<typeof TagList>['updateTagsMutation'];
}

const McpServerTagList = ({mcpServer, readOnly = false, tags, updateTagsMutation}: McpServerTagListProps) => {
    const mcpServerTagIds = mcpServer.tags?.map((tag) => tag?.id);

    return (
        <TagList
            getRequest={(id, tagList) => ({
                id: id!,
                tags: tagList || [],
            })}
            id={Number.parseInt(mcpServer.id)}
            readOnly={readOnly}
            remainingTags={tags
                ?.filter((tag) => !mcpServerTagIds?.includes(tag.id))
                .map((tag) => ({id: Number.parseInt(tag.id), name: tag.name}))}
            tags={(mcpServer.tags ?? [])
                .filter((tag): tag is Tag => !!tag)
                .map((tag) => ({id: Number.parseInt(tag.id), name: tag.name}))}
            updateTagsMutation={updateTagsMutation}
        />
    );
};

export default McpServerTagList;

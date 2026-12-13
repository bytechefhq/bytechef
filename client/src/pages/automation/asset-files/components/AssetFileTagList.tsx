import TagList from '@/shared/components/TagList';
import {AssetFile, Tag, useUpdateAssetFileTagsMutation} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';

interface AssetFileTagListProps {
    file: AssetFile;
    remainingTags?: Tag[];
}

const toNumericTag = (tag: Tag) => ({id: Number(tag.id), name: tag.name});

const AssetFileTagList = ({file, remainingTags}: AssetFileTagListProps) => {
    const queryClient = useQueryClient();

    const updateTagsMutation = useUpdateAssetFileTagsMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['GetAssetFiles']});
            void queryClient.invalidateQueries({queryKey: ['GetAssetFile', {id: file.id}]});
            void queryClient.invalidateQueries({queryKey: ['GetAssetFileTags']});
        },
    });

    return (
        <TagList
            getRequest={(_id, newTags) => ({
                input: {
                    id: file.id,
                    tags: newTags.map((tag) => ({
                        id: tag.id == null ? undefined : String(tag.id),
                        name: tag.name,
                    })),
                },
            })}
            id={Number(file.id)}
            remainingTags={(remainingTags ?? []).map(toNumericTag)}
            tags={(file.tags ?? []).map(toNumericTag)}
            updateTagsMutation={updateTagsMutation}
        />
    );
};

export default AssetFileTagList;

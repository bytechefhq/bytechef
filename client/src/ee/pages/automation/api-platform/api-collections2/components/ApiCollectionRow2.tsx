import Badge from '@/components/Badge/Badge';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import ApiCollectionSheet from '@/ee/pages/automation/api-platform/api-collections/components/ApiCollectionSheet';
import useApiCollectionListItemActions from '@/ee/pages/automation/api-platform/api-collections/components/hooks/useApiCollectionListItemActions';
import {ApiCollection, Tag} from '@/ee/shared/middleware/automation/api-platform';
import ServerRow from '@/pages/automation/servers2/components/ServerRow';
import TagList from '@/shared/components/TagList';
import {useEffect, useState} from 'react';

interface ApiCollectionRow2Props {
    apiCollection: ApiCollection;
    arrived?: boolean;
    arrivedEndpointId?: number;
    needsAttention: boolean;
    tags?: Tag[];
}

const ApiCollectionRow2 = ({
    apiCollection,
    arrived = false,
    arrivedEndpointId,
    needsAttention,
    tags,
}: ApiCollectionRow2Props) => {
    const [sheetOpen, setSheetOpen] = useState(false);

    const {apiCollectionTagIds, dialogs, handleEnabledChange, isEnablePending, menu, updateApiCollectionTagsMutation} =
        useApiCollectionListItemActions(apiCollection, '/automation/api-platform/api-collections2');

    const endpointCount = apiCollection.endpoints?.length ?? 0;

    useEffect(() => {
        if (arrived) {
            setSheetOpen(true);
        }
    }, [arrived]);

    return (
        <>
            <ServerRow
                description={apiCollection.description}
                enablePending={isEnablePending}
                enabled={apiCollection.enabled}
                id={String(apiCollection.id)}
                lastModifiedDate={apiCollection.lastModifiedDate}
                menu={menu}
                name={apiCollection.name}
                nameAddon={
                    <Tooltip>
                        <TooltipTrigger asChild>
                            <Badge label={`V${apiCollection.projectVersion}`} styleType="secondary-filled" />
                        </TooltipTrigger>

                        <TooltipContent>The project version</TooltipContent>
                    </Tooltip>
                }
                needsAttention={needsAttention}
                onEnabledChange={handleEnabledChange}
                onOpen={() => setSheetOpen(true)}
                selected={sheetOpen}
                tags={
                    <TagList
                        getRequest={(id, tagList) => ({
                            id: id!,
                            updateTagsRequest: {
                                tags: tagList || [],
                            },
                        })}
                        id={apiCollection.id!}
                        remainingTags={tags?.filter((tag) => !apiCollectionTagIds?.includes(tag.id))}
                        tags={apiCollection.tags ?? []}
                        updateTagsMutation={updateApiCollectionTagsMutation}
                    />
                }
                toolCountLabel={`${endpointCount} ${endpointCount === 1 ? 'endpoint' : 'endpoints'}`}
                viewTransitionPrefix="api-collection"
            />

            {sheetOpen && (
                <ApiCollectionSheet
                    apiCollection={apiCollection}
                    arrivedEndpointId={arrivedEndpointId}
                    onOpenChange={setSheetOpen}
                    open={sheetOpen}
                />
            )}

            {dialogs}
        </>
    );
};

export default ApiCollectionRow2;

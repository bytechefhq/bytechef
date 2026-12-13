import Badge from '@/components/Badge/Badge';
import A2aServerSheet from '@/pages/automation/a2a-servers/components/A2aServerSheet';
import useA2aServerListItemActions from '@/pages/automation/a2a-servers/components/hooks/useA2aServerListItemActions';
import ServerRow from '@/pages/automation/servers2/components/ServerRow';
import TagList from '@/shared/components/TagList';
import {A2aServer, Tag} from '@/shared/middleware/graphql';
import {useEffect, useState} from 'react';

interface A2aServerRow2Props {
    a2aServer: A2aServer;
    arrived?: boolean;
    needsAttention: boolean;
    skillCount?: number;
    tags?: Tag[];
}

const A2aServerRow2 = ({a2aServer, arrived = false, needsAttention, skillCount, tags}: A2aServerRow2Props) => {
    const [sheetOpen, setSheetOpen] = useState(false);

    const {a2aServerTagIds, dialogs, handleEnabledChange, isEnablePending, menu, updateA2aServerTagsMutation} =
        useA2aServerListItemActions(a2aServer, '/automation/a2a-servers2');

    useEffect(() => {
        if (arrived) {
            setSheetOpen(true);
        }
    }, [arrived]);

    return (
        <>
            <ServerRow
                arrived={arrived}
                description={a2aServer.description}
                enablePending={isEnablePending}
                enabled={a2aServer.enabled}
                id={a2aServer.id}
                lastModifiedDate={a2aServer.lastModifiedDate}
                menu={menu}
                name={a2aServer.name}
                nameAddon={
                    a2aServer.authenticationRequired && <Badge label="Auth required" styleType="secondary-filled" />
                }
                needsAttention={needsAttention}
                onEnabledChange={handleEnabledChange}
                onOpen={() => setSheetOpen(true)}
                selected={sheetOpen}
                tags={
                    <TagList
                        getRequest={(id, tagList) => ({
                            id: id!,
                            tags: tagList || [],
                        })}
                        id={Number.parseInt(a2aServer.id)}
                        remainingTags={tags
                            ?.filter((tag) => !a2aServerTagIds?.includes(tag.id))
                            .map((tag) => ({id: Number.parseInt(tag.id), name: tag.name}))}
                        tags={(a2aServer.tags ?? [])
                            .filter((tag): tag is Tag => tag != null)
                            .map((tag) => ({id: Number.parseInt(tag.id), name: tag.name}))}
                        updateTagsMutation={updateA2aServerTagsMutation}
                    />
                }
                toolCountLabel={
                    skillCount === undefined ? undefined : `${skillCount} ${skillCount === 1 ? 'skill' : 'skills'}`
                }
                viewTransitionPrefix="a2a-server"
            />

            {sheetOpen && <A2aServerSheet a2aServer={a2aServer} onOpenChange={setSheetOpen} open={sheetOpen} />}

            {dialogs}
        </>
    );
};

export default A2aServerRow2;

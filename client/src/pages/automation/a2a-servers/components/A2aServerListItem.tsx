import Badge from '@/components/Badge/Badge';
import LoadingIcon from '@/components/LoadingIcon';
import Switch from '@/components/Switch/Switch';
import TagList from '@/shared/components/TagList';
import useMcpServerListItemClick from '@/shared/components/mcp-server/hooks/useMcpServerListItemClick';
import {LIST_ROW_ARRIVED_CLASS_NAME} from '@/shared/hooks/useListArrival';
import {A2aServer, Tag} from '@/shared/middleware/graphql';
import {useCallback, useEffect, useState} from 'react';
import {twMerge} from 'tailwind-merge';

import A2aServerSheet from './A2aServerSheet';
import useA2aProjectList from './a2a-project-list/hooks/useA2aProjectList';
import useA2aServerListItemActions from './hooks/useA2aServerListItemActions';

interface A2aServerListItemProps {
    a2aServer: A2aServer;
    arrived?: boolean;
    tags?: Tag[];
}

const A2aServerListItem = ({a2aServer, arrived = false, tags}: A2aServerListItemProps) => {
    const [sheetOpen, setSheetOpen] = useState(false);

    const handleSheetOpen = useCallback(() => setSheetOpen(true), []);

    const {handleMcpServerListItemClick} = useMcpServerListItemClick(handleSheetOpen);

    const {a2aProjects} = useA2aProjectList(a2aServer.id);

    const {a2aServerTagIds, dialogs, handleEnabledChange, isEnablePending, menu, updateA2aServerTagsMutation} =
        useA2aServerListItemActions(a2aServer, '/automation/a2a-servers');

    const workflowCount = a2aProjects.reduce((total, a2aProject) => total + (a2aProject.workflowIds?.length || 0), 0);

    useEffect(() => {
        if (arrived) {
            setSheetOpen(true);
        }
    }, [arrived]);

    return (
        <>
            <div
                aria-current={sheetOpen ? 'true' : undefined}
                className={twMerge(
                    'mb-2 flex w-full cursor-pointer items-center justify-between rounded border border-border/50 px-3 hover:bg-surface-neutral-primary-hover',
                    sheetOpen && 'bg-surface-neutral-primary-hover',
                    arrived && LIST_ROW_ARRIVED_CLASS_NAME
                )}
                data-list-arrival={arrived || undefined}
                onClick={handleMcpServerListItemClick}
                role="presentation"
            >
                <div className="flex flex-1 items-center py-1">
                    <div className="flex-1">
                        <div className="flex min-h-6 items-center gap-2">
                            <button className="text-base font-semibold" onClick={handleSheetOpen} type="button">
                                {a2aServer.name}
                            </button>

                            {a2aServer.authenticationRequired && (
                                <Badge label="Auth required" styleType="secondary-outline" />
                            )}
                        </div>

                        <div className="mt-1 flex min-h-6 items-center gap-4">
                            <button
                                className="flex items-center gap-1 text-xs font-semibold text-muted-foreground"
                                onClick={handleSheetOpen}
                                type="button"
                            >
                                {workflowCount === 1 ? '1 skill' : `${workflowCount} skills`}
                            </button>

                            <div data-interactive>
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
                                        .filter((tag) => tag != null)
                                        .map((tag) => ({id: Number.parseInt(tag!.id), name: tag!.name}))}
                                    updateTagsMutation={updateA2aServerTagsMutation}
                                />
                            </div>

                            {a2aServer.description && (
                                <span className="text-xs text-muted-foreground">{a2aServer.description}</span>
                            )}
                        </div>
                    </div>

                    <div className="flex items-center justify-end gap-x-6 [&>:last-child]:-ml-3">
                        <div className="flex min-w-52 flex-col items-end gap-y-1 *:flex *:min-h-6 *:items-center">
                            <div className="flex min-h-6 items-center">
                                {isEnablePending && <LoadingIcon />}

                                <Switch
                                    aria-label="Enabled"
                                    checked={a2aServer.enabled}
                                    disabled={isEnablePending}
                                    onCheckedChange={handleEnabledChange}
                                />
                            </div>

                            <span className="flex min-h-6 items-center text-xs text-content-neutral-secondary">
                                {a2aServer.lastModifiedDate
                                    ? `Modified at ${new Date(a2aServer.lastModifiedDate).toLocaleDateString()} ${new Date(a2aServer.lastModifiedDate).toLocaleTimeString()}`
                                    : 'No modifications'}
                            </span>
                        </div>

                        {menu}
                    </div>
                </div>
            </div>

            {sheetOpen && <A2aServerSheet a2aServer={a2aServer} onOpenChange={setSheetOpen} open={sheetOpen} />}

            {dialogs}
        </>
    );
};

export default A2aServerListItem;

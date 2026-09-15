import Badge from '@/components/Badge/Badge';
import Switch from '@/components/Switch/Switch';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {ApiCollection, Tag} from '@/ee/shared/middleware/automation/api-platform';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import TagList from '@/shared/components/TagList';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {useCallback} from 'react';
import {twMerge} from 'tailwind-merge';

import useApiCollectionListItemActions from './hooks/useApiCollectionListItemActions';

interface ApiCollectionListItemProps {
    apiCollection: ApiCollection;
    onSelect: () => void;
    selected: boolean;
    tags?: Tag[];
}

const ApiCollectionListItem = ({apiCollection, onSelect, selected, tags}: ApiCollectionListItemProps) => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {apiCollectionTagIds, dialogs, handleEnabledChange, menu, updateApiCollectionTagsMutation} =
        useApiCollectionListItemActions(apiCollection, '/automation/api-platform/api-collections');

    const canEditApiCollection = useHasWorkspaceScope(currentWorkspaceId, 'API_PLATFORM_EDIT');
    const canEditDeployment = useHasWorkspaceScope(currentWorkspaceId, 'DEPLOYMENT_EDIT');

    const handleApiCollectionListItemClick = useCallback(
        (event: React.MouseEvent) => {
            const target = event.target as HTMLElement;

            const interactiveSelectors = [
                '[data-interactive]',
                '.dropdown-menu-item',
                '[data-radix-dropdown-menu-item]',
                '[data-radix-dropdown-menu-trigger]',
                'button',
                'input',
                'svg',
            ].join(', ');

            if (target.closest(interactiveSelectors)) {
                return;
            }

            onSelect();
        },
        [onSelect]
    );

    return (
        <>
            <div
                aria-current={selected ? 'true' : undefined}
                className={twMerge(
                    'mb-2 flex w-full cursor-pointer items-center justify-between rounded border border-border/50 px-3 hover:bg-surface-neutral-primary-hover',
                    selected && 'bg-surface-neutral-primary-hover'
                )}
                onClick={(event) => handleApiCollectionListItemClick(event)}
                role="presentation"
            >
                <div className="flex flex-1 items-center py-1">
                    <div className="flex-1">
                        <div className="flex items-center justify-between">
                            <div className="flex w-full items-center justify-between">
                                {apiCollection.description ? (
                                    <Tooltip>
                                        <TooltipTrigger onClick={onSelect}>
                                            <span className="mr-2 text-base font-semibold">{apiCollection.name}</span>
                                        </TooltipTrigger>

                                        <TooltipContent>{apiCollection.description}</TooltipContent>
                                    </Tooltip>
                                ) : (
                                    <span className="mr-2 text-base font-semibold">{apiCollection.name}</span>
                                )}
                            </div>
                        </div>

                        <div className="mt-1 min-h-6 sm:flex sm:items-center sm:justify-between">
                            <div className="flex items-center">
                                <button
                                    className="mr-4 flex text-xs font-semibold text-content-neutral-secondary"
                                    onClick={onSelect}
                                    type="button"
                                >
                                    <span className="mr-1">
                                        {apiCollection.endpoints?.length === 1
                                            ? `1 endpoint`
                                            : `${apiCollection.endpoints?.length} endpoints`}
                                    </span>
                                </button>

                                <div onClick={(event) => event.preventDefault()} role="presentation">
                                    {apiCollection.tags && (
                                        <TagList
                                            getRequest={(id, tags) => ({
                                                id: id!,
                                                updateTagsRequest: {
                                                    tags: tags || [],
                                                },
                                            })}
                                            id={apiCollection.id!}
                                            readOnly={!canEditApiCollection}
                                            remainingTags={tags?.filter(
                                                (tag) => !apiCollectionTagIds?.includes(tag.id)
                                            )}
                                            tags={apiCollection.tags ?? []}
                                            updateTagsMutation={updateApiCollectionTagsMutation}
                                        />
                                    )}
                                </div>
                            </div>
                        </div>
                    </div>

                    <div className="flex items-center justify-end gap-x-6 [&>:last-child]:-ml-3">
                        <Tooltip>
                            <TooltipTrigger asChild>
                                <Badge
                                    className="flex space-x-1"
                                    label={`V${apiCollection.projectVersion}`}
                                    styleType="secondary-filled"
                                    weight="semibold"
                                />
                            </TooltipTrigger>

                            <TooltipContent>The project version</TooltipContent>
                        </Tooltip>

                        <div className="flex min-w-52 flex-col items-end gap-y-1 *:flex *:min-h-6 *:items-center">
                            <div>
                                <Switch
                                    aria-label="Enable API Collection"
                                    checked={apiCollection.enabled}
                                    disabled={!canEditDeployment}
                                    onCheckedChange={handleEnabledChange}
                                />
                            </div>

                            <Tooltip>
                                <TooltipTrigger className="flex items-center text-sm text-content-neutral-secondary">
                                    {apiCollection.lastModifiedDate ? (
                                        <span className="text-xs">
                                            {`Modified at ${apiCollection.lastModifiedDate?.toLocaleDateString()} ${apiCollection.lastModifiedDate?.toLocaleTimeString()}`}
                                        </span>
                                    ) : (
                                        '-'
                                    )}
                                </TooltipTrigger>

                                <TooltipContent>Modified Date</TooltipContent>
                            </Tooltip>
                        </div>

                        {menu}
                    </div>
                </div>
            </div>

            {dialogs}
        </>
    );
};

export default ApiCollectionListItem;

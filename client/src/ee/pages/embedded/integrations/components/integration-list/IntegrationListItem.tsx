import Badge from '@/components/Badge/Badge';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {CollapsibleContent, CollapsibleTrigger} from '@/components/ui/collapsible';
import {IntegrationListItemTabType} from '@/ee/pages/embedded/integrations/components/integration-list/IntegrationListItemTabs';
import {Integration, Tag} from '@/ee/shared/middleware/embedded/configuration';
import ListItemExpandButton from '@/shared/components/ListItemExpandButton';
import TagList from '@/shared/components/TagList';
import getCodeWorkflowLanguageLabel from '@/shared/util/codeWorkflowLanguage-utils';
import {ComponentIcon} from 'lucide-react';
import {ReactNode} from 'react';
import InlineSVG from 'react-inlinesvg';
import {Link} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

import {useIntegrationListItemActions} from './useIntegrationListItemActions';

interface IntegrationItemProps {
    activeTab?: IntegrationListItemTabType;
    componentVersion?: number;
    configurationsContent: ReactNode;
    integration: Integration;
    onTabChange: (tab?: IntegrationListItemTabType) => void;
    remainingTags?: Tag[];
    workflowsContent: ReactNode;
}

const IntegrationListItem = ({
    activeTab,
    componentVersion,
    configurationsContent,
    integration,
    onTabChange,
    remainingTags,
    workflowsContent,
}: IntegrationItemProps) => {
    const {
        canEditIntegration,
        configurationCount,
        connectionOnly,
        dialogs,
        expandable,
        handleIntegrationListItemClick,
        hasWorkflows,
        integrationUrl,
        javaCodeWorkflow,
        menu,
        tabs,
        updateIntegrationTagsMutation,
        workflowCount,
    } = useIntegrationListItemActions({
        activeTab,
        componentVersion,
        configurationsContent,
        integration,
        onTabChange,
        workflowsContent,
    });

    return (
        <>
            <div
                className={twMerge(
                    'flex w-full items-center justify-between rounded-md px-3 hover:bg-surface-neutral-primary-hover',
                    expandable && 'cursor-pointer'
                )}
                onClick={(event) => handleIntegrationListItemClick(event)}
                role="presentation"
            >
                <ListItemExpandButton hidden={!expandable} label="Toggle integration" />

                <div className="flex min-w-0 flex-1 flex-col items-stretch gap-y-2 py-1 group-data-[state='open']/integration:border-none sm:flex-row sm:items-center sm:gap-y-0">
                    <div className="min-w-0 flex-1">
                        <div className="flex items-center justify-between">
                            <div className="relative flex items-center gap-2">
                                {hasWorkflows && !javaCodeWorkflow ? (
                                    <Link
                                        aria-label="Integration title link"
                                        className="group/title flex items-center gap-2"
                                        onClick={(event) => event.stopPropagation()}
                                        to={integrationUrl}
                                    >
                                        {integration?.icon ? (
                                            <InlineSVG
                                                aria-hidden="true"
                                                className="size-6 shrink-0"
                                                src={integration.icon}
                                            />
                                        ) : (
                                            <ComponentIcon
                                                aria-hidden="true"
                                                className="size-6 shrink-0 text-content-neutral-secondary"
                                            />
                                        )}

                                        <span className="text-base font-semibold text-content-neutral-primary underline-offset-4 group-hover/title:text-content-brand-primary group-hover/title:underline">
                                            {integration?.name}
                                        </span>
                                    </Link>
                                ) : (
                                    <div className="flex items-center gap-2">
                                        {integration?.icon ? (
                                            <InlineSVG
                                                aria-hidden="true"
                                                className="size-6 shrink-0"
                                                src={integration.icon}
                                            />
                                        ) : (
                                            <ComponentIcon
                                                aria-hidden="true"
                                                className="size-6 shrink-0 text-content-neutral-secondary"
                                            />
                                        )}

                                        <span className="text-base font-semibold text-content-neutral-primary">
                                            {integration?.name}
                                        </span>
                                    </div>
                                )}
                            </div>
                        </div>

                        <div className="relative mt-1 min-h-6 sm:flex sm:items-center sm:justify-between">
                            <div className="flex items-center gap-2">
                                <CollapsibleTrigger
                                    className="group mr-2 flex items-center text-xs font-semibold text-muted-foreground"
                                    disabled={!expandable}
                                >
                                    <span className="mr-1">
                                        {workflowCount === 1 ? '1 workflow' : `${workflowCount} workflows`}
                                    </span>

                                    <span className="mx-1">-</span>

                                    <span className="mr-1">
                                        {configurationCount === undefined
                                            ? 'configurations'
                                            : configurationCount === 1
                                              ? '1 configuration'
                                              : `${configurationCount} configurations`}
                                    </span>
                                </CollapsibleTrigger>

                                <div onClick={(event) => event.preventDefault()} role="presentation">
                                    {integration.tags && (
                                        <TagList
                                            getRequest={(id, tags) => ({
                                                id: id!,
                                                updateTagsRequest: {
                                                    tags: tags || [],
                                                },
                                            })}
                                            id={integration.id!}
                                            readOnly={!canEditIntegration}
                                            remainingTags={remainingTags}
                                            tags={integration.tags}
                                            updateTagsMutation={updateIntegrationTagsMutation}
                                        />
                                    )}
                                </div>
                            </div>
                        </div>
                    </div>

                    <div className="flex items-center justify-between gap-x-6 sm:justify-end [&>:last-child]:-ml-3">
                        <div className="flex w-24 shrink-0 justify-end">
                            {integration.codeWorkflow && (
                                <Badge
                                    className="uppercase"
                                    label={getCodeWorkflowLanguageLabel(integration.codeWorkflowLanguage) ?? 'Code'}
                                    styleType="secondary-filled"
                                    weight="semibold"
                                />
                            )}
                        </div>

                        {connectionOnly ? (
                            <div className="flex items-center gap-x-3 sm:w-60 sm:shrink-0 sm:flex-col sm:items-end sm:gap-x-0 sm:gap-y-1 sm:*:flex sm:*:min-h-6 sm:*:items-center">
                                <div className="flex items-center">
                                    <Badge
                                        className="border-transparent"
                                        label="No workflows"
                                        styleType="secondary-filled"
                                        weight="semibold"
                                    />
                                </div>

                                <div className="flex items-center text-sm text-content-neutral-secondary sm:mt-0">
                                    <span className="text-xs">No publishing needed</span>
                                </div>
                            </div>
                        ) : (
                            integration.lastIntegrationVersion && (
                                <div className="flex items-center gap-x-3 sm:w-60 sm:shrink-0 sm:flex-col sm:items-end sm:gap-x-0 sm:gap-y-1 sm:*:flex sm:*:min-h-6 sm:*:items-center">
                                    <div className="flex items-center">
                                        {integration.lastPublishedDate &&
                                        integration.lastIntegrationVersion &&
                                        !integration.unpublishedChanges ? (
                                            <Badge
                                                className="flex space-x-1 border-transparent"
                                                styleType="success-outline"
                                                weight="semibold"
                                            >
                                                <span>V{integration.lastIntegrationVersion - 1}</span>

                                                <span>PUBLISHED</span>
                                            </Badge>
                                        ) : (
                                            <Badge
                                                className="flex space-x-1"
                                                styleType="secondary-filled"
                                                weight="semibold"
                                            >
                                                <span>V{integration.lastIntegrationVersion}</span>

                                                <span>{integration.lastStatus}</span>
                                            </Badge>
                                        )}
                                    </div>

                                    <Tooltip>
                                        <TooltipTrigger>
                                            <div className="flex items-center text-sm text-content-neutral-secondary sm:mt-0">
                                                {integration.lastPublishedDate ? (
                                                    <span className="text-xs">
                                                        {`Published at ${integration.lastPublishedDate?.toLocaleDateString()} ${integration.lastPublishedDate?.toLocaleTimeString()}`}
                                                    </span>
                                                ) : (
                                                    <span className="text-xs">Not yet published</span>
                                                )}
                                            </div>
                                        </TooltipTrigger>

                                        <TooltipContent side="left">Last Published Date</TooltipContent>
                                    </Tooltip>
                                </div>
                            )
                        )}

                        {menu}
                    </div>
                </div>
            </div>

            <CollapsibleContent className="mt-1 mr-3 mb-3 ml-11">{tabs}</CollapsibleContent>

            {dialogs}
        </>
    );
};

export default IntegrationListItem;

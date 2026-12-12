import Badge from '@/components/Badge/Badge';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Collapsible, CollapsibleContent} from '@/components/ui/collapsible';
import {IntegrationListItemTabType} from '@/ee/pages/embedded/integrations/components/integration-list/IntegrationListItemTabs';
import {useIntegrationListItemActions} from '@/ee/pages/embedded/integrations/components/integration-list/useIntegrationListItemActions';
import {Integration, Tag} from '@/ee/shared/middleware/embedded/configuration';
import ListItemExpandButton from '@/shared/components/ListItemExpandButton';
import TagList from '@/shared/components/TagList';
import {LIST_ROW_DATA_ATTRIBUTE} from '@/shared/components/list2/listViewTransition';
import isCollapsibleRowClick, {
    ROW_INTERACTIVE_SELECTORS,
} from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import getCodeWorkflowLanguageLabel, {isJavaCodeWorkflow} from '@/shared/util/codeWorkflowLanguage-utils';
import {format} from 'date-fns';
import {ComponentIcon} from 'lucide-react';
import {ReactNode} from 'react';
import InlineSVG from 'react-inlinesvg';
import {Link, useSearchParams} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

import {getIntegrationPublishState} from '../utils/integrationStatus';
import {INTEGRATION_ROW_AREA_CLASS_NAMES, INTEGRATION_ROW_GRID_CLASS_NAME} from './integrationRowGrid';

const INTERACTIVE_SELECTORS = [...ROW_INTERACTIVE_SELECTORS, '[role="menu"]', 'textarea', '[role="dialog"]'];

const DATE_FORMAT = 'MMM d, yyyy';

const DATE_TIME_FORMAT = "MMM d, yyyy 'at' h:mm a";

export type IntegrationRowDateKindType = 'modified' | 'published';

interface IntegrationRow2Props {
    activeTab?: IntegrationListItemTabType;
    componentVersion?: number;
    configurationsContent: ReactNode;
    dateKind: IntegrationRowDateKindType;
    integration: Integration;
    onTabChange: (tab?: IntegrationListItemTabType) => void;
    remainingTags?: Tag[];
    workflowsContent: ReactNode;
}

const pluralize = (count: number, singular: string) => `${count} ${singular}${count === 1 ? '' : 's'}`;

const IntegrationRow2 = ({
    activeTab,
    componentVersion,
    configurationsContent,
    dateKind,
    integration,
    onTabChange,
    remainingTags,
    workflowsContent,
}: IntegrationRow2Props) => {
    const [searchParams] = useSearchParams();

    const {defaultTab, dialogs, menu, tabs, updateIntegrationTagsMutation} = useIntegrationListItemActions({
        activeTab,
        componentVersion,
        configurationsContent,
        integration,
        onTabChange,
        workflowsContent,
    });

    const open = !!activeTab;
    const publishState = getIntegrationPublishState(integration);
    const workflowCount = integration.integrationWorkflowIds?.length ?? 0;
    const configurationCount = integration.developmentConfigurationCount;
    const javaCodeWorkflow = isJavaCodeWorkflow(integration.codeWorkflow, integration.codeWorkflowLanguage);
    const publishedVersion = integration.lastIntegrationVersion ? integration.lastIntegrationVersion - 1 : undefined;
    const date = dateKind === 'published' ? integration.lastPublishedDate : integration.lastModifiedDate;
    const dateLabel = dateKind === 'published' ? 'Published' : 'Modified';
    const searchSuffix = searchParams.toString() ? `?${searchParams}` : '';

    const handleOpenChange = (nextOpen: boolean) => onTabChange(nextOpen ? (activeTab ?? defaultTab) : undefined);

    const integrationIcon = integration.icon ? (
        <InlineSVG aria-hidden="true" className="size-5 flex-none" src={integration.icon} />
    ) : (
        <ComponentIcon aria-hidden="true" className="size-5 flex-none text-content-neutral-secondary" />
    );

    const integrationName = integration.description ? (
        <Tooltip>
            <TooltipTrigger asChild>
                <span className="truncate">{integration.name}</span>
            </TooltipTrigger>

            <TooltipContent>{integration.description}</TooltipContent>
        </Tooltip>
    ) : (
        <span className="truncate">{integration.name}</span>
    );

    return (
        <li
            className="border-b border-stroke-neutral-secondary bg-background last:border-b-0"
            data-integration-id={integration.id}
            style={{viewTransitionName: `integration-${integration.id}`}}
            {...{[LIST_ROW_DATA_ATTRIBUTE]: ''}}
        >
            <Collapsible onOpenChange={handleOpenChange} open={open}>
                <div
                    className={twMerge(
                        'group/list-row transition-colors',
                        open
                            ? 'bg-surface-neutral-secondary/20 dark:bg-surface-neutral-secondary/15'
                            : 'hover:bg-surface-neutral-primary-hover'
                    )}
                >
                    <div
                        className={twMerge(
                            INTEGRATION_ROW_GRID_CLASS_NAME,
                            'min-h-12 cursor-pointer py-2 @4xl/list2:py-1.5'
                        )}
                        onClick={(event) => {
                            if (isCollapsibleRowClick(event, INTERACTIVE_SELECTORS)) {
                                handleOpenChange(!open);
                            }
                        }}
                        role="presentation"
                    >
                        <div className={INTEGRATION_ROW_AREA_CLASS_NAMES.expand}>
                            <ListItemExpandButton className="mr-0" label={`Toggle ${integration.name}`} />
                        </div>

                        <div
                            className={twMerge(
                                INTEGRATION_ROW_AREA_CLASS_NAMES.name,
                                'flex min-w-0 items-center gap-2 text-sm font-medium'
                            )}
                        >
                            {integrationIcon}

                            {workflowCount > 0 && !javaCodeWorkflow ? (
                                <Link
                                    className="min-w-0 truncate underline-offset-4 hover:text-content-brand-primary hover:underline"
                                    to={`/embedded/integrations/${integration.id}/integration-workflows/${integration.integrationWorkflowIds?.[0]}${searchSuffix}`}
                                >
                                    {integrationName}
                                </Link>
                            ) : (
                                integrationName
                            )}

                            {integration.codeWorkflow && (
                                <Badge
                                    label={getCodeWorkflowLanguageLabel(integration.codeWorkflowLanguage) ?? 'Code'}
                                    styleType="secondary-filled"
                                    weight="semibold"
                                />
                            )}
                        </div>

                        <div
                            className={twMerge(
                                INTEGRATION_ROW_AREA_CLASS_NAMES.counts,
                                'truncate text-sm text-content-neutral-secondary tabular-nums'
                            )}
                        >
                            {pluralize(workflowCount, 'workflow')}

                            {configurationCount !== undefined && ` · ${pluralize(configurationCount, 'configuration')}`}
                        </div>

                        <div
                            className={INTEGRATION_ROW_AREA_CLASS_NAMES.tags}
                            data-interactive
                            onClick={(event) => event.stopPropagation()}
                            role="presentation"
                        >
                            {integration.tags && integration.id !== undefined && (
                                <TagList
                                    getRequest={(id, tags) => ({
                                        id: id!,
                                        updateTagsRequest: {
                                            tags: tags || [],
                                        },
                                    })}
                                    id={integration.id}
                                    remainingTags={remainingTags}
                                    tags={integration.tags}
                                    updateTagsMutation={updateIntegrationTagsMutation}
                                />
                            )}
                        </div>

                        <div className={INTEGRATION_ROW_AREA_CLASS_NAMES.status}>
                            {publishState === 'connectionOnly' && (
                                <Badge label="Connection only" styleType="secondary-filled" weight="semibold" />
                            )}

                            {publishState === 'neverPublished' && (
                                <Badge label="Never published" styleType="secondary-filled" weight="semibold" />
                            )}

                            {publishState === 'published' && (
                                <Badge
                                    className="border-transparent"
                                    label={`V${publishedVersion} Published`}
                                    styleType="success-outline"
                                    weight="semibold"
                                />
                            )}

                            {publishState === 'unpublishedChanges' && (
                                <Badge
                                    label={`V${publishedVersion} · Unpublished changes`}
                                    styleType="warning-filled"
                                    weight="semibold"
                                />
                            )}
                        </div>

                        <div className={INTEGRATION_ROW_AREA_CLASS_NAMES.date}>
                            {date ? (
                                <Tooltip>
                                    <TooltipTrigger asChild>
                                        <span
                                            className="cursor-default text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums"
                                            data-interactive
                                        >
                                            <span className="sr-only">{dateLabel} </span>

                                            {format(date, DATE_FORMAT)}
                                        </span>
                                    </TooltipTrigger>

                                    <TooltipContent>{`${dateLabel} ${format(date, DATE_TIME_FORMAT)}`}</TooltipContent>
                                </Tooltip>
                            ) : (
                                <span className="text-sm text-content-neutral-secondary">—</span>
                            )}
                        </div>

                        <div className={INTEGRATION_ROW_AREA_CLASS_NAMES.menu}>{menu}</div>
                    </div>

                    <CollapsibleContent className="pr-3 pb-3 pl-12">
                        <div className="rounded-md border border-stroke-neutral-secondary bg-surface-neutral-primary p-3">
                            {tabs}
                        </div>
                    </CollapsibleContent>
                </div>
            </Collapsible>

            {dialogs}
        </li>
    );
};

export default IntegrationRow2;

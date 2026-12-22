import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import LoadingIcon from '@/components/LoadingIcon';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Table, TableBody, TableCell, TableHead, TableHeader, TableRow} from '@/components/ui/table';
import {OrganizationTemplateRowType} from '@/ee/pages/settings/automation/templates/hooks/useOrganizationTemplates';
import {formatOrganizationTemplateDate} from '@/ee/shared/components/organization-templates/organizationTemplateUtils';
import {OrganizationTemplateType} from '@/shared/middleware/graphql';
import {EllipsisVerticalIcon} from 'lucide-react';

interface OrganizationTemplateTableProps {
    onEditClick: (organizationTemplate: OrganizationTemplateRowType) => void;
    onRepublishClick: (organizationTemplate: OrganizationTemplateRowType) => void;
    onUnpublishClick: (organizationTemplate: OrganizationTemplateRowType) => void;
    organizationTemplates: OrganizationTemplateRowType[];
    republishingUuid?: string;
}

const COLUMN_TITLES = ['Name', 'Type', 'Source', 'Published by', 'Last updated', ''];

const getSource = ({sourceProjectId, sourceProjectName, sourceWorkspaceName}: OrganizationTemplateRowType) =>
    sourceProjectId ? `${sourceWorkspaceName || '-'} / ${sourceProjectName || '-'}` : 'Source deleted';

const getRepublishDisabledReason = ({
    republishable,
    sourceLastPublishedVersion,
    sourceProjectId,
}: OrganizationTemplateRowType) => {
    if (republishable) {
        return undefined;
    }

    if (!sourceProjectId) {
        return 'The source of this template has been deleted.';
    }

    if (!sourceLastPublishedVersion) {
        return 'The source project has no published version.';
    }

    return 'The workflow is not in the last published version of the project.';
};

const OrganizationTemplateTable = ({
    onEditClick,
    onRepublishClick,
    onUnpublishClick,
    organizationTemplates,
    republishingUuid,
}: OrganizationTemplateTableProps) => (
    <div className="w-full self-start p-4 pt-0 text-sm 3xl:mx-auto 3xl:w-4/5">
        <Table>
            <TableHeader>
                <TableRow className="border-b-border/50">
                    {COLUMN_TITLES.map((columnTitle) => (
                        <TableHead
                            className="sticky top-0 z-10 bg-surface-neutral-primary p-3 text-left text-xs font-medium tracking-wide text-content-neutral-secondary uppercase"
                            key={columnTitle}
                        >
                            {columnTitle}
                        </TableHead>
                    ))}
                </TableRow>
            </TableHeader>

            <TableBody>
                {organizationTemplates.map((organizationTemplate) => {
                    const isRepublishing = organizationTemplate.uuid === republishingUuid;
                    const republishDisabledReason = getRepublishDisabledReason(organizationTemplate);

                    return (
                        <TableRow className="border-b-border/50" key={organizationTemplate.uuid}>
                            <TableCell className="max-w-96 min-w-40 font-medium [overflow-wrap:anywhere] whitespace-normal">
                                {organizationTemplate.name}
                            </TableCell>

                            <TableCell className="whitespace-nowrap">
                                {organizationTemplate.type === OrganizationTemplateType.Project
                                    ? 'Project'
                                    : 'Workflow'}
                            </TableCell>

                            <TableCell className="max-w-72 min-w-32 [overflow-wrap:anywhere] whitespace-normal">
                                {getSource(organizationTemplate)}
                            </TableCell>

                            <TableCell>{organizationTemplate.createdBy || '-'}</TableCell>

                            <TableCell className="whitespace-nowrap">
                                {formatOrganizationTemplateDate(organizationTemplate.lastModifiedDate)}
                            </TableCell>

                            <TableCell className="text-right">
                                <DropdownMenu>
                                    <DropdownMenuTrigger asChild>
                                        <Button
                                            aria-label={`Actions for ${organizationTemplate.name}`}
                                            disabled={isRepublishing}
                                            icon={
                                                isRepublishing ? (
                                                    <LoadingIcon />
                                                ) : (
                                                    <EllipsisVerticalIcon className="size-4" />
                                                )
                                            }
                                            size="icon"
                                            variant="ghost"
                                        />
                                    </DropdownMenuTrigger>

                                    <DropdownMenuContent align="end">
                                        <DropdownMenuItem onSelect={() => onEditClick(organizationTemplate)}>
                                            Edit details
                                        </DropdownMenuItem>

                                        <Tooltip>
                                            <TooltipTrigger asChild>
                                                <span className="block">
                                                    <DropdownMenuItem
                                                        disabled={!!republishDisabledReason || !!republishingUuid}
                                                        onSelect={() => onRepublishClick(organizationTemplate)}
                                                    >
                                                        Republish
                                                    </DropdownMenuItem>
                                                </span>
                                            </TooltipTrigger>

                                            {republishDisabledReason && (
                                                <TooltipContent>{republishDisabledReason}</TooltipContent>
                                            )}
                                        </Tooltip>

                                        <DropdownMenuSeparator />

                                        <DropdownMenuItem
                                            onSelect={() => onUnpublishClick(organizationTemplate)}
                                            variant="destructive"
                                        >
                                            Unpublish
                                        </DropdownMenuItem>
                                    </DropdownMenuContent>
                                </DropdownMenu>
                            </TableCell>
                        </TableRow>
                    );
                })}
            </TableBody>
        </Table>
    </div>
);

export default OrganizationTemplateTable;

import AlertDialog from '@/components/AlertDialog';
import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import LoadingIcon from '@/components/LoadingIcon';
import PageLoader from '@/components/PageLoader';
import OrganizationTemplateEditDialog from '@/ee/pages/settings/automation/templates/components/OrganizationTemplateEditDialog';
import OrganizationTemplateTable from '@/ee/pages/settings/automation/templates/components/OrganizationTemplateTable';
import {useOrganizationTemplates} from '@/ee/pages/settings/automation/templates/hooks/useOrganizationTemplates';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {LayoutTemplateIcon} from 'lucide-react';

const OrganizationTemplates = () => {
    const {
        editedTemplate,
        handleRepublishClick,
        handleTryAgainClick,
        handleUnpublishConfirm,
        isError,
        isLoading,
        isTryAgainPending,
        isUnpublishPending,
        organizationTemplates,
        republishingUuid,
        setEditedTemplate,
        setUnpublishedTemplate,
        unpublishedTemplate,
    } = useOrganizationTemplates();

    return (
        <LayoutContainer
            header={
                <Header
                    centerTitle
                    description="Manage the templates published to your organization: edit, republish, or unpublish them."
                    position="main"
                    title="Templates"
                />
            }
            leftSidebarOpen={false}
        >
            {isError ? (
                <div className="flex w-full items-center justify-center gap-2 self-start p-4">
                    <p className="text-sm">Couldn&apos;t load the organization templates.</p>

                    <Button
                        disabled={isTryAgainPending}
                        icon={isTryAgainPending ? <LoadingIcon /> : undefined}
                        label="Try again"
                        onClick={handleTryAgainClick}
                        size="sm"
                        variant="outline"
                    />
                </div>
            ) : (
                <PageLoader loading={isLoading}>
                    {organizationTemplates.length > 0 ? (
                        <OrganizationTemplateTable
                            onEditClick={setEditedTemplate}
                            onRepublishClick={handleRepublishClick}
                            onUnpublishClick={setUnpublishedTemplate}
                            organizationTemplates={organizationTemplates}
                            republishingUuid={republishingUuid}
                        />
                    ) : (
                        <EmptyState
                            description="To publish the first one, open a project's or workflow's menu and choose Publish to organization."
                            icon={<LayoutTemplateIcon />}
                            title="No organization templates"
                        />
                    )}
                </PageLoader>
            )}

            {editedTemplate && (
                <OrganizationTemplateEditDialog
                    key={editedTemplate.uuid}
                    onClose={() => setEditedTemplate(undefined)}
                    organizationTemplate={editedTemplate}
                />
            )}

            {unpublishedTemplate && !isError && (
                <AlertDialog
                    confirmLabel="Unpublish"
                    description={`Unpublish ${unpublishedTemplate.name}? Copies already imported stay in their workspaces.`}
                    isPending={isUnpublishPending}
                    onCancel={() => setUnpublishedTemplate(undefined)}
                    onConfirm={handleUnpublishConfirm}
                    open
                    title="Unpublish this template?"
                />
            )}
        </LayoutContainer>
    );
};

export default OrganizationTemplates;

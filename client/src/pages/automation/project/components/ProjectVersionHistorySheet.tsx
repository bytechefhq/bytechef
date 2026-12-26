import AlertDialog from '@/components/AlertDialog';
import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import LoadingIcon from '@/components/LoadingIcon';
import {Sheet, SheetCloseButton, SheetContent, SheetTitle} from '@/components/ui/sheet';
import useAppsLeavingDraft from '@/pages/automation/apps/hooks/useAppsLeavingDraft';
import VersionHistoryTimeline from '@/shared/components/version-history/VersionHistoryTimeline';
import {ProjectStatus, ProjectVersion} from '@/shared/middleware/automation/configuration';
import {CheckIcon, DownloadIcon, EllipsisVerticalIcon, HistoryIcon, Trash2Icon} from 'lucide-react';
import {useState} from 'react';

import ProjectVersionWorkflowChanges from './ProjectVersionWorkflowChanges';

interface ProjectVersionHistorySheetProps {
    deleteProjectVersionPending?: boolean;
    onDeleteProjectVersion?: (projectVersion: number, onSuccess: () => void) => void;
    onRestoreProjectVersion?: (projectVersion: number, onSuccess: () => void) => void;
    onSheetOpenChange: (open: boolean) => void;
    projectId?: number;
    projectVersions: ProjectVersion[];
    restoreProjectVersionPending?: boolean;
    sheetOpen: boolean;
    title?: string;
    unpublishedChanges?: boolean;
}

const ProjectVersionHistorySheet = ({
    deleteProjectVersionPending,
    onDeleteProjectVersion,
    onRestoreProjectVersion,
    onSheetOpenChange,
    projectId,
    projectVersions,
    restoreProjectVersionPending,
    sheetOpen,
    title = 'Project Version History',
    unpublishedChanges,
}: ProjectVersionHistorySheetProps) => {
    const [deleteCandidateVersion, setDeleteCandidateVersion] = useState<number | undefined>();
    const [restoreConfirmationOpen, setRestoreConfirmationOpen] = useState(false);
    const [selectedVersion, setSelectedVersion] = useState<number | undefined>();

    const {
        apps: appsLeavingDraft,
        error: appsLeavingDraftError,
        hiddenAppsCount,
        loading: appsLeavingDraftLoading,
    } = useAppsLeavingDraft({
        enabled: restoreConfirmationOpen && projectId !== undefined,
        projectId: projectId ?? 0,
        projectVersion: selectedVersion,
    });

    const versionActionsAvailable =
        projectId !== undefined && onDeleteProjectVersion !== undefined && onRestoreProjectVersion !== undefined;

    const handleDeleteConfirm = () => {
        if (deleteCandidateVersion === undefined || !onDeleteProjectVersion) {
            return;
        }

        onDeleteProjectVersion(deleteCandidateVersion, () => {
            if (selectedVersion === deleteCandidateVersion) {
                setSelectedVersion(undefined);
            }

            setDeleteCandidateVersion(undefined);
        });
    };

    const handleRestoreConfirm = () => {
        if (selectedVersion === undefined || !onRestoreProjectVersion) {
            return;
        }

        onRestoreProjectVersion(selectedVersion, () => {
            setRestoreConfirmationOpen(false);

            onSheetOpenChange(false);
        });
    };

    return (
        <Sheet onOpenChange={onSheetOpenChange} open={sheetOpen}>
            <SheetContent
                className="top-3 right-4 bottom-4 flex h-auto flex-col gap-0 rounded-md bg-surface-neutral-secondary p-0 sm:max-w-workflow-sidebar-project-version-history-sheet-width"
                onFocusOutside={(event) => event.preventDefault()}
                onPointerDownOutside={(event) => event.preventDefault()}
            >
                <header className="flex w-full shrink-0 items-center justify-between gap-x-3 rounded-t-md border-b border-b-border/50 bg-surface-neutral-primary p-3">
                    <div className="flex items-center gap-x-2">
                        <HistoryIcon className="size-5" />

                        <SheetTitle className="text-lg font-semibold">{title}</SheetTitle>
                    </div>

                    <SheetCloseButton />
                </header>

                <VersionHistoryTimeline
                    ariaLabel="Project versions"
                    items={projectVersions.map((projectVersion) => ({
                        description: projectVersion.description,
                        published: projectVersion.status === ProjectStatus.Published,
                        publishedDate: projectVersion.publishedDate,
                        version: projectVersion.version!,
                    }))}
                    onSelectVersion={setSelectedVersion}
                    renderActions={
                        versionActionsAvailable
                            ? ({published, version}) => (
                                  <DropdownMenu>
                                      <DropdownMenuTrigger asChild>
                                          <Button
                                              aria-label={`Version ${version} actions`}
                                              className="size-6"
                                              icon={<EllipsisVerticalIcon />}
                                              onClick={(event) => event.stopPropagation()}
                                              onKeyDown={(event) => event.stopPropagation()}
                                              size="icon"
                                              variant="ghost"
                                          />
                                      </DropdownMenuTrigger>

                                      <DropdownMenuContent align="end" onClick={(event) => event.stopPropagation()}>
                                          <DropdownMenuItem
                                              icon={<DownloadIcon />}
                                              label="Export"
                                              onClick={() =>
                                                  (window.location.href = `/api/automation/internal/projects/${projectId}/export?projectVersion=${version}`)
                                              }
                                          />

                                          {published && (
                                              <>
                                                  <DropdownMenuSeparator />

                                                  <DropdownMenuItem
                                                      icon={<Trash2Icon />}
                                                      label="Delete"
                                                      onClick={() => setDeleteCandidateVersion(version)}
                                                      variant="destructive"
                                                  />
                                              </>
                                          )}
                                      </DropdownMenuContent>
                                  </DropdownMenu>
                              )
                            : undefined
                    }
                    renderChanges={({published, version}) =>
                        projectId !== undefined && (
                            <ProjectVersionWorkflowChanges
                                draft={!published}
                                expanded
                                projectId={projectId}
                                projectVersion={version}
                            />
                        )
                    }
                    selectedVersion={selectedVersion}
                    unpublishedChanges={unpublishedChanges}
                />

                <footer className="flex shrink-0 justify-end gap-x-2 rounded-b-md border-t border-t-border/50 bg-surface-neutral-primary p-3">
                    <Button label="Cancel" onClick={() => onSheetOpenChange(false)} variant="outline" />

                    {versionActionsAvailable && (
                        <Button
                            disabled={selectedVersion === undefined || restoreProjectVersionPending}
                            icon={restoreProjectVersionPending ? <LoadingIcon /> : <CheckIcon />}
                            label="Apply selected version"
                            onClick={() => setRestoreConfirmationOpen(true)}
                        />
                    )}
                </footer>
            </SheetContent>

            {restoreConfirmationOpen && selectedVersion !== undefined && (
                <AlertDialog
                    confirmButtonVariant="default"
                    confirmDisabled={appsLeavingDraftLoading || appsLeavingDraftError}
                    confirmLabel="Apply"
                    description={
                        <>
                            {`The current draft will be replaced by the workflows of version V${selectedVersion}. Unpublished changes in the draft will be lost.`}

                            {appsLeavingDraft.length > 0 && (
                                <>
                                    <span className="mt-2 block">
                                        {`Version V${selectedVersion} does not have these apps, so they leave the draft:`}
                                    </span>

                                    <span aria-label="Apps that leave the draft" className="mt-1 block" role="list">
                                        {appsLeavingDraft.map((app) => (
                                            <span className="block" key={app.appId} role="listitem">
                                                <span className="font-medium">{app.name}</span>

                                                {app.neverPublished && ' (Never published: it will be lost)'}
                                            </span>
                                        ))}
                                    </span>
                                </>
                            )}

                            {hiddenAppsCount > 0 && (
                                <span className="mt-2 block">
                                    {`Version V${selectedVersion} does not have ${hiddenAppsCount} ${hiddenAppsCount === 1 ? 'app that you cannot view, so it leaves' : 'apps that you cannot view, so they leave'} the draft. An app that was never published is lost.`}
                                </span>
                            )}

                            {appsLeavingDraftError && (
                                <span className="mt-2 block text-content-destructive-primary" role="alert">
                                    The apps that leave the draft could not be checked. Close this dialog and try again.
                                </span>
                            )}
                        </>
                    }
                    isPending={restoreProjectVersionPending}
                    onCancel={() => setRestoreConfirmationOpen(false)}
                    onConfirm={handleRestoreConfirm}
                    open
                    title={`Apply version V${selectedVersion}?`}
                />
            )}

            {deleteCandidateVersion !== undefined && (
                <AlertDialog
                    description={`This action cannot be undone. This will permanently delete version V${deleteCandidateVersion} and its workflows.`}
                    isPending={deleteProjectVersionPending}
                    onCancel={() => setDeleteCandidateVersion(undefined)}
                    onConfirm={handleDeleteConfirm}
                    open
                    title={`Delete version V${deleteCandidateVersion}?`}
                />
            )}
        </Sheet>
    );
};

export default ProjectVersionHistorySheet;

import AlertDialog from '@/components/AlertDialog';
import Badge from '@/components/Badge/Badge';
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
import AiSkillDeleteAlertDialog from '@/pages/automation/ai/skills/components/AiSkillDeleteAlertDialog';
import AiSkillUsageList from '@/pages/automation/ai/skills/components/AiSkillUsageList';
import AiSkillVersionChanges from '@/pages/automation/ai/skills/components/AiSkillVersionChanges';
import AiSkillVersionCompareDialog from '@/pages/automation/ai/skills/components/AiSkillVersionCompareDialog';
import useAiSkillVersionHistory from '@/pages/automation/ai/skills/hooks/useAiSkillVersionHistory';
import VersionHistoryTimeline from '@/shared/components/version-history/VersionHistoryTimeline';
import {AiSkillVersion} from '@/shared/middleware/graphql';
import {EllipsisVerticalIcon, GitCompareIcon, HistoryIcon, RotateCcwIcon, Trash2Icon} from 'lucide-react';

const AiSkillVersionSummary = ({createdBy, latest, restoredFromVersion}: AiSkillVersion) => (
    <>
        {latest && <Badge label="Latest" styleType="success-outline" weight="semibold" />}

        {restoredFromVersion != null && (
            <Badge label={`Restored from version ${restoredFromVersion}`} styleType="secondary-filled" />
        )}

        <span className="text-sm">{createdBy}</span>
    </>
);

interface AiSkillVersionHistorySheetProps {
    onClose: () => void;
    onRestored?: () => void;
    skillId: string;
    skillName: string;
    unsavedChanges?: boolean;
}

const AiSkillVersionHistorySheet = ({
    onClose,
    onRestored,
    skillId,
    skillName,
    unsavedChanges,
}: AiSkillVersionHistorySheetProps) => {
    const {
        comparison,
        deleteCandidateVersion,
        getPreviousVersion,
        handleCompareClick,
        handleDeleteConfirm,
        handleRestoreConfirm,
        isDeletePending,
        isRestorePending,
        isUsagesError,
        isUsagesLoading,
        isVersionsError,
        isVersionsLoading,
        restoreCandidateVersion,
        setComparison,
        setDeleteCandidateVersion,
        setRestoreCandidateVersion,
        usages,
        versions,
    } = useAiSkillVersionHistory({onRestored, skillId});

    const versionsByNumber = new Map(versions.map((skillVersion) => [skillVersion.version, skillVersion]));

    const unused =
        usages !== undefined &&
        usages.published.length + usages.drafts.length + usages.hiddenPublishedCount + usages.hiddenDraftCount === 0;

    return (
        <Sheet onOpenChange={(open) => !open && onClose()} open>
            <SheetContent
                className="top-3 right-4 bottom-4 flex h-auto flex-col gap-0 rounded-md bg-surface-neutral-secondary p-0 sm:max-w-workflow-sidebar-project-version-history-sheet-width"
                onFocusOutside={(event) => event.preventDefault()}
                onPointerDownOutside={(event) => event.preventDefault()}
            >
                <header className="flex w-full shrink-0 items-center justify-between gap-x-3 rounded-t-md border-b border-b-border/50 bg-surface-neutral-primary p-3">
                    <div className="flex min-w-0 items-center gap-x-2">
                        <HistoryIcon className="size-5 shrink-0" />

                        <SheetTitle className="truncate text-lg font-semibold">{`Version history of ${skillName}`}</SheetTitle>
                    </div>

                    <SheetCloseButton />
                </header>

                {isVersionsError && (
                    <p className="flex-1 p-3 text-sm text-content-destructive">Couldn&apos;t load the versions.</p>
                )}

                {isVersionsLoading && (
                    <div className="flex flex-1 justify-center p-3">
                        <LoadingIcon />
                    </div>
                )}

                {!isVersionsError && !isVersionsLoading && (
                    <VersionHistoryTimeline
                        ariaLabel="Skill versions"
                        items={versions.map((skillVersion) => ({
                            description: skillVersion.description,
                            published: true,
                            publishedDate: new Date(skillVersion.createdDate),
                            version: skillVersion.version,
                        }))}
                        renderActions={({version}) => {
                            const latest = versionsByNumber.get(version)?.latest;

                            if (versions.length < 2) {
                                return null;
                            }

                            return (
                                <DropdownMenu>
                                    <DropdownMenuTrigger asChild>
                                        <Button
                                            aria-label={`Version ${version} actions`}
                                            className="size-6"
                                            icon={<EllipsisVerticalIcon />}
                                            size="icon"
                                            variant="ghost"
                                        />
                                    </DropdownMenuTrigger>

                                    <DropdownMenuContent align="end">
                                        <DropdownMenuItem
                                            icon={<GitCompareIcon />}
                                            label={latest ? 'Compare with previous' : 'Compare with latest'}
                                            onClick={() => handleCompareClick(version)}
                                        />

                                        {!latest && (
                                            <>
                                                <DropdownMenuItem
                                                    icon={<RotateCcwIcon />}
                                                    label="Restore"
                                                    onClick={() => setRestoreCandidateVersion(version)}
                                                />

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
                            );
                        }}
                        renderChanges={({version}) => {
                            const previousVersion = getPreviousVersion(version);

                            if (previousVersion === undefined) {
                                return (
                                    <p className="text-sm text-content-neutral-secondary">
                                        There is no earlier version to compare with.
                                    </p>
                                );
                            }

                            return (
                                <AiSkillVersionChanges
                                    baseVersion={previousVersion}
                                    onFileClick={(path) => setComparison({baseVersion: previousVersion, path, version})}
                                    skillId={skillId}
                                    version={version}
                                />
                            );
                        }}
                        renderSummary={({version}) => {
                            const skillVersion = versionsByNumber.get(version);

                            return skillVersion && <AiSkillVersionSummary {...skillVersion} />;
                        }}
                    />
                )}

                <section
                    aria-label="Used by"
                    className="max-h-1/3 shrink-0 overflow-y-auto rounded-b-md border-t border-t-border/50 bg-surface-neutral-primary p-3"
                >
                    <h3 className="mb-2 text-sm font-semibold">Used by</h3>

                    {isUsagesLoading && <LoadingIcon />}

                    {isUsagesError && (
                        <p className="text-sm text-content-destructive">
                            Couldn&apos;t load the workflows that use this skill.
                        </p>
                    )}

                    {unused && <p className="text-sm text-content-neutral-secondary">No workflow uses this skill.</p>}

                    {usages && !unused && <AiSkillUsageList usages={usages} />}
                </section>
            </SheetContent>

            {comparison && (
                <AiSkillVersionCompareDialog
                    initialBaseVersion={comparison.baseVersion}
                    initialPath={comparison.path}
                    initialVersion={comparison.version}
                    onClose={() => setComparison(undefined)}
                    skillId={skillId}
                    versions={versions}
                />
            )}

            {restoreCandidateVersion !== undefined && (
                <AlertDialog
                    confirmButtonVariant="default"
                    confirmLabel="Restore"
                    description={`This creates a new latest version with the content of version ${restoreCandidateVersion}. No version is lost.${
                        unsavedChanges ? ' Your unsaved changes will be lost.' : ''
                    }`}
                    isPending={isRestorePending}
                    onCancel={() => setRestoreCandidateVersion(undefined)}
                    onConfirm={handleRestoreConfirm}
                    open
                    title={`Restore version ${restoreCandidateVersion}?`}
                />
            )}

            {deleteCandidateVersion !== undefined && (
                <AiSkillDeleteAlertDialog
                    isPending={isDeletePending}
                    onClose={() => setDeleteCandidateVersion(undefined)}
                    onDelete={handleDeleteConfirm}
                    skillId={skillId}
                    version={deleteCandidateVersion}
                />
            )}
        </Sheet>
    );
};

export default AiSkillVersionHistorySheet;

import {Dialog, DialogBody, DialogContent, DialogHeader, DialogMain} from '@/components/Dialog';
import LoadingIcon from '@/components/LoadingIcon';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/Select/Select';
import AiSkillFileChangeList from '@/pages/automation/ai/skills/components/AiSkillFileChangeList';
import {getFileLanguage} from '@/pages/automation/ai/skills/hooks/useAiSkillDetail';
import useAiSkillFileChanges from '@/pages/automation/ai/skills/hooks/useAiSkillFileChanges';
import {AiSkillFileChangeI} from '@/pages/automation/ai/skills/utils/getAiSkillFileChanges';
import MonacoEditorLoader from '@/shared/components/MonacoEditorLoader';
import {AiSkillVersion, useAiSkillVersionFileContentQuery} from '@/shared/middleware/graphql';
import {ArrowRightIcon} from 'lucide-react';
import {Suspense, lazy, useState} from 'react';

const MonacoDiffEditorWrapper = lazy(() => import('@/shared/components/MonacoDiffEditorWrapper'));

interface AiSkillFileDiffProps {
    baseVersion: number;
    change: AiSkillFileChangeI;
    skillId: string;
    version: number;
}

const AiSkillFileDiff = ({baseVersion, change, skillId, version}: AiSkillFileDiffProps) => {
    const {binary, changeType, path} = change;

    const {
        data: originalData,
        isError: isOriginalError,
        isLoading: isOriginalLoading,
    } = useAiSkillVersionFileContentQuery(
        {id: skillId, path, version: baseVersion},
        {enabled: !binary && changeType !== 'added'}
    );

    const {
        data: modifiedData,
        isError: isModifiedError,
        isLoading: isModifiedLoading,
    } = useAiSkillVersionFileContentQuery({id: skillId, path, version}, {enabled: !binary && changeType !== 'removed'});

    if (binary) {
        return <p className="p-4 text-sm text-content-neutral-secondary">{`Binary or large file ${changeType}`}</p>;
    }

    if (isOriginalError || isModifiedError) {
        return <p className="p-4 text-sm text-content-destructive">Couldn&apos;t load the file.</p>;
    }

    if (isOriginalLoading || isModifiedLoading) {
        return <MonacoEditorLoader />;
    }

    return (
        <Suspense fallback={<MonacoEditorLoader />}>
            <MonacoDiffEditorWrapper
                language={path.toLowerCase().endsWith('.md') ? 'markdown' : getFileLanguage(path)}
                modified={modifiedData?.aiSkillVersionFileContent ?? ''}
                original={originalData?.aiSkillVersionFileContent ?? ''}
            />
        </Suspense>
    );
};

interface VersionSelectProps {
    ariaLabel: string;
    onVersionChange: (version: number) => void;
    version: number;
    versions: AiSkillVersion[];
}

const VersionSelect = ({ariaLabel, onVersionChange, version, versions}: VersionSelectProps) => (
    <Select onValueChange={(value) => onVersionChange(Number(value))} value={String(version)}>
        <SelectTrigger aria-label={ariaLabel} className="w-40">
            <SelectValue />
        </SelectTrigger>

        <SelectContent>
            {versions.map((skillVersion) => (
                <SelectItem key={skillVersion.version} value={String(skillVersion.version)}>
                    {`V${skillVersion.version}${skillVersion.latest ? ' (latest)' : ''}`}
                </SelectItem>
            ))}
        </SelectContent>
    </Select>
);

interface AiSkillVersionCompareDialogProps {
    initialBaseVersion: number;
    initialPath?: string;
    initialVersion: number;
    onClose: () => void;
    skillId: string;
    versions: AiSkillVersion[];
}

const AiSkillVersionCompareDialog = ({
    initialBaseVersion,
    initialPath,
    initialVersion,
    onClose,
    skillId,
    versions,
}: AiSkillVersionCompareDialogProps) => {
    const [baseVersion, setBaseVersion] = useState(initialBaseVersion);
    const [selectedPath, setSelectedPath] = useState(initialPath);
    const [version, setVersion] = useState(initialVersion);

    const {changes, isError, isLoading} = useAiSkillFileChanges({baseVersion, skillId, version});

    const selectedChange =
        changes.find((change) => change.path === selectedPath) ??
        changes.find((change) => change.changeType === 'changed') ??
        changes[0];

    return (
        <Dialog onOpenChange={(isOpen) => !isOpen && onClose()} open>
            <DialogContent className="sm:w-[min(1400px,calc(100vw-4rem))]" size="xl">
                <DialogMain>
                    <DialogHeader description="See which files differ between two versions." title="Compare versions" />

                    <DialogBody>
                        <div className="flex flex-col gap-4">
                            <div className="flex items-center gap-2">
                                <VersionSelect
                                    ariaLabel="Base version"
                                    onVersionChange={setBaseVersion}
                                    version={baseVersion}
                                    versions={versions}
                                />

                                <ArrowRightIcon className="size-4 text-content-neutral-secondary" />

                                <VersionSelect
                                    ariaLabel="Compared version"
                                    onVersionChange={setVersion}
                                    version={version}
                                    versions={versions}
                                />
                            </div>

                            {isError && (
                                <p className="py-4 text-sm text-content-destructive">Couldn&apos;t load the changes.</p>
                            )}

                            {!isError && isLoading && (
                                <div className="flex justify-center py-4">
                                    <LoadingIcon />
                                </div>
                            )}

                            {!isError && !isLoading && !selectedChange && (
                                <p className="py-4 text-sm text-content-neutral-secondary">
                                    The files of these versions are the same.
                                </p>
                            )}

                            {!isError && !isLoading && selectedChange && (
                                <div className="flex h-[65vh] gap-4">
                                    <div className="w-72 shrink-0 overflow-y-auto">
                                        <AiSkillFileChangeList
                                            changes={changes}
                                            onFileClick={setSelectedPath}
                                            selectedPath={selectedChange.path}
                                        />
                                    </div>

                                    <div className="min-w-0 flex-1">
                                        <AiSkillFileDiff
                                            baseVersion={baseVersion}
                                            change={selectedChange}
                                            key={`${baseVersion}-${version}-${selectedChange.path}`}
                                            skillId={skillId}
                                            version={version}
                                        />
                                    </div>
                                </div>
                            )}
                        </div>
                    </DialogBody>
                </DialogMain>
            </DialogContent>
        </Dialog>
    );
};

export default AiSkillVersionCompareDialog;

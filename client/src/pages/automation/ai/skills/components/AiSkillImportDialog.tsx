import Button from '@/components/Button/Button';
import {
    Dialog,
    DialogBody,
    DialogCancelButton,
    DialogContent,
    DialogFooter,
    DialogHeader,
    DialogMain,
} from '@/components/Dialog';
import {Input} from '@/components/Input/Input';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/Select/Select';
import {Checkbox} from '@/components/ui/checkbox';
import {Label} from '@/components/ui/label';
import useAiSkillImportForm, {NO_CONNECTION} from '@/pages/automation/ai/skills/hooks/useAiSkillImportForm';
import {formatBytes} from '@/pages/automation/asset-files/utils/assetFileFormat';
import {AiSkillImportCandidate} from '@/shared/middleware/graphql';
import {FolderGitIcon} from 'lucide-react';

const MAX_IMPORTED_SKILLS = 20;

interface AiSkillImportCandidateItemProps {
    candidate: AiSkillImportCandidate;
    checked: boolean;
    disabled: boolean;
    onToggle: (path: string) => void;
}

const AiSkillImportCandidateItem = ({candidate, checked, disabled, onToggle}: AiSkillImportCandidateItemProps) => {
    const {description, fileCount, name, path, problem, scriptCount, size} = candidate;

    const checkboxId = `import-skill-${path}`;

    return (
        <li className="flex items-start gap-3 rounded-md border border-stroke-neutral-secondary px-3 py-2">
            <Checkbox
                checked={checked}
                className="mt-0.5"
                disabled={!!problem || disabled}
                id={checkboxId}
                onCheckedChange={() => onToggle(path)}
            />

            <div className="flex min-w-0 flex-1 flex-col gap-1">
                <Label htmlFor={checkboxId}>{name}</Label>

                {description && (
                    <p className="line-clamp-2 text-xs text-content-neutral-secondary" title={description}>
                        {description}
                    </p>
                )}

                <p className="truncate text-xs text-content-neutral-tertiary">
                    {`${path || 'Repository root'} · ${fileCount} ${fileCount === 1 ? 'file' : 'files'} · ${formatBytes(size)}`}
                </p>

                {scriptCount > 0 && (
                    <p className="text-xs text-content-warning-primary">
                        {`Contains ${scriptCount} ${scriptCount === 1 ? 'script' : 'scripts'} that an agent can run. Read ${scriptCount === 1 ? 'it' : 'them'} before you use the skill.`}
                    </p>
                )}

                {problem && <p className="text-xs text-content-destructive">{problem}</p>}
            </div>
        </li>
    );
};

interface AiSkillImportDialogProps {
    onCreated?: (createdSkillId: string | null) => void;
    onOpenChange: (open: boolean) => void;
}

const AiSkillImportDialog = ({onCreated, onOpenChange}: AiSkillImportDialogProps) => {
    const {
        branch,
        connectionId,
        connections,
        handleBack,
        handleFind,
        handleImport,
        handlePathToggle,
        isImportPending,
        isPreviewLoading,
        linked,
        path,
        preview,
        previewError,
        repository,
        selectedPaths,
        setBranch,
        setConnectionId,
        setLinked,
        setPath,
        setRepository,
    } = useAiSkillImportForm({
        onSuccess: (createdSkillId) => {
            onOpenChange(false);
            onCreated?.(createdSkillId);
        },
    });

    const description = preview
        ? `${preview.repositoryOwner}/${preview.repositoryName}, branch ${preview.branch}, commit ${preview.commitSha.slice(0, 7)}`
        : 'Choose skills from a repository. Nothing is saved until you import them.';

    return (
        <Dialog onOpenChange={onOpenChange} open>
            <DialogContent size="md">
                <DialogMain>
                    <DialogHeader description={description} icon={<FolderGitIcon />} title="Import from GitHub" />

                    <DialogBody>
                        {preview ? (
                            <div className="flex flex-col gap-4">
                                <ul aria-label="Skills" className="flex max-h-[50vh] flex-col gap-2 overflow-y-auto">
                                    {preview.candidates.map((candidate) => {
                                        const checked = selectedPaths.includes(candidate.path);

                                        return (
                                            <AiSkillImportCandidateItem
                                                candidate={candidate}
                                                checked={checked}
                                                disabled={!checked && selectedPaths.length >= MAX_IMPORTED_SKILLS}
                                                key={candidate.path}
                                                onToggle={handlePathToggle}
                                            />
                                        );
                                    })}
                                </ul>

                                <div className="flex items-start gap-3">
                                    <Checkbox
                                        checked={linked}
                                        id="import-linked"
                                        onCheckedChange={(checked) => setLinked(checked === true)}
                                    />

                                    <div className="flex flex-col gap-1">
                                        <Label htmlFor="import-linked">Keep linked to the repository</Label>

                                        <p className="text-xs text-content-neutral-secondary">
                                            ByteChef shows when the repository has a newer version. Nothing changes
                                            until you accept it.
                                        </p>
                                    </div>
                                </div>
                            </div>
                        ) : (
                            <form
                                className="flex flex-col gap-4"
                                id="find-skills-form"
                                onSubmit={(event) => {
                                    event.preventDefault();

                                    handleFind();
                                }}
                            >
                                <div className="flex flex-col gap-2">
                                    <Label htmlFor="import-repository">Repository</Label>

                                    <Input
                                        id="import-repository"
                                        onChange={(event) => setRepository(event.target.value)}
                                        placeholder="owner/name or https://github.com/owner/name"
                                        value={repository}
                                    />
                                </div>

                                <div className="grid grid-cols-2 gap-4">
                                    <div className="flex flex-col gap-2">
                                        <Label htmlFor="import-branch">Branch</Label>

                                        <Input
                                            id="import-branch"
                                            onChange={(event) => setBranch(event.target.value)}
                                            placeholder="Default branch"
                                            value={branch}
                                        />
                                    </div>

                                    <div className="flex flex-col gap-2">
                                        <Label htmlFor="import-path">Folder</Label>

                                        <Input
                                            id="import-path"
                                            onChange={(event) => setPath(event.target.value)}
                                            placeholder="Whole repository"
                                            value={path}
                                        />
                                    </div>
                                </div>

                                <div className="flex flex-col gap-2">
                                    <Label htmlFor="import-connection">Connection</Label>

                                    <Select onValueChange={setConnectionId} value={connectionId}>
                                        <SelectTrigger id="import-connection">
                                            <SelectValue />
                                        </SelectTrigger>

                                        <SelectContent>
                                            <SelectItem value={NO_CONNECTION}>
                                                None, the repository is public
                                            </SelectItem>

                                            {connections.map((connection) => (
                                                <SelectItem key={connection.id} value={String(connection.id)}>
                                                    {connection.name}
                                                </SelectItem>
                                            ))}
                                        </SelectContent>
                                    </Select>

                                    <p className="text-xs text-content-neutral-secondary">
                                        A private repository needs a GitHub connection.
                                    </p>
                                </div>

                                {!!previewError && !isPreviewLoading && (
                                    <p className="text-sm text-content-destructive" role="alert">
                                        {previewError instanceof Error
                                            ? previewError.message
                                            : 'The repository could not be read.'}
                                    </p>
                                )}
                            </form>
                        )}
                    </DialogBody>

                    <DialogFooter>
                        {preview ? (
                            <Button disabled={isImportPending} label="Back" onClick={handleBack} variant="outline" />
                        ) : (
                            <DialogCancelButton />
                        )}

                        {preview ? (
                            <Button
                                disabled={selectedPaths.length === 0 || isImportPending}
                                label={
                                    isImportPending
                                        ? 'Importing...'
                                        : `Import${selectedPaths.length > 1 ? ` (${selectedPaths.length})` : ''}`
                                }
                                onClick={handleImport}
                            />
                        ) : (
                            <Button
                                disabled={!repository.trim() || isPreviewLoading}
                                form="find-skills-form"
                                label={isPreviewLoading ? 'Finding...' : 'Find skills'}
                                type="submit"
                            />
                        )}
                    </DialogFooter>
                </DialogMain>
            </DialogContent>
        </Dialog>
    );
};

export default AiSkillImportDialog;

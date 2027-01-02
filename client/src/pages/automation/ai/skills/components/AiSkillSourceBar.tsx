import Button from '@/components/Button/Button';
import AiSkillUpdateDialog from '@/pages/automation/ai/skills/components/AiSkillUpdateDialog';
import useAiSkillSource from '@/pages/automation/ai/skills/hooks/useAiSkillSource';
import {FolderGitIcon} from 'lucide-react';
import {useState} from 'react';

interface AiSkillSourceBarProps {
    onUpdated: () => void;
    skillId: string;
    unsavedChanges: boolean;
}

const AiSkillSourceBar = ({onUpdated, skillId, unsavedChanges}: AiSkillSourceBarProps) => {
    const [showUpdateDialog, setShowUpdateDialog] = useState(false);

    const {checkError, handleCheck, handleUnlink, isCheckPending, isUnlinkPending, source} = useAiSkillSource(skillId);

    if (!source) {
        return null;
    }

    const {branch, checkedDate, commitSha, path, repositoryName, repositoryOwner, updateAvailable} = source;

    const repositoryPath = [repositoryOwner, repositoryName, 'tree', commitSha, ...path.split('/').filter(Boolean)]
        .map(encodeURIComponent)
        .join('/');

    let status = `Up to date, checked ${new Date(checkedDate).toLocaleString()}`;

    if (checkError) {
        status = checkError instanceof Error ? checkError.message : "Couldn't check for updates.";
    } else if (updateAvailable) {
        status = 'The repository has a newer version.';
    }

    return (
        <div className="flex items-center gap-3 border-b border-b-border/50 px-3 py-2 text-sm">
            <FolderGitIcon className="size-4 shrink-0 text-content-neutral-secondary" />

            <div className="flex min-w-0 flex-1 flex-col">
                <a
                    className="truncate font-medium hover:underline"
                    href={`https://github.com/${repositoryPath}`}
                    rel="noreferrer"
                    target="_blank"
                >
                    {`${repositoryOwner}/${repositoryName}${path ? `/${path}` : ''} (${branch})`}
                </a>

                <span
                    className={
                        checkError ? 'text-xs text-content-destructive' : 'text-xs text-content-neutral-secondary'
                    }
                >
                    {status}
                </span>
            </div>

            {updateAvailable && <Button label="Review update" onClick={() => setShowUpdateDialog(true)} size="sm" />}

            <Button
                disabled={isCheckPending}
                label={isCheckPending ? 'Checking...' : 'Check for updates'}
                onClick={handleCheck}
                size="sm"
                variant="outline"
            />

            <Button disabled={isUnlinkPending} label="Unlink" onClick={handleUnlink} size="sm" variant="ghost" />

            {showUpdateDialog && (
                <AiSkillUpdateDialog
                    onClose={() => setShowUpdateDialog(false)}
                    onUpdated={onUpdated}
                    skillId={skillId}
                    unsavedChanges={unsavedChanges}
                />
            )}
        </div>
    );
};

export default AiSkillSourceBar;

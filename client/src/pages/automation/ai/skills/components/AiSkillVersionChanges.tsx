import LoadingIcon from '@/components/LoadingIcon';
import AiSkillFileChangeList from '@/pages/automation/ai/skills/components/AiSkillFileChangeList';
import useAiSkillFileChanges from '@/pages/automation/ai/skills/hooks/useAiSkillFileChanges';

interface AiSkillVersionChangesProps {
    baseVersion: number;
    onFileClick: (path: string) => void;
    skillId: string;
    version: number;
}

const AiSkillVersionChanges = ({baseVersion, onFileClick, skillId, version}: AiSkillVersionChangesProps) => {
    const {changes, isError, isLoading} = useAiSkillFileChanges({baseVersion, skillId, version});

    if (isError) {
        return <p className="text-sm text-content-destructive">Couldn&apos;t load the changes.</p>;
    }

    if (isLoading) {
        return (
            <div className="flex justify-center py-2">
                <LoadingIcon />
            </div>
        );
    }

    return (
        <div className="flex flex-col gap-2">
            <p className="text-sm text-content-neutral-secondary">
                {changes.length === 0
                    ? `No changed files since version ${baseVersion}.`
                    : `Changes since version ${baseVersion}`}
            </p>

            {changes.length > 0 && <AiSkillFileChangeList changes={changes} onFileClick={onFileClick} />}
        </div>
    );
};

export default AiSkillVersionChanges;

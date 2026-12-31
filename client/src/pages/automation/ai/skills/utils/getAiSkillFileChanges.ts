import {AiSkillVersionFile} from '@/shared/middleware/graphql';

export type AiSkillFileChangeType = 'added' | 'changed' | 'removed';

export interface AiSkillFileChangeI {
    binary: boolean;
    changeType: AiSkillFileChangeType;
    path: string;
}

export default function getAiSkillFileChanges(
    baseFiles: AiSkillVersionFile[],
    files: AiSkillVersionFile[]
): AiSkillFileChangeI[] {
    const baseFilesByPath = new Map(baseFiles.map((file) => [file.path, file]));
    const paths = new Set(files.map((file) => file.path));

    const changes: AiSkillFileChangeI[] = [];

    for (const file of files) {
        const baseFile = baseFilesByPath.get(file.path);

        if (!baseFile) {
            changes.push({binary: file.binary, changeType: 'added', path: file.path});
        } else if (baseFile.contentHash !== file.contentHash) {
            changes.push({binary: baseFile.binary || file.binary, changeType: 'changed', path: file.path});
        }
    }

    for (const baseFile of baseFiles) {
        if (!paths.has(baseFile.path)) {
            changes.push({binary: baseFile.binary, changeType: 'removed', path: baseFile.path});
        }
    }

    return changes.sort((firstChange, secondChange) => firstChange.path.localeCompare(secondChange.path));
}

import {type ProjectPullResultI} from '@/shared/edition/project-git/projectGitApi';
import {toast} from 'sonner';

export default function showProjectPullResult({publishBlockers}: ProjectPullResultI) {
    if (publishBlockers.length === 0) {
        toast('Project pulled from git repository successfully.');

        return;
    }

    toast.warning('Project pulled from git repository, but not published.', {
        description: publishBlockers.join('\n'),
    });
}

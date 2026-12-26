import getAppPath from '@/pages/automation/apps/utils/getAppPath';

interface ProjectAppI {
    id: string;
    projectId: string;
}

export interface ProjectAppSummaryI {
    count: number;
    firstAppPath: string;
}

const getProjectAppSummaries = (apps: ProjectAppI[]): Map<number, ProjectAppSummaryI> => {
    const summaries = new Map<number, ProjectAppSummaryI>();

    for (const app of apps) {
        const appProjectId = +app.projectId;
        const summary = summaries.get(appProjectId);

        if (summary) {
            summary.count += 1;
        } else {
            summaries.set(appProjectId, {count: 1, firstAppPath: getAppPath(app)});
        }
    }

    return summaries;
};

export default getProjectAppSummaries;

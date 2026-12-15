import getDataSyncPath from '@/pages/automation/data-syncs/utils/getDataSyncPath';

interface ProjectDataSyncI {
    id: string;
    projectId: string;
}

export interface ProjectDataSyncSummaryI {
    count: number;
    firstDataSyncPath: string;
}

const getProjectDataSyncSummaries = (dataSyncs: ProjectDataSyncI[]): Map<number, ProjectDataSyncSummaryI> => {
    const summaries = new Map<number, ProjectDataSyncSummaryI>();

    for (const dataSync of dataSyncs) {
        const dataSyncProjectId = +dataSync.projectId;
        const summary = summaries.get(dataSyncProjectId);

        if (summary) {
            summary.count += 1;
        } else {
            summaries.set(dataSyncProjectId, {count: 1, firstDataSyncPath: getDataSyncPath(dataSync)});
        }
    }

    return summaries;
};

export default getProjectDataSyncSummaries;

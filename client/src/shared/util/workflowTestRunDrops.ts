const workflowTestRunDrops = new Set<() => void>();

export const dropWorkflowTestRuns = () => {
    for (const dropWorkflowTestRun of [...workflowTestRunDrops]) {
        dropWorkflowTestRun();
    }
};

export const registerWorkflowTestRunDrop = (dropWorkflowTestRun: () => void) => {
    workflowTestRunDrops.add(dropWorkflowTestRun);

    return () => {
        workflowTestRunDrops.delete(dropWorkflowTestRun);
    };
};

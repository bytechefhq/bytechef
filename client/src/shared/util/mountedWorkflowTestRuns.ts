interface MountedWorkflowTestRunI {
    drop: () => void;
    isWorking: () => boolean;
}

const mountedWorkflowTestRuns = new Set<MountedWorkflowTestRunI>();

export const dropWorkflowTestRuns = () => {
    for (const {drop} of [...mountedWorkflowTestRuns]) {
        drop();
    }
};

export const hasWorkingWorkflowTestRun = () =>
    [...mountedWorkflowTestRuns].some((mountedWorkflowTestRun) => mountedWorkflowTestRun.isWorking());

export const registerWorkflowTestRun = (mountedWorkflowTestRun: MountedWorkflowTestRunI) => {
    mountedWorkflowTestRuns.add(mountedWorkflowTestRun);

    return () => {
        mountedWorkflowTestRuns.delete(mountedWorkflowTestRun);
    };
};

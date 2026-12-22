import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import {usePersistJobId} from '@/shared/hooks/usePersistJobId';
import {JobStatusEnum, WorkflowTestExecution} from '@/shared/middleware/platform/workflow/test';
import {dropWorkflowTestRuns, hasWorkingWorkflowTestRun} from '@/shared/util/mountedWorkflowTestRuns';
import {reportFailedTestRunStop} from '@/shared/util/reportFailedTestRunStop';
import {stopWorkflowTestRun} from '@/shared/util/stopWorkflowTestRun';
import {useCallback, useEffect, useRef, useState} from 'react';
import {useBlocker} from 'react-router-dom';
import {useShallow} from 'zustand/react/shallow';

const getWorkingJobId = (workflowTestExecution?: WorkflowTestExecution) => {
    const {id, status} = workflowTestExecution?.job ?? {};

    return status === JobStatusEnum.Created || status === JobStatusEnum.Started ? id : undefined;
};

export function useWorkflowTestRunGuard(workflowId?: string, currentEnvironmentId?: number) {
    const [showLeaveDialog, setShowLeaveDialog] = useState(false);
    const [pendingAction, setPendingAction] = useState<null | 'reload' | 'nav'>(null);

    const {workflowIsRunning, workflowTestExecution} = useWorkflowEditorStore(
        useShallow((state) => ({
            workflowIsRunning: state.workflowIsRunning,
            workflowTestExecution: state.workflowTestExecution,
        }))
    );

    const {getPersistedJobId, persistJobId} = usePersistJobId(workflowId, currentEnvironmentId);

    const workingJobId = getWorkingJobId(workflowTestExecution);

    const isUnloadingRef = useRef(false);
    const latestRunningRef = useRef<boolean>(workflowIsRunning);
    const suppressBeforeUnloadPromptRef = useRef(false);
    const workingBeforeUnloadRef = useRef(false);
    const workflowTestJobIdRef = useRef<string | undefined>(workingJobId);

    const blocker = useBlocker(workflowIsRunning);

    const stopWorkingRun = useCallback(() => {
        const jobId = workflowTestJobIdRef.current ?? getPersistedJobId();

        if (!jobId) {
            return;
        }

        persistJobId(null);

        stopWorkflowTestRun(jobId).catch((error) => {
            reportFailedTestRunStop(error);

            if (!getPersistedJobId()) {
                persistJobId(jobId);
            }
        });
    }, [getPersistedJobId, persistJobId]);

    // Block SPA navigation when a workflow execution is active and show the same leave dialog
    const cancelLeave = useCallback(() => {
        setPendingAction(null);
        setShowLeaveDialog(false);

        if (blocker && blocker.state === 'blocked' && typeof blocker.reset === 'function') {
            blocker.reset();
        }
    }, [blocker]);

    const confirmLeave = useCallback(() => {
        setShowLeaveDialog(false);

        stopWorkingRun();
        dropWorkflowTestRuns();

        if (pendingAction === 'reload') {
            latestRunningRef.current = false;
            isUnloadingRef.current = true;
            suppressBeforeUnloadPromptRef.current = true;

            window.location.reload();
        } else if (pendingAction === 'nav') {
            if (blocker && typeof blocker.proceed === 'function') {
                blocker.proceed();
            }
        }

        setPendingAction(null);
    }, [blocker, pendingAction, stopWorkingRun]);

    const onBeforeUnload = useCallback((event: BeforeUnloadEvent) => {
        workingBeforeUnloadRef.current = latestRunningRef.current || hasWorkingWorkflowTestRun();

        if (!latestRunningRef.current) {
            return;
        }

        if (suppressBeforeUnloadPromptRef.current) {
            return;
        }

        event.preventDefault();
        event.returnValue = '';
    }, []);

    const onKeyDown = useCallback((event: KeyboardEvent) => {
        if (!latestRunningRef.current) {
            return;
        }

        const key = event.key.toLowerCase();

        const isReloadKey = key === 'f5' || ((event.ctrlKey || event.metaKey) && key === 'r');

        if (isReloadKey) {
            event.preventDefault();
            event.stopPropagation();
            setPendingAction('reload');
            setShowLeaveDialog(true);
        }
    }, []);

    const onPageHide = useCallback(() => {
        isUnloadingRef.current = true;

        if (workingBeforeUnloadRef.current || latestRunningRef.current || hasWorkingWorkflowTestRun()) {
            stopWorkingRun();
        }
    }, [stopWorkingRun]);

    useEffect(() => {
        latestRunningRef.current = workflowIsRunning;
    }, [workflowIsRunning]);

    useEffect(() => {
        workflowTestJobIdRef.current = workingJobId;
    }, [workingJobId]);

    // Intercept keyboard reload to show the custom dialog
    useEffect(() => {
        window.addEventListener('keydown', onKeyDown);
        window.addEventListener('beforeunload', onBeforeUnload);
        window.addEventListener('pagehide', onPageHide);

        return () => {
            window.removeEventListener('keydown', onKeyDown);
            window.removeEventListener('beforeunload', onBeforeUnload);
            window.removeEventListener('pagehide', onPageHide);

            if (isUnloadingRef.current) {
                return;
            }

            if (!latestRunningRef.current) {
                return;
            }

            stopWorkingRun();
        };
    }, [onBeforeUnload, onKeyDown, onPageHide, stopWorkingRun]);

    useEffect(() => {
        if (blocker && blocker.state === 'blocked' && latestRunningRef.current) {
            setPendingAction('nav');
            setShowLeaveDialog(true);
        }
    }, [blocker, blocker?.state]);

    return {
        cancelLeave,
        confirmLeave,
        setShowLeaveDialog,
        showLeaveDialog,
        workflowIsRunning,
        workflowTestExecution,
    };
}

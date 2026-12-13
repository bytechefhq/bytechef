'use client';

import ApprovalTaskDetail from './components/ApprovalTaskDetail';
import ApprovalTaskList from './components/ApprovalTaskList';
import ApprovalTasksEmptyState from './components/ApprovalTasksEmptyState';
import {useApprovalTasks} from './hooks/useApprovalTasks';

export default function ApprovalTasks() {
    const {hasNoApprovalTasks} = useApprovalTasks();

    return (
        <div className="flex size-full bg-background">
            <ApprovalTaskList />

            <div className="h-full min-w-0 flex-1 overflow-hidden">
                {hasNoApprovalTasks ? <ApprovalTasksEmptyState /> : <ApprovalTaskDetail />}
            </div>
        </div>
    );
}

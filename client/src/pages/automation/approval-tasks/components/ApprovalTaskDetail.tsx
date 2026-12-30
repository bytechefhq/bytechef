import Badge from '@/components/Badge/Badge';
import DatePicker from '@/components/DatePicker/DatePicker';
import {Select, SelectContent, SelectItem, SelectTrigger, SelectValue} from '@/components/Select/Select';
import {Label} from '@/components/ui/label';
import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';
import {CircleIcon, ClockIcon, UserIcon} from 'lucide-react';

import ApprovalTaskDecision from './ApprovalTaskDecision';
import {useApprovalTaskDetail} from './hooks/useApprovalTaskDetail';

import type {ApprovalTaskI} from '../types/types';

export default function ApprovalTaskDetail() {
    const {
        approvalTask,
        availableAssigneeOptions,
        createdAtFormatted,
        handleApprovalSubmitted,
        handleAssigneeChange,
        handleDueDateChange,
        handlePriorityChange,
        handleStatusChange,
        priorityColor,
        statusIcon,
    } = useApprovalTaskDetail();

    const isTenantAdmin = useIsTenantAdmin();

    const isCompleted = approvalTask?.status === 'completed';
    const isExpired = approvalTask?.status === 'expired';

    if (!approvalTask) {
        return (
            <div className="flex h-full flex-col items-center justify-center text-center">
                <CircleIcon className="mx-auto mb-4 size-12 text-muted-foreground" />

                <h2 className="text-lg font-medium text-foreground">Select an approval task</h2>

                <p className="text-sm text-muted-foreground">
                    Choose an approval task from the sidebar to view details
                </p>
            </div>
        );
    }

    const statusValue = (
        <div className="flex items-center gap-2">
            {statusIcon}

            <span className="capitalize">{approvalTask.status.replace('-', ' ')}</span>
        </div>
    );

    const priorityValue = <Badge className={priorityColor} label={approvalTask.priority} styleType="outline-outline" />;

    const assigneeValue = (
        <div className="flex items-center gap-2">
            <UserIcon className="size-4" />

            {approvalTask.assignee}
        </div>
    );

    return (
        <div className="h-full overflow-y-auto p-6">
            <div className="mb-6">
                <h1 className="text-xl font-semibold text-foreground">{approvalTask.title}</h1>
            </div>

            <div className="flex gap-6">
                <div className="max-w-lg min-w-0 flex-1">
                    <fieldset className="mb-6 border-0">
                        <span className="mb-2 block text-sm font-medium text-foreground">Description</span>

                        <p className="text-sm break-words whitespace-pre-line text-muted-foreground">
                            {approvalTask.description || 'No description provided'}
                        </p>
                    </fieldset>

                    {approvalTask.status === 'completed' ? (
                        <p className="text-lg font-medium text-foreground">This approval task has been completed.</p>
                    ) : approvalTask.status === 'expired' ? (
                        <p className="text-lg font-medium text-foreground">
                            This approval request has expired and can no longer be resolved.
                        </p>
                    ) : approvalTask.id && approvalTask.jobResumeId ? (
                        <ApprovalTaskDecision
                            approvalTaskId={approvalTask.id}
                            jobResumeId={approvalTask.jobResumeId}
                            key={approvalTask.id}
                            onSubmitted={handleApprovalSubmitted}
                        />
                    ) : (
                        <p className="text-sm text-muted-foreground">No approval form available for this task.</p>
                    )}
                </div>

                <div className="ml-auto flex w-1/4 flex-col gap-4">
                    <fieldset className="border-0">
                        <Label className="mb-2 block text-sm font-medium text-foreground">Status</Label>

                        {isTenantAdmin ? (
                            <Select
                                disabled={isCompleted || isExpired}
                                onValueChange={(value) => handleStatusChange(value as ApprovalTaskI['status'])}
                                value={approvalTask.status}
                            >
                                <SelectTrigger>
                                    <SelectValue>{statusValue}</SelectValue>
                                </SelectTrigger>

                                <SelectContent>
                                    <SelectItem value="open">
                                        <div className="flex items-center gap-2">
                                            <CircleIcon className="size-4 text-content-neutral-secondary" />
                                            Open
                                        </div>
                                    </SelectItem>

                                    <SelectItem value="in-progress">
                                        <div className="flex items-center gap-2">
                                            <ClockIcon className="size-4 text-content-brand-primary" />
                                            In Progress
                                        </div>
                                    </SelectItem>
                                </SelectContent>
                            </Select>
                        ) : (
                            <div className="text-sm text-muted-foreground">{statusValue}</div>
                        )}
                    </fieldset>

                    <fieldset className="border-0">
                        <Label className="mb-2 block text-sm font-medium text-foreground">Priority</Label>

                        {isTenantAdmin ? (
                            <Select
                                disabled={isCompleted}
                                onValueChange={(value) => handlePriorityChange(value as ApprovalTaskI['priority'])}
                                value={approvalTask.priority}
                            >
                                <SelectTrigger>
                                    <SelectValue>{priorityValue}</SelectValue>
                                </SelectTrigger>

                                <SelectContent>
                                    <SelectItem value="high">High</SelectItem>

                                    <SelectItem value="medium">Medium</SelectItem>

                                    <SelectItem value="low">Low</SelectItem>
                                </SelectContent>
                            </Select>
                        ) : (
                            <div className="text-sm text-muted-foreground">{priorityValue}</div>
                        )}
                    </fieldset>

                    <fieldset className="border-0">
                        <Label className="mb-2 block text-sm font-medium text-foreground">Assignee</Label>

                        {isTenantAdmin ? (
                            <Select
                                disabled={isCompleted}
                                onValueChange={handleAssigneeChange}
                                value={approvalTask.assigneeId ?? ''}
                            >
                                <SelectTrigger>
                                    <SelectValue placeholder="Select an assignee">{assigneeValue}</SelectValue>
                                </SelectTrigger>

                                <SelectContent>
                                    {availableAssigneeOptions.map((assigneeOption) => (
                                        <SelectItem key={assigneeOption.id} value={assigneeOption.id}>
                                            <div className="flex items-center gap-2">
                                                <UserIcon className="size-4" />

                                                {assigneeOption.name}
                                            </div>
                                        </SelectItem>
                                    ))}
                                </SelectContent>
                            </Select>
                        ) : (
                            <div className="text-sm text-muted-foreground">{assigneeValue}</div>
                        )}
                    </fieldset>

                    <fieldset className="border-0">
                        <Label className="mb-2 block text-sm font-medium text-foreground">Due Date</Label>

                        {isCompleted || !isTenantAdmin ? (
                            <p className="text-sm text-muted-foreground">
                                {approvalTask.dueDate
                                    ? new Date(approvalTask.dueDate).toLocaleDateString('en-US', {
                                          day: 'numeric',
                                          month: 'short',
                                          year: 'numeric',
                                      })
                                    : 'No due date'}
                            </p>
                        ) : (
                            <DatePicker
                                onChange={handleDueDateChange}
                                value={approvalTask.dueDate ? new Date(approvalTask.dueDate) : undefined}
                            />
                        )}
                    </fieldset>

                    <div>
                        <span className="mb-2 block text-sm font-medium text-foreground">Created</span>

                        <p className="text-sm text-muted-foreground">{createdAtFormatted}</p>
                    </div>
                </div>
            </div>
        </div>
    );
}

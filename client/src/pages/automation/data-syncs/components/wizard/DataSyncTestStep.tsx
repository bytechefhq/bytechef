import Button from '@/components/Button/Button';
import LoadingIcon from '@/components/LoadingIcon';
import DataSyncTestResult from '@/pages/automation/data-syncs/components/wizard/DataSyncTestResult';
import useDataSyncTestStep from '@/pages/automation/data-syncs/hooks/useDataSyncTestStep';
import {AlertCircleIcon, PlayIcon} from 'lucide-react';

interface DataSyncTestStepProps {
    dataSyncId: string;
    draftWorkflowId: string;
}

export default function DataSyncTestStep({dataSyncId, draftWorkflowId}: Readonly<DataSyncTestStepProps>) {
    const {handleTestClick, testError, testErrorMessage, testResult, testResultLoading, testing} = useDataSyncTestStep({
        dataSyncId,
        draftWorkflowId,
    });

    const testedBefore = !!testError || !!testResult;

    return (
        <div className="space-y-6 py-4">
            <div>
                <h2 className="text-lg font-semibold">Test Sync</h2>

                <p className="mt-1 text-sm text-muted-foreground">
                    Run the sync once to check that it works. This copies real records to the destination.
                </p>
            </div>

            {testing && (
                <div className="flex items-center gap-2 text-sm text-muted-foreground" role="status">
                    <LoadingIcon />

                    <span>Copying records...</span>
                </div>
            )}

            {!testing && testError && (
                <div
                    className="flex items-start gap-3 rounded-md border border-destructive/50 bg-destructive/10 p-4 text-sm text-destructive"
                    role="alert"
                >
                    <AlertCircleIcon className="size-5 shrink-0" />

                    <div className="min-w-0">
                        <p className="font-semibold">Test failed</p>

                        <p className="mt-1 break-words">{testErrorMessage}</p>
                    </div>
                </div>
            )}

            {!testing && !testError && testResult && <DataSyncTestResult result={testResult} />}

            {!testing && !testResultLoading && (
                <Button
                    icon={<PlayIcon />}
                    label={testedBefore ? 'Test again' : 'Run test'}
                    onClick={handleTestClick}
                    variant={testedBefore ? 'outline' : 'default'}
                />
            )}
        </div>
    );
}

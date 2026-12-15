import useDataSyncTestStep from '@/pages/automation/data-syncs/hooks/useDataSyncTestStep';
import DataStreamTestStepContent from '@/pages/platform/cluster-element-editor/data-stream-editor/components/DataStreamTestStepContent';

interface DataSyncTestStepProps {
    dataSyncId: string;
    draftWorkflowId: string;
}

export default function DataSyncTestStep({dataSyncId, draftWorkflowId}: Readonly<DataSyncTestStepProps>) {
    const {testErrorMessage, ...testStep} = useDataSyncTestStep({dataSyncId, draftWorkflowId});

    return (
        <DataStreamTestStepContent
            {...testStep}
            description="Run the sync once against the draft with real data."
            errorMessage={testErrorMessage}
            runningLabel="Running sync..."
            showCopyButton={false}
            title="Test Sync"
        />
    );
}

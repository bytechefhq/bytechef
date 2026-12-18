import DataStreamTestStepContent from '@/pages/platform/cluster-element-editor/data-stream-editor/components/DataStreamTestStepContent';
import useDataStreamTestStep from '@/pages/platform/cluster-element-editor/data-stream-editor/hooks/useDataStreamTestStep';

export default function DataStreamTestStep() {
    const testStep = useDataStreamTestStep();

    return (
        <DataStreamTestStepContent
            {...testStep}
            description="Verify your data stream configuration by running a test with real data."
            errorMessage="Check your source, destination, and connection configurations."
            runningLabel="Testing Data Stream..."
            title="Test Mapping"
        />
    );
}

import useClusterRootDataPills from '@/pages/platform/cluster-element-editor/hooks/useClusterRootDataPills';
import {twMerge} from 'tailwind-merge';

import DataStreamDestinationStep from './components/DataStreamDestinationStep';
import DataStreamHeader from './components/DataStreamHeader';
import DataStreamMappingStep from './components/DataStreamMappingStep';
import DataStreamSourceStep from './components/DataStreamSourceStep';
import DataStreamStepNav from './components/DataStreamStepNav';
import DataStreamTestStep from './components/DataStreamTestStep';
import DataStreamWizardFooter from './components/DataStreamWizardFooter';
import useDataStreamEditor, {TOTAL_STEPS} from './hooks/useDataStreamEditor';

const STEP_LABELS = ['Source', 'Destination', 'Mapping', 'Test'];

interface DataStreamEditorProps {
    className?: string;
    copilotEnabled?: boolean;
    onClose?: () => void;
    onCopilotClick?: () => void;
    onToggleEditor?: (showDataStream: boolean) => void;
}

export default function DataStreamEditor({
    className,
    copilotEnabled,
    onClose,
    onCopilotClick,
    onToggleEditor,
}: DataStreamEditorProps) {
    const {configuredSteps, currentStep, handleGoToStep, handleNext, handlePrevious} = useDataStreamEditor();

    useClusterRootDataPills();

    function renderCurrentStep() {
        switch (currentStep) {
            case 0:
                return <DataStreamSourceStep />;
            case 1:
                return <DataStreamDestinationStep />;
            case 2:
                return <DataStreamMappingStep />;
            case 3:
                return <DataStreamTestStep />;
            default:
                return null;
        }
    }

    return (
        <div className={twMerge('flex h-full flex-1 flex-col rounded-lg bg-surface-neutral-primary', className)}>
            <DataStreamHeader
                copilotEnabled={copilotEnabled}
                onClose={onClose}
                onCopilotClick={onCopilotClick}
                onToggleEditor={onToggleEditor}
            />

            <DataStreamStepNav
                configuredSteps={configuredSteps}
                currentStep={currentStep}
                onGoToStep={handleGoToStep}
                stepLabels={STEP_LABELS}
            />

            <div className="min-h-0 flex-1 overflow-y-auto">
                <div className="mx-auto w-full max-w-2xl px-4">{renderCurrentStep()}</div>
            </div>

            <DataStreamWizardFooter
                currentStep={currentStep}
                onFinish={onClose}
                onNext={handleNext}
                onPrevious={handlePrevious}
                totalSteps={TOTAL_STEPS}
            />
        </div>
    );
}

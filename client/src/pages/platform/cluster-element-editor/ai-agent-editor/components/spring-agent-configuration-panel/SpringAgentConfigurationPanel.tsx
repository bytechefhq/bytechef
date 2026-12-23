import AiAgentModelSelectField from '@/pages/platform/cluster-element-editor/ai-agent-editor/components/ai-agent-configuration-panel/components/AiAgentModelSelectField';
import AiAgentPromptField from '@/pages/platform/cluster-element-editor/ai-agent-editor/components/ai-agent-configuration-panel/components/AiAgentPromptField';
import AiAgentStreamResponseField from '@/pages/platform/cluster-element-editor/ai-agent-editor/components/ai-agent-configuration-panel/components/AiAgentStreamResponseField';
import useClusterRootDataPills from '@/pages/platform/cluster-element-editor/hooks/useClusterRootDataPills';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import {useShallow} from 'zustand/shallow';

import SpringAgentMembers from './components/SpringAgentMembers';

const PROMPT_FIELDS = [
    {
        editorClassName: 'min-h-[100px]',
        path: 'userPrompt',
        placeholder: "What the agents work on. The first agent gets it as its input. Use '$' to insert data pills.",
        required: true,
        title: 'User input:',
    },
    {
        editorClassName: 'p-2',
        path: 'attachments',
        placeholder: "File data pill references to attach to the message. Use '$' to insert data pills.",
        title: 'Attachments:',
    },
];

export function SpringAgentConfigurationPanel() {
    const {componentDefinitions, dataPills, taskDispatcherDefinitions, workflow} = useWorkflowDataStore(
        useShallow((state) => ({
            componentDefinitions: state.componentDefinitions,
            dataPills: state.dataPills,
            taskDispatcherDefinitions: state.taskDispatcherDefinitions,
            workflow: state.workflow,
        }))
    );

    useClusterRootDataPills();

    return (
        <div className="flex flex-col gap-4">
            <h2 className="font-medium">Configuration</h2>

            <div>
                <AiAgentModelSelectField required={false} />

                <p className="mt-1 text-xs text-muted-foreground">Used by every agent without a model of its own.</p>
            </div>

            <AiAgentStreamResponseField />

            {PROMPT_FIELDS.map((field) => (
                <AiAgentPromptField
                    componentDefinitions={componentDefinitions}
                    dataPills={dataPills}
                    editorClassName={field.editorClassName}
                    key={field.path}
                    path={field.path}
                    placeholder={field.placeholder}
                    required={field.required}
                    taskDispatcherDefinitions={taskDispatcherDefinitions}
                    title={field.title}
                    workflow={workflow}
                />
            ))}

            <SpringAgentMembers />
        </div>
    );
}

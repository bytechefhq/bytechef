import {AgentToolMcpServerI} from '@/pages/automation/agents/hooks/useAgentToolMcpServer';
import {ComponentDefinition} from '@/shared/middleware/platform/configuration';
import {ComponentIcon, WrenchIcon} from 'lucide-react';
import InlineSVG from 'react-inlinesvg';

interface AgentToolRowLabelProps {
    actionName: string;
    componentDefinition?: ComponentDefinition;
    componentName: string;
    mcpServer?: AgentToolMcpServerI;
}

const AgentToolRowLabel = ({actionName, componentDefinition, componentName, mcpServer}: AgentToolRowLabelProps) => {
    const action = componentDefinition?.actions?.find((candidate) => candidate.name === actionName);

    const icon = mcpServer?.icon || componentDefinition?.icon;
    const title = mcpServer ? mcpServer.title : componentDefinition?.title || componentName;
    const subtitle = mcpServer?.connectionName || action?.title || actionName;

    return (
        <div className="flex min-w-0 items-center gap-2">
            <span className="flex size-5 flex-none items-center justify-center">
                {icon ? (
                    <InlineSVG
                        className="size-5"
                        loader={<ComponentIcon className="size-5 text-content-neutral-primary" />}
                        src={icon}
                    />
                ) : (
                    <WrenchIcon aria-hidden className="size-3.5 text-content-neutral-tertiary" />
                )}
            </span>

            <span className="truncate font-medium">
                {title && (
                    <>
                        {title}

                        <span className="text-content-neutral-tertiary"> / </span>
                    </>
                )}

                {subtitle}
            </span>
        </div>
    );
};

export default AgentToolRowLabel;

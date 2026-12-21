import {type ReactNode} from 'react';
import {twMerge} from 'tailwind-merge';

import {AiAgentDataI, AiAgentReferenceI} from './extractAiAgentData';

interface AiAgentViewProps {
    data: AiAgentDataI;
}

interface BadgeProps {
    children: string;
    className?: string;
}

interface SectionProps {
    children: ReactNode;
    title: string;
}

function Badge({children, className}: BadgeProps) {
    return (
        <span
            className={twMerge(
                'rounded-md border border-stroke-neutral-secondary px-2 py-0.5 text-xs text-content-neutral-secondary',
                className
            )}
        >
            {children}
        </span>
    );
}

function Section({children, title}: SectionProps) {
    return (
        <section aria-label={title} className="flex flex-col gap-2">
            <h2 className="text-xs font-semibold text-content-neutral-secondary">{title}</h2>

            {children}
        </section>
    );
}

function ReferenceSection({label, references, title}: {label: string; references: AiAgentReferenceI[]; title: string}) {
    if (references.length === 0) {
        return null;
    }

    return (
        <Section title={title}>
            <div className="flex flex-wrap gap-2">
                {references.map((reference, index) => (
                    <Badge key={reference.id ?? index}>{`${label} #${reference.referenceId || '?'}`}</Badge>
                ))}
            </div>
        </Section>
    );
}

export default function AiAgentView({data}: AiAgentViewProps) {
    const capabilities = [
        data.chatMemory && 'Chat memory',
        data.approvalGate && 'Approval gate',
        data.approvalTool && 'Ask a human',
    ].filter((capability): capability is string => Boolean(capability));

    const modelLabel = data.model
        ? [data.model.provider, data.model.model].filter(Boolean).join(' / ') || 'Unnamed model'
        : undefined;

    return (
        <div className="flex h-full flex-col gap-5 overflow-auto bg-surface-neutral-primary p-4 text-sm text-content-neutral-primary">
            <header className="flex flex-col gap-1">
                <div className="flex flex-wrap items-center gap-2">
                    <h1 className="text-base font-semibold">{data.title || data.name}</h1>

                    <Badge
                        className={twMerge(
                            data.lastPublishedVersion > 0 && 'border-stroke-brand-secondary text-content-brand-primary'
                        )}
                    >
                        {data.lastPublishedVersion > 0 ? `Published v${data.lastPublishedVersion}` : 'Not published'}
                    </Badge>

                    {data.unpublishedChanges && <Badge>Unpublished changes</Badge>}
                </div>

                {data.title && data.title !== data.name && (
                    <span className="text-xs text-content-neutral-secondary">{data.name}</span>
                )}

                {data.description && <p className="text-content-neutral-secondary">{data.description}</p>}
            </header>

            <Section title="Model">
                <span>{modelLabel || 'No model configured'}</span>
            </Section>

            <Section title="Instructions">
                {data.instructions ? (
                    <p className="rounded-md bg-surface-neutral-secondary p-3 whitespace-pre-wrap">
                        {data.instructions}
                    </p>
                ) : (
                    <span className="text-content-neutral-secondary">No instructions</span>
                )}
            </Section>

            {data.channels.length > 0 && (
                <Section title="Channels">
                    <div className="flex flex-wrap gap-2">
                        {data.channels.map((channel, index) => (
                            <Badge key={channel.id ?? index}>{channel.channelType}</Badge>
                        ))}
                    </div>
                </Section>
            )}

            <Section title={`Tools (${data.tools.length})`}>
                {data.tools.length > 0 ? (
                    <ul className="flex flex-col divide-y divide-stroke-neutral-secondary rounded-md border border-stroke-neutral-secondary">
                        {data.tools.map((tool, index) => (
                            <li className="flex items-center justify-between gap-2 px-3 py-2" key={tool.id ?? index}>
                                <span>
                                    <span className="font-medium">{tool.componentName || 'Unknown component'}</span>

                                    {tool.actionName && (
                                        <span className="text-content-neutral-secondary">{` · ${tool.actionName}`}</span>
                                    )}
                                </span>

                                {tool.permissionsSummary && <Badge>{tool.permissionsSummary}</Badge>}

                                {tool.requiresApproval && <Badge>Requires approval</Badge>}
                            </li>
                        ))}
                    </ul>
                ) : (
                    <span className="text-content-neutral-secondary">No tools</span>
                )}
            </Section>

            <ReferenceSection label="Skill" references={data.skills} title="Skills" />

            <ReferenceSection label="Knowledge base" references={data.knowledgeBases} title="Knowledge bases" />

            <ReferenceSection label="Agent" references={data.subAgents} title="Sub-agents" />

            {capabilities.length > 0 && (
                <Section title="Capabilities">
                    <div className="flex flex-wrap gap-2">
                        {capabilities.map((capability) => (
                            <Badge key={capability}>{capability}</Badge>
                        ))}
                    </div>
                </Section>
            )}
        </div>
    );
}

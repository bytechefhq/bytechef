const TESTABLE_AGENT_COMPONENT_NAMES = ['aiAgent', 'springAgent'];

export default function isTestableAgent(componentName?: string): boolean {
    return componentName !== undefined && TESTABLE_AGENT_COMPONENT_NAMES.includes(componentName);
}

const TESTABLE_AGENT_COMPONENT_NAMES = ['aiAgent', 'springAgent'];

/**
 * Whether the step answers a message, so it can be tried in the Playground and evaluated.
 */
export default function isTestableAgent(componentName?: string): boolean {
    return componentName !== undefined && TESTABLE_AGENT_COMPONENT_NAMES.includes(componentName);
}

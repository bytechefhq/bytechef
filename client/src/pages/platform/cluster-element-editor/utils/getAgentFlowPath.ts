export interface AgentFlowBoxI {
    height: number;
    width: number;
    x: number;
    y: number;
}

interface GetAgentFlowPathProps {
    hasLabel: boolean;
    source: AgentFlowBoxI;
    span: number;
    target: AgentFlowBoxI;
}

interface AgentFlowPathI {
    labelX: number;
    labelY: number;
    path: string;
}

const BOW_BASE = 44;
const BOW_MAX = 120;
const BOW_STEP = 16;

const CURVE_REACH = 0.75;

const ARC_SOURCE_RATIO = 0.75;
const ARC_TARGET_RATIO = 0.25;

export default function getAgentFlowPath({hasLabel, source, span, target}: GetAgentFlowPathProps): AgentFlowPathI {
    const sourceRight = source.x + source.width;
    const isBeside = target.x >= sourceRight;

    if (span === 1 && isBeside && !hasLabel) {
        const sourceY = source.y + source.height / 2;
        const targetY = target.y + target.height / 2;

        return {
            labelX: (sourceRight + target.x) / 2,
            labelY: (sourceY + targetY) / 2,
            path: `M ${sourceRight},${sourceY} L ${target.x},${targetY}`,
        };
    }

    const sourceX = source.x + source.width * ARC_SOURCE_RATIO;
    const targetX = target.x + target.width * ARC_TARGET_RATIO;
    const middleY = (source.y + target.y) / 2;
    const isBackwards = span < 1;
    const bow = Math.min(BOW_MAX, BOW_BASE + (Math.abs(span) + (isBackwards ? 1 : 0)) * BOW_STEP);
    const controlY = Math.min(source.y, target.y) - bow;

    return {
        labelX: (sourceX + targetX) / 2,
        labelY: middleY + (controlY - middleY) * CURVE_REACH,
        path: `M ${sourceX},${source.y} C ${sourceX},${controlY} ${targetX},${controlY} ${targetX},${target.y}`,
    };
}

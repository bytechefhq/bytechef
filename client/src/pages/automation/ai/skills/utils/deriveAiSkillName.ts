const DEFAULT_SKILL_NAME = 'New Skill';
const MAX_SKILL_NAME_LENGTH = 64;
const MAX_SKILL_NAME_WORDS = 6;

export default function deriveAiSkillName(prompt: string): string {
    const words = prompt
        .split(/[^a-zA-Z0-9]+/)
        .filter((word) => word.length > 0)
        .slice(0, MAX_SKILL_NAME_WORDS);

    let name = '';

    for (const word of words) {
        const candidateName = name ? `${name} ${word}` : word;

        if (candidateName.length > MAX_SKILL_NAME_LENGTH) {
            break;
        }

        name = candidateName;
    }

    return name || DEFAULT_SKILL_NAME;
}

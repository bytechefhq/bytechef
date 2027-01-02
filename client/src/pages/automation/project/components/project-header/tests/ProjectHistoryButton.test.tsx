import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ProjectHistoryButton from '../components/ProjectHistoryButton';

const hoisted = vi.hoisted(() => ({
    restore: vi.fn(),
    useSettingsMenu: vi.fn(),
}));

vi.mock('../components/settings-menu/hooks/useSettingsMenu', () => ({useSettingsMenu: hoisted.useSettingsMenu}));

vi.mock('@/pages/automation/project/components/ProjectVersionHistorySheet', () => ({
    default: ({
        onRestoreProjectVersion,
        onSheetOpenChange,
        projectVersions,
    }: {
        onRestoreProjectVersion: (projectVersion: number, onSuccess: () => void) => void;
        onSheetOpenChange: (open: boolean) => void;
        projectVersions: {version: number}[];
    }) => (
        <div aria-label="History" role="dialog">
            {projectVersions.map(({version}) => (
                <button key={version} onClick={() => onRestoreProjectVersion(version, () => onSheetOpenChange(false))}>
                    {`Apply V${version}`}
                </button>
            ))}
        </div>
    ),
}));

describe('ProjectHistoryButton', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        hoisted.restore.mockImplementation((_projectVersion: number, onSuccess: () => void) => onSuccess());
        hoisted.useSettingsMenu.mockReturnValue({
            handleRestoreProjectVersion: hoisted.restore,
            projectVersions: [{version: 2}, {version: 1}],
        });
    });

    const openHistory = async () => {
        render(
            <TooltipProvider>
                <ProjectHistoryButton project={{id: 3, name: 'Billing', workspaceId: 7}} />
            </TooltipProvider>
        );

        expect(hoisted.useSettingsMenu).not.toHaveBeenCalled();

        await userEvent.click(screen.getByRole('button', {name: 'Project History'}));
    };

    it('opens the history of the project and closes it after a version was applied', async () => {
        await openHistory();

        await userEvent.click(screen.getByRole('button', {name: 'Apply V1'}));

        expect(hoisted.restore).toHaveBeenCalledWith(1, expect.any(Function));
        expect(screen.queryByRole('dialog', {name: 'History'})).not.toBeInTheDocument();
    });

    it('waits for the versions', async () => {
        hoisted.useSettingsMenu.mockReturnValue({projectVersions: undefined});

        await openHistory();

        expect(screen.queryByRole('dialog', {name: 'History'})).not.toBeInTheDocument();
    });
});

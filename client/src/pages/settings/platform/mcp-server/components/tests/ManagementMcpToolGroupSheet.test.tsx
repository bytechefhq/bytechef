import {fireEvent, render, screen, within} from '@testing-library/react';
import {describe, expect, it, vi} from 'vitest';

import {type ManagementMcpToolCategoryType} from '../../hooks/useManagementMcpTools';
import ManagementMcpToolGroupSheet from '../ManagementMcpToolGroupSheet';
import {createAreas, createSections, createTool} from './managementMcpToolGroupFixtures';

const renderSheet = (
    category: ManagementMcpToolCategoryType,
    canEdit = true,
    areas = createAreas(),
    sections = createSections()
) => {
    const onClose = vi.fn();
    const setToolEnabled = vi.fn();

    render(
        <ManagementMcpToolGroupSheet
            areas={areas}
            canEdit={canEdit}
            category={category}
            onClose={onClose}
            sections={sections}
            setToolEnabled={setToolEnabled}
        />
    );

    return {onClose, setToolEnabled};
};

const createCoreCategories = (enabledByToolName: Record<string, boolean>) => {
    const areas = createAreas();
    const sections = createSections();

    const tools = Object.entries(enabledByToolName).map(([name, enabled]) => createTool(name, {enabled}));

    areas[0] = {...areas[0], tools};
    sections[1] = {...sections[1], areas, tools};

    return {areas, sections};
};

describe('ManagementMcpToolGroupSheet', () => {
    it('lists tools with name and badges', () => {
        renderSheet(createSections()[2]);

        const row = screen.getByRole('listitem', {name: 'createIntegration'});

        expect(within(row).getByText('createIntegration description')).toBeInTheDocument();
        expect(within(row).getByText('Admins only')).toBeInTheDocument();
    });

    it('does not repeat the key type a section already implies', () => {
        renderSheet(createSections()[2]);

        expect(screen.queryByText(/keys only/)).not.toBeInTheDocument();
    });

    it('switching a tool calls setToolEnabled', () => {
        const {setToolEnabled} = renderSheet(createAreas()[1]);

        fireEvent.click(screen.getByRole('switch', {name: 'Turn deleteDataTable on or off'}));

        expect(setToolEnabled).toHaveBeenCalledWith('deleteDataTable', true);
    });

    it('a read tool has a switch', () => {
        const {setToolEnabled} = renderSheet(createAreas()[0]);

        const readToolSwitch = screen.getByRole('switch', {name: 'Turn getProject on or off'});

        expect(readToolSwitch).not.toBeDisabled();

        fireEvent.click(readToolSwitch);

        expect(setToolEnabled).toHaveBeenCalledWith('getProject', false);
    });

    it('a Platform tool has a switch', () => {
        renderSheet(createSections()[0]);

        expect(screen.getByRole('switch', {name: 'Turn listComponents on or off'})).not.toBeDisabled();
    });

    it('disables tool switches for non-admins', () => {
        renderSheet(createAreas()[0], false);

        expect(screen.getByRole('switch', {name: 'Turn getProject on or off'})).toBeDisabled();
    });

    it('a sheet of an off area names the area once and disables its tool switches', () => {
        renderSheet(createAreas(false)[1], true, createAreas(false));

        expect(screen.getByText('Turn Data tables on to choose single tools.')).toBeInTheDocument();
        expect(screen.queryByText('Turn Data tables on to choose this tool.')).not.toBeInTheDocument();
        expect(screen.getByRole('switch', {name: 'Turn listDataTables on or off'})).toBeDisabled();
    });

    it('a sheet of an off section names the section once and disables its tool switches', () => {
        const sections = createSections({embeddedEnabled: false});

        renderSheet(sections[2], true, createAreas(), sections);

        expect(screen.getByText('Turn Embedded on to choose single tools.')).toBeInTheDocument();
        expect(screen.getByRole('switch', {name: 'Turn getEmbeddedIntegration on or off'})).toBeDisabled();
    });

    it('a tool of an off area has a disabled switch and names the area in the section sheet', () => {
        renderSheet(createSections()[1], true, createAreas(false));

        const row = screen.getByRole('listitem', {name: 'createDataTable'});

        expect(within(row).getByText('Turn Data tables on to choose this tool.')).toBeInTheDocument();
        expect(within(row).getByRole('switch')).toBeDisabled();
        expect(within(screen.getByRole('listitem', {name: 'createProject'})).getByRole('switch')).not.toBeDisabled();
    });

    it('a tool of an off section has a disabled switch and names the section in an area sheet', () => {
        renderSheet(createAreas()[0], true, createAreas(), createSections({automationEnabled: false}));

        const row = screen.getByRole('listitem', {name: 'getProject'});

        expect(within(row).getByText('Turn Automation on to choose this tool.')).toBeInTheDocument();
        expect(within(row).getByRole('switch')).toBeDisabled();
    });

    it("a section sheet shows each tool's area", () => {
        renderSheet(createSections()[1]);

        expect(
            within(screen.getByRole('listitem', {name: 'deleteDataTable'})).getByText('Data tables')
        ).toBeInTheDocument();
    });

    it('an area sheet does not repeat the area on each tool', () => {
        renderSheet(createAreas()[1]);

        expect(
            within(screen.getByRole('listitem', {name: 'deleteDataTable'})).queryByText('Data tables')
        ).not.toBeInTheDocument();
    });

    it('names the switched-off tools whose work a build tool can still do', () => {
        const {areas, sections} = createCoreCategories({
            buildCustomComponent: true,
            buildWorkflow: true,
            createCustomComponent: false,
            createProjectWorkflow: false,
            deleteCustomComponent: false,
            updateCustomComponentSource: true,
        });

        renderSheet(areas[0], true, areas, sections);

        expect(
            within(screen.getByRole('listitem', {name: 'buildWorkflow'})).getByText(
                'Can still do the work of createProjectWorkflow, which is off. Turn this tool off too to prevent that.'
            )
        ).toBeInTheDocument();
        expect(
            within(screen.getByRole('listitem', {name: 'buildCustomComponent'})).getByText(
                'Can still do the work of createCustomComponent and deleteCustomComponent, which are off. Turn this tool off too to prevent that.'
            )
        ).toBeInTheDocument();
    });

    it.each<Record<string, boolean>>([
        {buildWorkflow: true, createProjectWorkflow: true},
        {buildWorkflow: false, createProjectWorkflow: false},
        {buildWorkflow: true, getProject: false},
    ])('shows no note when no switched-off tool can be bypassed: %o', (enabledByToolName) => {
        const {areas, sections} = createCoreCategories(enabledByToolName);

        renderSheet(areas[0], true, areas, sections);

        expect(screen.queryByText(/Can still do the work of/)).not.toBeInTheDocument();
    });
});

import {ManagementMcpToolAreaId, ManagementMcpToolSectionId} from '@/shared/middleware/graphql';
import {fireEvent, render, screen} from '@testing-library/react';
import {BoxIcon} from 'lucide-react';
import {describe, expect, it, vi} from 'vitest';

import {type ManagementMcpToolCategoryType} from '../../hooks/useManagementMcpTools';
import ManagementMcpToolGroupList, {getToolCountLabel} from '../ManagementMcpToolGroupList';
import {createAreas, createSections} from './managementMcpToolGroupFixtures';

const ICONS = Object.fromEntries(
    [...Object.values(ManagementMcpToolAreaId), ...Object.values(ManagementMcpToolSectionId)].map((id) => [id, BoxIcon])
);

interface RenderListOptionsI {
    canEdit?: boolean;
    parentOff?: {title: string};
    title?: string;
}

const renderList = (
    categories: ManagementMcpToolCategoryType[] = createAreas(),
    {canEdit = true, parentOff, title}: RenderListOptionsI = {}
) => {
    const onCategoryClick = vi.fn();
    const setCategoryEnabled = vi.fn();

    render(
        <ManagementMcpToolGroupList
            canEdit={canEdit}
            categories={categories}
            icons={ICONS}
            onCategoryClick={onCategoryClick}
            parentOff={parentOff}
            setCategoryEnabled={setCategoryEnabled}
            title={title}
        />
    );

    return {onCategoryClick, setCategoryEnabled};
};

describe('ManagementMcpToolGroupList', () => {
    it('renders the title', () => {
        renderList(createSections(), {title: 'Sections'});

        expect(screen.getByRole('heading', {name: 'Sections'})).toBeInTheDocument();
    });

    it('switching an off section on calls setCategoryEnabled', () => {
        const {setCategoryEnabled} = renderList(createSections({embeddedEnabled: false}));

        fireEvent.click(screen.getByRole('switch', {name: 'Turn Embedded on or off'}));

        expect(setCategoryEnabled).toHaveBeenCalledWith('EMBEDDED', true);
    });

    it('shows how many tools are on when some are off', () => {
        renderList();

        expect(screen.getByText('2 of 3 on')).toBeInTheDocument();
        expect(screen.getByText('2 tools')).toBeInTheDocument();
    });

    it('opens a category when its title is clicked', () => {
        const {onCategoryClick} = renderList();

        fireEvent.click(screen.getByRole('button', {name: /Data tables/}));

        expect(onCategoryClick).toHaveBeenCalledWith('DATA_TABLES');
    });

    it('disables switches for non-admins', () => {
        renderList(createAreas(), {canEdit: false});

        expect(screen.getByRole('switch', {name: 'Turn Data tables on or off'})).toBeDisabled();
    });

    it('shows Always on for the core area and no switch', () => {
        renderList(createAreas(), {title: 'Areas'});

        expect(screen.getByText('Always on')).toBeInTheDocument();
        expect(screen.queryByRole('switch', {name: 'Turn Projects and workflows on or off'})).not.toBeInTheDocument();
    });

    it('switching Data tables off calls setCategoryEnabled with DATA_TABLES and false', () => {
        const {setCategoryEnabled} = renderList(createAreas(), {title: 'Areas'});

        fireEvent.click(screen.getByRole('switch', {name: 'Turn Data tables on or off'}));

        expect(setCategoryEnabled).toHaveBeenCalledWith('DATA_TABLES', false);
    });

    it('disables every area switch and says why while the parent section is off', () => {
        renderList(createAreas(), {parentOff: {title: 'Automation'}});

        expect(screen.getByText('Turn Automation on to choose areas.')).toBeInTheDocument();
        expect(screen.getByRole('switch', {name: 'Turn Data tables on or off'})).toBeDisabled();
    });

    it('renders no heading when the title is omitted', () => {
        renderList(createAreas(), {});

        expect(screen.queryByRole('heading')).not.toBeInTheDocument();
    });

    it('lists Platform as always on next to switchable sections', () => {
        renderList(createSections(), {title: 'Sections'});

        expect(screen.getByText('Always on')).toBeInTheDocument();
        expect(screen.queryByRole('switch', {name: 'Turn Platform on or off'})).not.toBeInTheDocument();
        expect(screen.getByRole('switch', {name: 'Turn Embedded on or off'})).toBeInTheDocument();
    });

    it('shows the plain tool count while a category that was turned on is refreshing', () => {
        const dataTablesArea = createAreas()[1];

        const category = {
            ...dataTablesArea,
            enabled: true,
            tools: dataTablesArea.tools.map((tool) => ({...tool, enabled: false})),
        };
        const count = category.tools.length;

        expect(getToolCountLabel(category)).toBe(`0 of ${count} on`);
        expect(getToolCountLabel({...category, refreshing: true})).toBe(`${count} tools`);
    });
});

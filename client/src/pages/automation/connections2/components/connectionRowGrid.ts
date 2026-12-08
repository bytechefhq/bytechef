/**
 * The list is a container, and the rows, column header and loading skeleton lay out by its width, not the window's.
 * Its width depends on the sidebars and on the reader's text size, and the thresholds are in rem, so a reader who
 * enlarges text gets the roomier layout instead of a crushed one-line row.
 */
export const CONNECTION_LIST_CONTAINER_CLASS_NAME = '@container/connections';

/**
 * One grid for the column header, the rows and the loading skeleton, so every column lines up.
 *
 * - From `@4xl` (56rem): one line per connection, every column aligned.
 * - From `@xl` (36rem): two lines, name and status on top, tags and the creation date underneath.
 * - From `@xs` (20rem): the name gets the whole first line, so a long status can never squeeze it out; status and date
 *   go on the second line, tags on the third.
 * - Narrower: the status gets the second line to itself, and the date moves down beside the tags.
 */
export const CONNECTION_ROW_GRID_CLASS_NAME = [
    'grid grid-cols-[1.5rem_minmax(0,1fr)_auto_2.25rem] items-center gap-x-3 gap-y-1 px-3',
    '[grid-template-areas:"expand_name_name_menu"_"._status_status_."_"._tags_date_."]',
    '@xs/connections:[grid-template-areas:"expand_name_name_menu"_"._status_date_."_"._tags_tags_."]',
    '@xl/connections:[grid-template-areas:"expand_name_status_menu"_"._tags_date_."]',
    '@4xl/connections:grid-cols-[1.5rem_minmax(0,1fr)_10rem_10rem_7rem_2.25rem] @4xl/connections:[grid-template-areas:"expand_name_tags_status_date_menu"]',
].join(' ');

export const CONNECTION_ROW_AREA_CLASS_NAMES = {
    date: '[grid-area:date] flex items-center justify-self-end @4xl/connections:justify-self-start',
    expand: '[grid-area:expand]',
    menu: '[grid-area:menu]',
    name: '[grid-area:name]',
    status: '[grid-area:status] flex items-center justify-self-start @xl/connections:justify-self-end @4xl/connections:justify-self-start',
    // `min-w-0` lets the cell be narrower than its tags, so the chips shrink instead of spilling into the next column.
    tags: '[grid-area:tags] min-w-0',
};

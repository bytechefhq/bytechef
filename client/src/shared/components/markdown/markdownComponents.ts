import {Components} from 'react-markdown';

import MarkdownLink from './MarkdownLink';
import MarkdownPicture from './MarkdownPicture';

export const markdownComponents: Components = {a: MarkdownLink, img: MarkdownPicture};

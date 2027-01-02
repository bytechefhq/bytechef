import {MarkdownTextPrimitive} from '@assistant-ui/react-markdown';
import {type ComponentProps, type ReactNode, useContext} from 'react';
import remarkGfm from 'remark-gfm';

import {toOpenableAddress} from '../openableAddress';
import {ChatButton} from './ChatButton';
import {ChatLinkContext} from './chatLinkContext';

const FILE_TEXT = '[file]';

const TEXT_CLASS_NAME =
    'flex flex-col gap-3 text-sm leading-relaxed break-words ' +
    '[&_blockquote]:border-l-2 [&_blockquote]:border-stroke-neutral-secondary [&_blockquote]:pl-3 ' +
    '[&_code]:rounded [&_code]:bg-surface-neutral-secondary [&_code]:px-1 [&_code]:py-0.5 [&_code]:text-xs ' +
    '[&_h1]:text-lg [&_h1]:font-semibold [&_h2]:text-base [&_h2]:font-semibold [&_h3]:font-semibold ' +
    '[&_h4]:font-semibold [&_h5]:font-semibold [&_h6]:font-semibold ' +
    '[&_li>p]:inline [&_ol]:list-decimal [&_ol]:pl-5 [&_ul]:list-disc [&_ul]:pl-5 ' +
    '[&_pre]:overflow-x-auto [&_pre]:rounded-md [&_pre]:bg-surface-neutral-secondary [&_pre]:p-3 [&_pre_code]:p-0';

const ChatLink = ({address, children}: {address: unknown; children: ReactNode}) => {
    const {onOpenLink, publicUrl} = useContext(ChatLinkContext);

    const openableAddress = toOpenableAddress(address, [window.location.origin, publicUrl]);

    if (!openableAddress) {
        return <>{children}</>;
    }

    return (
        <ChatButton
            className="inline text-left font-normal break-words whitespace-normal underline"
            onClick={() => onOpenLink(openableAddress)}
            role="link"
            size="inline"
            title={openableAddress.href}
            variant="link"
        >
            {children}
        </ChatButton>
    );
};

const COMPONENTS: ComponentProps<typeof MarkdownTextPrimitive>['components'] = {
    a: ({children, href}) => <ChatLink address={href}>{children}</ChatLink>,
    img: ({alt, src}) => <ChatLink address={src}>{alt || FILE_TEXT}</ChatLink>,
    table: ({children}) => (
        <div className="overflow-x-auto">
            <table className="border-collapse text-left">{children}</table>
        </div>
    ),
    td: ({children}) => <td className="border border-stroke-neutral-secondary px-2 py-1">{children}</td>,
    th: ({children}) => <th className="border border-stroke-neutral-secondary px-2 py-1 font-semibold">{children}</th>,
};

const REMARK_PLUGINS = [remarkGfm];

export const ChatText = () => (
    <MarkdownTextPrimitive
        className={TEXT_CLASS_NAME}
        components={COMPONENTS}
        defer
        remarkPlugins={REMARK_PLUGINS}
        smooth={false}
        urlTransform={(address) => address}
    />
);

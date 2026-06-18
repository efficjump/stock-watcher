import type { ReactNode } from 'react';

interface Props {
  value?: string | null;
  compact?: boolean;
}

type Block =
  | { type: 'heading'; text: string }
  | { type: 'paragraph'; text: string }
  | { type: 'ul'; items: string[] }
  | { type: 'ol'; items: string[] };

export function MarkdownText({ value, compact = false }: Props) {
  const blocks = parseBlocks(value);
  if (blocks.length === 0) {
    return null;
  }
  return (
    <div className={compact ? 'markdown-text compact' : 'markdown-text'}>
      {blocks.map((block, index) => renderBlock(block, index))}
    </div>
  );
}

function renderBlock(block: Block, index: number) {
  switch (block.type) {
    case 'heading':
      return <h4 key={index}>{renderInline(block.text)}</h4>;
    case 'ul':
      return (
        <ul key={index}>
          {block.items.map((item, itemIndex) => (
            <li key={`${item}-${itemIndex}`}>{renderInline(item)}</li>
          ))}
        </ul>
      );
    case 'ol':
      return (
        <ol key={index}>
          {block.items.map((item, itemIndex) => (
            <li key={`${item}-${itemIndex}`}>{renderInline(item)}</li>
          ))}
        </ol>
      );
    default:
      return <p key={index}>{renderInline(block.text)}</p>;
  }
}

function parseBlocks(value?: string | null): Block[] {
  if (!value?.trim()) {
    return [];
  }
  const blocks: Block[] = [];
  const lines = value.replace(/\r\n/g, '\n').split('\n');
  let paragraph: string[] = [];
  let list: { type: 'ul' | 'ol'; items: string[] } | null = null;

  const flushParagraph = () => {
    if (paragraph.length > 0) {
      blocks.push({ type: 'paragraph', text: paragraph.join(' ') });
      paragraph = [];
    }
  };
  const flushList = () => {
    if (list && list.items.length > 0) {
      blocks.push(list);
    }
    list = null;
  };

  for (const rawLine of lines) {
    const line = rawLine.trim();
    if (!line) {
      flushParagraph();
      flushList();
      continue;
    }
    const heading = line.match(/^#{1,4}\s+(.+)$/);
    if (heading) {
      flushParagraph();
      flushList();
      blocks.push({ type: 'heading', text: stripInlineMarkers(heading[1]).trim() });
      continue;
    }
    const unordered = line.match(/^[-*]\s+(.+)$/);
    if (unordered) {
      flushParagraph();
      if (!list || list.type !== 'ul') {
        flushList();
        list = { type: 'ul', items: [] };
      }
      list.items.push(unordered[1]);
      continue;
    }
    const ordered = line.match(/^\d+[.)]\s+(.+)$/);
    if (ordered) {
      flushParagraph();
      if (!list || list.type !== 'ol') {
        flushList();
        list = { type: 'ol', items: [] };
      }
      list.items.push(ordered[1]);
      continue;
    }
    flushList();
    paragraph.push(line);
  }

  flushParagraph();
  flushList();
  return blocks;
}

function renderInline(text: string): ReactNode[] {
  const nodes: ReactNode[] = [];
  const pattern = /(\*\*[^*]+\*\*|`[^`]+`)/g;
  let lastIndex = 0;
  for (const match of text.matchAll(pattern)) {
    const index = match.index ?? 0;
    if (index > lastIndex) {
      nodes.push(stripInlineMarkers(text.slice(lastIndex, index)));
    }
    const token = match[0];
    if (token.startsWith('**')) {
      nodes.push(<strong key={`${index}-${token}`}>{stripInlineMarkers(token.slice(2, -2))}</strong>);
    } else {
      nodes.push(<code key={`${index}-${token}`}>{token.slice(1, -1)}</code>);
    }
    lastIndex = index + token.length;
  }
  if (lastIndex < text.length) {
    nodes.push(stripInlineMarkers(text.slice(lastIndex)));
  }
  return nodes;
}

function stripInlineMarkers(text: string) {
  return text
    .replace(/\*\*([^*]+)\*\*/g, '$1')
    .replace(/__([^_]+)__/g, '$1')
    .replace(/`([^`]+)`/g, '$1');
}

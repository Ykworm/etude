/**
 * 富文本 ↔ Markdown 转换与 Markdown 预览渲染。
 *
 * - 富文本 → Markdown：用 turndown 把 Tiptap 输出的 HTML 转成 Markdown 源码
 * - Markdown → 富文本：用 markdown-it 把源码渲染成 HTML，再交给 ProseMirror 解析
 * - 预览：markdown-it 实时渲染（html: false，原始 HTML 会被转义；链接协议默认校验，javascript: 不生成链接）
 */
import MarkdownIt from 'markdown-it'
import TurndownService from 'turndown'

const md = new MarkdownIt({ html: false, linkify: true, breaks: false })

export function renderMarkdown(source: string): string {
  return md.render(source)
}

const turndown = new TurndownService({
  headingStyle: 'atx',
  codeBlockStyle: 'fenced',
  bulletListMarker: '-',
  emDelimiter: '*',
})

// Markdown 没有下划线：保内容、去标签（turndown 默认对未知标签就是这样，这里显式声明避免歧义）
turndown.addRule('underline', {
  filter: 'u',
  replacement: (content) => content,
})

// 删除线 ↔ ~~text~~
turndown.addRule('strikethrough', {
  filter: ['del', 's'],
  replacement: (content) => `~~${content}~~`,
})

// 列表项压成紧凑写法：`- 一` / `1. 一`，避免 turndown 默认拆成松散列表（`-   一` + 空行）
turndown.addRule('compactListItem', {
  filter: 'li',
  replacement: (content, node) => {
    const text = content.replace(/^\n+/, '').replace(/\n+$/, '')
    const lines = text
      .split('\n')
      .map((line) => line.trim())
      .filter((line) => line.length > 0)
    const parent = node.parentNode as HTMLElement | null
    let prefix = '- '
    if (parent && parent.nodeName === 'OL') {
      const start = parent.getAttribute('start')
      const index = Array.prototype.indexOf.call(parent.children, node)
      prefix = `${start ? Number(start) + index : index + 1}. `
    }
    if (lines.length === 0) return ''
    return `${prefix}${lines[0]}${lines.length > 1 ? `\n  ${lines.slice(1).join('\n  ')}` : ''}\n`
  },
})

export function htmlToMarkdown(html: string): string {
  return turndown.turndown(html).replace(/\n{3,}/g, '\n\n').trimEnd() + '\n'
}

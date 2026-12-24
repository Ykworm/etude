/**
 * 富文本图片节点：正文里仍保存 /api/files/F-…，显示时再去读包装后的 JSON 并换成 blob URL。
 * 这样 getHTML() / Markdown 转换拿到的仍是稳定文件地址，不会把 blob: 写回文档。
 */
import { Image } from '@tiptap/extension-image'
import { resolveFileSrc } from './api'

export const FileImage = Image.extend({
  addNodeView() {
    return ({ node }) => {
      const img = document.createElement('img')
      const apply = (attrs: Record<string, unknown>) => {
        const src = typeof attrs.src === 'string' ? attrs.src : ''
        const alt = typeof attrs.alt === 'string' ? attrs.alt : ''
        const title = typeof attrs.title === 'string' ? attrs.title : ''
        img.alt = alt
        if (title) {
          img.title = title
        } else {
          img.removeAttribute('title')
        }
        if (!src) {
          img.removeAttribute('src')
          return
        }
        void resolveFileSrc(src)
          .then((displaySrc) => {
            img.src = displaySrc
          })
          .catch(() => {
            img.src = src
          })
      }
      apply(node.attrs)
      return {
        dom: img,
        update: (updated) => {
          if (updated.type.name !== node.type.name) {
            return false
          }
          apply(updated.attrs)
          return true
        },
      }
    }
  },
})

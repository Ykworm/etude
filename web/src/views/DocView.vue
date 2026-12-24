<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { EditorContent, useEditor } from '@tiptap/vue-3'
import StarterKit from '@tiptap/starter-kit'
import { FileImage } from '../fileImage'
import { Collaboration } from '@tiptap/extension-collaboration'
import { CollaborationCaret } from '@tiptap/extension-collaboration-caret'
import { DOMParser as PMDOMParser } from '@tiptap/pm/model'
import { prosemirrorToYXmlFragment } from '@tiptap/y-tiptap'
import AppShell from '../components/AppShell.vue'
import MarkdownSplitEditor from '../components/doc/MarkdownSplitEditor.vue'
import { api, ApiError, session, uploadDocumentImage, type DocumentDetail } from '../api'
import { useCollabDoc, type EditMode } from '../composables/useCollabDoc'
import { htmlToMarkdown, renderMarkdown } from '../markdown'

const route = useRoute()
const docId = String(route.params.documentId)
const tenantId = session.user?.enterpriseId ?? ''
const collabUrl = import.meta.env.VITE_COLLAB_URL ?? 'ws://127.0.0.1:1235'
const userName = session.user?.name ?? '成员'

const doc = ref<DocumentDetail | null>(null)
const loading = ref(true)
const loadError = ref('')
const actionError = ref('')

// 模式切换时的批量写入用独立 origin，避免被 Markdown 编辑器的撤销栈回退掉
const CONVERT_ORIGIN = Symbol('etude-mode-switch')

const {
  ydoc,
  mdText,
  meta,
  provider,
  userColor,
  connection,
  connectionError,
  connectionText,
  onlineUsers,
} = useCollabDoc(docId, collabUrl, session.token ?? '', session.user?.id ?? 'x', userName)

const editor = useEditor({
  editable: false,
  editorProps: {
    handlePaste: (_view, event) => handleRichPaste(event),
  },
  extensions: [
    StarterKit.configure({ undoRedo: false }),
    FileImage.configure({ allowBase64: false }),
    Collaboration.configure({ document: ydoc, field: 'default', provider }),
    CollaborationCaret.configure({ provider, user: { name: userName, color: userColor } }),
  ],
})

const canEdit = computed(() => !!doc.value?.canWrite)
const permissionText = computed(() => (canEdit.value ? '可编辑' : '只读'))
const permissionClass = computed(() => (canEdit.value ? 'badge-ok' : 'badge-muted'))
const mode = ref<EditMode>(meta.get('mode') === 'markdown' ? 'markdown' : 'rich')

function syncEditability() {
  if (editor.value) {
    editor.value.setEditable(canEdit.value && mode.value === 'rich')
  }
}

function isActive(name: string, attrs?: Record<string, unknown>): boolean {
  const e = editor.value
  return !!e && e.isActive(name, attrs)
}

function setBlock(kind: 'paragraph' | 1 | 2 | 3) {
  const e = editor.value
  if (!e || !canEdit.value) return
  if (kind === 'paragraph') {
    e.chain().focus().setParagraph().run()
  } else {
    e.chain().focus().toggleHeading({ level: kind }).run()
  }
}

function toggleMark(kind: 'bold' | 'italic' | 'underline' | 'strike' | 'code') {
  const e = editor.value
  if (!e || !canEdit.value) return
  const chain = e.chain().focus()
  if (kind === 'bold') chain.toggleBold()
  else if (kind === 'italic') chain.toggleItalic()
  else if (kind === 'underline') chain.toggleUnderline()
  else if (kind === 'strike') chain.toggleStrike()
  else chain.toggleCode()
  chain.run()
}

function toggleBlock(kind: 'blockquote' | 'bulletList' | 'orderedList' | 'codeBlock') {
  const e = editor.value
  if (!e || !canEdit.value) return
  const chain = e.chain().focus()
  if (kind === 'blockquote') chain.toggleBlockquote()
  else if (kind === 'bulletList') chain.toggleBulletList()
  else if (kind === 'orderedList') chain.toggleOrderedList()
  else chain.toggleCodeBlock()
  chain.run()
}

function insertHr() {
  const e = editor.value
  if (!e || !canEdit.value) return
  e.chain().focus().setHorizontalRule().run()
}

function editLink() {
  const e = editor.value
  if (!e || !canEdit.value) return
  const prev = (e.getAttributes('link')?.href as string | undefined) ?? ''
  const input = window.prompt('链接地址（留空则取消链接）', prev)
  if (input === null) return
  const href = input.trim()
  if (!href) {
    e.chain().focus().extendMarkRange('link').unsetLink().run()
    return
  }
  if (!/^(https?:\/\/|mailto:)/i.test(href)) {
    actionError.value = '链接地址要以 http://、https:// 或 mailto: 开头'
    return
  }
  actionError.value = ''
  e.chain().focus().extendMarkRange('link').setLink({ href }).run()
}

function clearFormat() {
  const e = editor.value
  if (!e || !canEdit.value) return
  e.chain().focus().unsetAllMarks().clearNodes().run()
}

const imageInput = ref<HTMLInputElement | null>(null)
const uploadingImage = ref(false)
const IMAGE_TYPES = ['image/png', 'image/jpeg', 'image/gif', 'image/webp']
const IMAGE_MAX_BYTES = 5 * 1024 * 1024

function pickImage() {
  if (!canEdit.value || uploadingImage.value) return
  imageInput.value?.click()
}

function imageFileError(file: File): string {
  if (!IMAGE_TYPES.includes(file.type)) return '只支持 PNG / JPEG / GIF / WebP 图片'
  if (file.size > IMAGE_MAX_BYTES) return '图片不能超过 5MB'
  return ''
}

async function uploadAndInsertImage(file: File) {
  const err = imageFileError(file)
  if (err) {
    actionError.value = err
    return
  }
  actionError.value = ''
  uploadingImage.value = true
  try {
    const uploaded = await uploadDocumentImage(tenantId, docId, file)
    if (!editor.value) return
    editor.value.chain().focus().setImage({ src: uploaded.url, alt: uploaded.name }).run()
  } catch (e) {
    actionError.value = e instanceof ApiError ? e.message : '图片上传失败，请稍后重试'
  } finally {
    uploadingImage.value = false
  }
}

async function onImagePicked(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file || !canEdit.value || !editor.value) return
  await uploadAndInsertImage(file)
}

function handleRichPaste(event: ClipboardEvent): boolean {
  if (!canEdit.value) return false
  const items = event.clipboardData?.items
  if (!items) return false
  const files: File[] = []
  for (let i = 0; i < items.length; i++) {
    const item = items[i]
    if (item.kind === 'file' && item.type.startsWith('image/')) {
      const file = item.getAsFile()
      if (file) files.push(file)
    }
  }
  if (files.length === 0) return false
  event.preventDefault()
  void (async () => {
    for (const file of files) {
      await uploadAndInsertImage(file)
    }
  })()
  return true
}

function undoEdit() {
  editor.value?.commands.undo()
}

function redoEdit() {
  editor.value?.commands.redo()
}

function switchMode(target: EditMode) {
  if (target === mode.value || !canEdit.value || !editor.value) return
  actionError.value = ''
  if (target === 'markdown') {
    const source = htmlToMarkdown(editor.value.getHTML())
    ydoc.transact(() => {
      mdText.delete(0, mdText.length)
      mdText.insert(0, source)
    }, CONVERT_ORIGIN)
    ydoc.transact(() => {
      meta.set('mode', 'markdown')
    }, CONVERT_ORIGIN)
  } else {
    const html = renderMarkdown(mdText.toString())
    const container = window.document.createElement('div')
    container.innerHTML = html
    const pmDoc = PMDOMParser.fromSchema(editor.value.schema).parse(container)
    ydoc.transact(() => {
      prosemirrorToYXmlFragment(pmDoc, ydoc.getXmlFragment('default'))
    }, CONVERT_ORIGIN)
    ydoc.transact(() => {
      meta.set('mode', 'rich')
    }, CONVERT_ORIGIN)
  }
}

const metaObserver = () => {
  queueMicrotask(() => {
    const next: EditMode = meta.get('mode') === 'markdown' ? 'markdown' : 'rich'
    if (next !== mode.value) {
      mode.value = next
      syncEditability()
    }
  })
}

let pollTimer: number | undefined

watch([editor, canEdit], syncEditability, { immediate: true })

async function loadDoc(silent = false) {
  if (!tenantId) {
    loadError.value = '当前账号没有归属企业，无法打开文档'
    loading.value = false
    return
  }
  if (!silent) loading.value = true
  try {
    doc.value = await api<DocumentDetail>(`/api/tenants/${tenantId}/documents/${docId}`)
    if (!silent) loadError.value = ''
  } catch (e) {
    if (!silent) {
      loadError.value = e instanceof ApiError ? e.message : '文档加载失败'
    }
  } finally {
    if (!silent) loading.value = false
  }
}

onMounted(() => {
  loadDoc()
  pollTimer = window.setInterval(() => {
    if (!window.document.hidden) {
      loadDoc(true)
    }
  }, 3000)
  meta.observe(metaObserver)
  mode.value = meta.get('mode') === 'markdown' ? 'markdown' : 'rich'
  syncEditability()
})

onBeforeUnmount(() => {
  if (pollTimer) window.clearInterval(pollTimer)
  meta.unobserve(metaObserver)
  editor.value?.destroy()
})
</script>

<template>
  <AppShell>
    <main class="container container-wide">
      <div class="crumbs">
        <RouterLink to="/projects">我的项目</RouterLink>
        <span>/</span>
        <RouterLink v-if="doc" :to="`/projects/${doc.projectId}`">{{ doc.projectName }}</RouterLink>
        <span v-else>/</span>
        <span>/</span>
        <span>文档</span>
      </div>

      <div v-if="loading" class="card pad muted">加载中…</div>
      <div v-else-if="loadError" class="card pad error-box">
        {{ loadError }}
        <button class="btn btn-sm" type="button" @click="loadDoc()">重试</button>
      </div>

      <template v-else-if="doc">
        <div class="doc-head">
          <div>
            <h1>{{ doc.title }} <span class="badge" :class="permissionClass">{{ permissionText }}</span></h1>
            <p class="sub">
              编号 {{ doc.id }} · 所属项目 {{ doc.projectName }} · 我的角色 {{ doc.myRole }} · 最近编辑
              {{ doc.updatedByName ?? '—' }} {{ doc.updatedAt }}
            </p>
          </div>
        </div>

        <p v-if="actionError" class="banner error">{{ actionError }}</p>
        <p v-if="!doc.canWrite" class="banner info">
          你是本项目的只读角色：可以查看正文、看到别人的实时修改，但不能编辑。
        </p>
        <p v-else class="banner info">
          你是本项目的可写角色：可以直接编辑；可写成员可以多人同时编辑同一份文档，修改实时合并。
        </p>
        <p v-if="connection === 'failed'" class="banner error">
          协作通道连接失败{{ connectionError }}
        </p>

        <div class="doc-layout">
          <div class="card doc-editor-card">
            <div class="editor-bar">
              <span class="dot" :class="connection === 'synced' ? 'dot-ok' : 'dot-warn'"></span>
              <span>协作通道：{{ connectionText }}</span>
              <span class="sep">·</span>
              <span>{{ mode === 'markdown' ? 'Markdown 源码' : '富文本' }} · {{ canEdit ? '可编辑' : '只读' }}</span>
              <div class="mode-switch" role="tablist" aria-label="编辑模式">
                <button
                  type="button"
                  class="seg"
                  :class="{ active: mode === 'rich' }"
                  :disabled="!canEdit"
                  :title="canEdit ? '切到富文本编辑器' : '只读角色不能切换编辑模式'"
                  @click="switchMode('rich')"
                >
                  富文本
                </button>
                <button
                  type="button"
                  class="seg"
                  :class="{ active: mode === 'markdown' }"
                  :disabled="!canEdit"
                  :title="canEdit ? '切到 Markdown 源码协同（左侧源码 / 右侧预览）' : '只读角色不能切换编辑模式'"
                  @click="switchMode('markdown')"
                >
                  Markdown 源码
                </button>
              </div>
            </div>

            <div v-show="mode === 'rich'">
              <div class="rich-toolbar" role="toolbar" aria-label="富文本工具栏">
                <div class="tb-group">
                  <button type="button" class="tb-btn" title="撤销 (Ctrl/⌘+Z)" :disabled="!canEdit" @click="undoEdit">撤销</button>
                  <button type="button" class="tb-btn" title="重做 (Ctrl/⌘+Shift+Z)" :disabled="!canEdit" @click="redoEdit">重做</button>
                </div>
                <span class="tb-sep"></span>
                <div class="tb-group">
                  <button type="button" class="tb-btn" :class="{ active: isActive('paragraph') }" title="正文段落" :disabled="!canEdit" @click="setBlock('paragraph')">正文</button>
                  <button type="button" class="tb-btn" :class="{ active: isActive('heading', { level: 1 }) }" title="一级标题" :disabled="!canEdit" @click="setBlock(1)">H1</button>
                  <button type="button" class="tb-btn" :class="{ active: isActive('heading', { level: 2 }) }" title="二级标题" :disabled="!canEdit" @click="setBlock(2)">H2</button>
                  <button type="button" class="tb-btn" :class="{ active: isActive('heading', { level: 3 }) }" title="三级标题" :disabled="!canEdit" @click="setBlock(3)">H3</button>
                </div>
                <span class="tb-sep"></span>
                <div class="tb-group">
                  <button type="button" class="tb-btn tb-glyph" :class="{ active: isActive('bold') }" title="加粗 (Ctrl/⌘+B)" :disabled="!canEdit" @click="toggleMark('bold')"><b>B</b></button>
                  <button type="button" class="tb-btn tb-glyph" :class="{ active: isActive('italic') }" title="斜体 (Ctrl/⌘+I)" :disabled="!canEdit" @click="toggleMark('italic')"><i>I</i></button>
                  <button type="button" class="tb-btn tb-glyph" :class="{ active: isActive('underline') }" title="下划线 (Ctrl/⌘+U)" :disabled="!canEdit" @click="toggleMark('underline')"><u>U</u></button>
                  <button type="button" class="tb-btn tb-glyph" :class="{ active: isActive('strike') }" title="删除线" :disabled="!canEdit" @click="toggleMark('strike')"><s>S</s></button>
                  <button type="button" class="tb-btn" :class="{ active: isActive('code') }" title="行内代码" :disabled="!canEdit" @click="toggleMark('code')">行内代码</button>
                </div>
                <span class="tb-sep"></span>
                <div class="tb-group">
                  <button type="button" class="tb-btn" :class="{ active: isActive('blockquote') }" title="引用" :disabled="!canEdit" @click="toggleBlock('blockquote')">引用</button>
                  <button type="button" class="tb-btn" :class="{ active: isActive('bulletList') }" title="无序列表" :disabled="!canEdit" @click="toggleBlock('bulletList')">• 列表</button>
                  <button type="button" class="tb-btn" :class="{ active: isActive('orderedList') }" title="有序列表" :disabled="!canEdit" @click="toggleBlock('orderedList')">1. 列表</button>
                  <button type="button" class="tb-btn" :class="{ active: isActive('codeBlock') }" title="代码块" :disabled="!canEdit" @click="toggleBlock('codeBlock')">代码块</button>
                  <button type="button" class="tb-btn" title="分隔线" :disabled="!canEdit" @click="insertHr">分隔线</button>
                </div>
                <span class="tb-sep"></span>
                <div class="tb-group">
                  <button type="button" class="tb-btn" :class="{ active: isActive('link') }" title="链接" :disabled="!canEdit" @click="editLink">链接</button>
                  <button
                    type="button"
                    class="tb-btn"
                    title="插入图片（PNG / JPEG / GIF / WebP，不超过 5MB）"
                    :disabled="!canEdit || uploadingImage"
                    @click="pickImage"
                  >
                    {{ uploadingImage ? '上传中…' : '图片' }}
                  </button>
                  <button type="button" class="tb-btn" title="清除格式（去掉加粗、斜体、标题、列表等）" :disabled="!canEdit" @click="clearFormat">清除格式</button>
                </div>
              </div>
              <input
                ref="imageInput"
                type="file"
                class="image-file-input"
                accept="image/png,image/jpeg,image/gif,image/webp"
                @change="onImagePicked"
              />
              <EditorContent :editor="editor" class="doc-editor" />
            </div>

            <MarkdownSplitEditor
              v-if="mode === 'markdown'"
              :tenant-id="tenantId"
              :doc-id="docId"
              :can-edit="canEdit"
              :md-text="mdText"
              :provider="provider"
              @error="actionError = $event"
              @uploading="uploadingImage = $event"
            />

            <p v-if="canEdit && mode === 'rich'" class="editor-hint">
              现在可以直接打字，也可以直接粘贴截图 / 图片（自动上传并插入）；再开一个标签页用另一个可写账号打开同一份文档，两人可以同时改，光标与修改实时出现并合并。
            </p>
            <p v-else-if="canEdit" class="editor-hint">
              现在可以在左侧改 Markdown 源码，右侧预览实时更新；也可以直接粘贴图片，会自动上传并在光标处插入 `![文件名](/api/files/F-…)`。其他在线成员同时也能改，输入实时合并。
            </p>
            <p v-else-if="mode === 'markdown'" class="editor-hint">
              Markdown 源码只读（演示：可写成员改了源码，你这边左侧源码和右侧预览都会实时更新）
            </p>
            <p v-else class="editor-hint">
              正文只读（演示：可写成员改了正文，你会实时看到）
            </p>
          </div>

          <aside class="doc-side">
            <div class="card pad">
              <h3>协作状态</h3>
              <div class="kv"><span>编辑模式</span><b>{{ mode === 'markdown' ? 'Markdown 源码' : '富文本' }}</b></div>
              <div class="kv"><span>协作通道</span><b>{{ connectionText }}</b></div>
              <div class="kv"><span>我的角色</span><b>{{ doc.myRole }}</b></div>
              <div class="kv"><span>我的权限</span><b>{{ canEdit ? '可编辑（多人同时）' : '只读' }}</b></div>
              <p class="side-note">
                在线 {{ onlineUsers.length }} 人：
                <span v-for="u in onlineUsers" :key="u.name + u.color" class="online-user">
                  <span class="online-dot" :style="{ background: u.color }"></span>{{ u.name }}
                </span>
              </p>
              <p class="side-note">可编辑 {{ doc.editableCount }} 人 · 只读 {{ doc.readonlyCount }} 人</p>
            </div>
            <div class="card pad">
              <h3>怎么验证「多人编辑」</h3>
              <ol class="side-steps">
                <li>再开一个浏览器标签页，登录另一个可写账号（例如 苏婉青）。</li>
                <li>两个标签页打开同一份文档——都能直接编辑，不需要「领写锁」。</li>
                <li>A 和 B 同时打字：两边的输入会合并，互相实时看到（Yjs 自动合并冲突）。</li>
                <li>任一人把模式切到「Markdown 源码」：正文转成 Markdown 放进 Y.Text；所有人自动跟着切，都能改源码，右边实时预览。</li>
                <li>切回「富文本」后内容仍是富文本；刷新或重连后正文仍在。只读角色（例如 韩思成）能看、不能改。</li>
              </ol>
            </div>
          </aside>
        </div>
      </template>
    </main>
  </AppShell>
</template>

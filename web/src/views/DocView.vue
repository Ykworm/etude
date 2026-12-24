<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { EditorContent, useEditor } from '@tiptap/vue-3'
import StarterKit from '@tiptap/starter-kit'
import { Collaboration } from '@tiptap/extension-collaboration'
import { CollaborationCaret } from '@tiptap/extension-collaboration-caret'
import { DOMParser as PMDOMParser } from '@tiptap/pm/model'
import { prosemirrorToYXmlFragment } from '@tiptap/y-tiptap'
import { HocuspocusProvider } from '@hocuspocus/provider'
import * as Y from 'yjs'
import { basicSetup } from 'codemirror'
import { Compartment, EditorState } from '@codemirror/state'
import { EditorView } from '@codemirror/view'
import { markdown } from '@codemirror/lang-markdown'
import { yCollab } from 'y-codemirror.next'
import AppHeader from '../components/AppHeader.vue'
import { api, ApiError, session, type DocumentDetail } from '../api'
import { htmlToMarkdown, renderMarkdown } from '../markdown'

type EditMode = 'rich' | 'markdown'

const route = useRoute()
const docId = String(route.params.documentId)
const tenantId = session.user?.enterpriseId ?? ''
const collabUrl = import.meta.env.VITE_COLLAB_URL ?? 'ws://127.0.0.1:1235'

const doc = ref<DocumentDetail | null>(null)
const loading = ref(true)
const loadError = ref('')
const actionError = ref('')
const actionBusy = ref(false)
const connection = ref<'connecting' | 'synced' | 'failed'>('connecting')
const connectionError = ref('')

const userName = session.user?.name ?? '成员'
const palette = ['#2f6fb5', '#b26a00', '#2f8f5b', '#8f3f56', '#6b5bd2', '#0e7c86']
const color = palette[Math.abs(hashCode(session.user?.id ?? 'x')) % palette.length]

function hashCode(text: string): number {
  let h = 0
  for (let i = 0; i < text.length; i++) {
    h = (h * 31 + text.charCodeAt(i)) | 0
  }
  return h
}

// 协作文档：同一个 Y.Doc 里放三样东西
// - 'default'：富文本正文（Y.XmlFragment，Tiptap 读写）
// - 'markdown'：Markdown 源码（Y.Text，CodeMirror 读写；纯源码协同，多人同时改不冲突）
// - 'meta'：文档级设置（编辑模式 rich / markdown，所有在线的人同步看到）
const ydoc = new Y.Doc()
const mdText = ydoc.getText('markdown')
const meta = ydoc.getMap<EditMode>('meta')
// 模式切换时的批量写入用独立 origin，避免被 Markdown 编辑器的撤销栈回退掉
const CONVERT_ORIGIN = Symbol('tako-mode-switch')

const provider = new HocuspocusProvider({
  url: collabUrl,
  name: docId,
  document: ydoc,
  token: session.token ?? '',
  onSynced: ({ state }) => {
    if (state) {
      connection.value = 'synced'
      connectionError.value = ''
    }
  },
  onAuthenticationFailed: (data) => {
    connection.value = 'failed'
    connectionError.value = data?.reason ? `：${data.reason}` : ''
  },
  onDisconnect: () => {
    if (connection.value === 'synced') {
      connection.value = 'connecting'
    }
  },
})
provider.awareness?.setLocalStateField('user', { name: userName, color })

const editor = useEditor({
  editable: false,
  extensions: [
    StarterKit.configure({ undoRedo: false }),
    Collaboration.configure({ document: ydoc, field: 'default', provider }),
    CollaborationCaret.configure({ provider, user: { name: userName, color } }),
  ],
})

const lock = computed(() => doc.value?.lock ?? null)
const isMine = computed(
  () => !!lock.value && lock.value.holderType === 'member' && lock.value.holderId === session.user?.id,
)
const canEdit = computed(() => isMine.value)

// ---------- 编辑模式：富文本 / Markdown 源码 ----------
const mode = ref<EditMode>(meta.get('mode') === 'markdown' ? 'markdown' : 'rich')
const previewHtml = ref('')
const cmHost = ref<HTMLElement | null>(null)
let cmView: EditorView | null = null
let cmUndo: Y.UndoManager | null = null
let previewObserver: (() => void) | null = null
const editableComp = new Compartment()
const readOnlyComp = new Compartment()

function refreshPreview() {
  previewHtml.value = renderMarkdown(mdText.toString())
}

function mountMarkdown() {
  if (cmView || !cmHost.value) return
  refreshPreview()
  cmUndo = new Y.UndoManager(mdText)
  const state = EditorState.create({
    doc: mdText.toString(),
    extensions: [
      basicSetup,
      markdown(),
      EditorView.lineWrapping,
      editableComp.of(EditorView.editable.of(canEdit.value)),
      readOnlyComp.of(EditorState.readOnly.of(!canEdit.value)),
      yCollab(mdText, provider.awareness, { undoManager: cmUndo }),
    ],
  })
  cmView = new EditorView({ state, parent: cmHost.value })
  previewObserver = () => refreshPreview()
  mdText.observe(previewObserver)
}

function unmountMarkdown() {
  if (previewObserver) {
    mdText.unobserve(previewObserver)
    previewObserver = null
  }
  if (cmView) {
    cmView.destroy()
    cmView = null
  }
  if (cmUndo) {
    cmUndo.destroy()
    cmUndo = null
  }
  previewHtml.value = ''
}

function syncEditability() {
  if (editor.value) {
    editor.value.setEditable(canEdit.value && mode.value === 'rich')
  }
  if (cmView) {
    cmView.dispatch({
      effects: [
        editableComp.reconfigure(EditorView.editable.of(canEdit.value)),
        readOnlyComp.reconfigure(EditorState.readOnly.of(!canEdit.value)),
      ],
    })
  }
}

async function applyMode() {
  if (mode.value === 'markdown') {
    await nextTick()
    mountMarkdown()
  } else {
    unmountMarkdown()
  }
  syncEditability()
}

/**
 * 切换编辑模式（只有持锁的人能切）：
 * - 富文本 → Markdown：把当前富文本转成 Markdown 写进 Y.Text('markdown')
 * - Markdown → 富文本：把 Y.Text('markdown') 渲染成 HTML，解析成 ProseMirror 文档写回 Y.XmlFragment('default')
 * 两样东西写在同一个 Yjs 事务里，并同步 meta.mode，其他在线的人自动跟着切。
 */
// ---------- 富文本工具栏 ----------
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

function undoEdit() {
  editor.value?.commands.undo()
}

function redoEdit() {
  editor.value?.commands.redo()
}

function switchMode(target: EditMode) {
  if (target === mode.value || !isMine.value || !editor.value) return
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
    // 注意：替换 Y.XmlFragment 与改 meta.mode 必须分成两个事务。
    // 合在一起时 meta 观察者会在富文本绑定把 Yjs 变化画到编辑器之前就触发 setEditable，
    // 绑定会拿旧的编辑器内容回写 Yjs，把刚转换好的正文又盖回去。
    ydoc.transact(() => {
      prosemirrorToYXmlFragment(pmDoc, ydoc.getXmlFragment('default'))
    }, CONVERT_ORIGIN)
    ydoc.transact(() => {
      meta.set('mode', 'rich')
    }, CONVERT_ORIGIN)
  }
}

const metaObserver = () => {
  // 等本次 Yjs 事务的所有观察者跑完（尤其是富文本绑定把新正文画到编辑器），
  // 再切换视图/可编辑状态，避免拿旧内容回写 Yjs。
  queueMicrotask(() => {
    const next: EditMode = meta.get('mode') === 'markdown' ? 'markdown' : 'rich'
    if (next !== mode.value) {
      mode.value = next
      void applyMode()
    }
  })
}

const lockText = computed(() => {
  if (!doc.value) return ''
  if (!doc.value.lock) return '未锁定'
  if (isMine.value) return '你正在编辑'
  if (doc.value.lock.holderType === 'agent') return 'Agent 写入中'
  return '成员编辑中'
})

const lockClass = computed(() => {
  if (!doc.value?.lock) return 'badge-muted'
  if (isMine.value) return 'badge-ok'
  return doc.value.lock.holderType === 'agent' ? 'badge-warn' : 'badge-info'
})

const connectionText = computed(() => {
  if (connection.value === 'synced') return '已连接'
  if (connection.value === 'failed') return '连接失败'
  return '连接中…'
})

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

async function startEdit() {
  actionBusy.value = true
  actionError.value = ''
  try {
    await api(`/api/tenants/${tenantId}/documents/${docId}/locks`, {
      method: 'POST',
      body: JSON.stringify({ holderType: 'member' }),
    })
    await loadDoc(true)
  } catch (e) {
    if (e instanceof ApiError) {
      const holderName = e.details?.holderName ? `「${String(e.details.holderName)}」` : ''
      actionError.value = e.code === '40901' ? `文档正被${holderName}编辑，写锁释放后才能开始编辑` : e.message
    } else {
      actionError.value = '领取写锁失败，请稍后重试'
    }
    await loadDoc(true)
  } finally {
    actionBusy.value = false
  }
}

async function stopEdit() {
  actionBusy.value = true
  actionError.value = ''
  try {
    await api(`/api/tenants/${tenantId}/documents/${docId}/locks`, { method: 'DELETE' })
    await loadDoc(true)
  } catch (e) {
    actionError.value = e instanceof ApiError ? e.message : '释放写锁失败，请稍后重试'
  } finally {
    actionBusy.value = false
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
  void applyMode()
})

onBeforeUnmount(() => {
  if (pollTimer) window.clearInterval(pollTimer)
  meta.unobserve(metaObserver)
  unmountMarkdown()
  editor.value?.destroy()
  provider.destroy()
  ydoc.destroy()
})
</script>

<template>
  <div>
    <AppHeader />
    <main class="container">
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
            <h1>{{ doc.title }} <span class="badge" :class="lockClass">{{ lockText }}</span></h1>
            <p class="sub">
              编号 {{ doc.id }} · 所属项目 {{ doc.projectName }} · 我的角色 {{ doc.myRole }} · 最近编辑
              {{ doc.updatedByName ?? '—' }} {{ doc.updatedAt }}
            </p>
          </div>
          <div class="doc-actions">
            <button
              v-if="isMine"
              class="btn btn-primary"
              type="button"
              :disabled="actionBusy"
              @click="stopEdit"
            >
              {{ actionBusy ? '处理中…' : '结束编辑' }}
            </button>
            <button
              v-else
              class="btn btn-primary"
              type="button"
              :disabled="actionBusy || !!lock || !doc.canWrite"
              @click="startEdit"
            >
              {{ actionBusy ? '处理中…' : '开始编辑' }}
            </button>
          </div>
        </div>

        <p v-if="actionError" class="banner error">{{ actionError }}</p>
        <p v-if="!doc.canWrite" class="banner info">
          你是本项目的只读角色：可以查看正文、看到别人的实时修改，但不能编辑。
        </p>
        <p v-else-if="lock && !isMine" class="banner warn">
          文档正被「{{ lock.holderName }}」编辑（{{ lock.lockedAt }} 起），写锁释放后才能开始编辑。
        </p>
        <p v-else-if="!lock" class="banner info">
          当前是只读视图：点击右上「开始编辑」领取写锁后，正文才能修改。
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
              <span>{{ mode === 'markdown' ? 'Markdown 源码' : '富文本' }} · {{ canEdit ? '编辑中' : '只读' }}</span>
              <div class="mode-switch" role="tablist" aria-label="编辑模式">
                <button
                  type="button"
                  class="seg"
                  :class="{ active: mode === 'rich' }"
                  :disabled="!isMine || actionBusy"
                  :title="isMine ? '切到富文本编辑器' : '先点右上「开始编辑」领取写锁后才能切换模式'"
                  @click="switchMode('rich')"
                >
                  富文本
                </button>
                <button
                  type="button"
                  class="seg"
                  :class="{ active: mode === 'markdown' }"
                  :disabled="!isMine || actionBusy"
                  :title="isMine ? '切到 Markdown 源码协同（左侧源码 / 右侧预览）' : '先点右上「开始编辑」领取写锁后才能切换模式'"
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
                  <button type="button" class="tb-btn" title="清除格式（去掉加粗、斜体、标题、列表等）" :disabled="!canEdit" @click="clearFormat">清除格式</button>
                </div>
              </div>
              <EditorContent :editor="editor" class="doc-editor" />
            </div>

            <div v-if="mode === 'markdown'" class="md-editor">
              <div class="md-pane">
                <div class="md-pane-head">
                  <span>Markdown 源码</span>
                  <span class="muted">{{ canEdit ? '可编辑（Y.Text 协同）' : '只读' }}</span>
                </div>
                <div ref="cmHost" class="md-cm-host"></div>
              </div>
              <div class="md-pane">
                <div class="md-pane-head">
                  <span>预览</span>
                  <span class="muted">markdown-it 实时渲染</span>
                </div>
                <div class="md-preview" v-html="previewHtml"></div>
              </div>
            </div>

            <p v-if="canEdit && mode === 'rich'" class="editor-hint">
              现在可以打字了；再开一个标签页用另一账号打开同一份文档，能看到你正在编辑、光标与修改实时出现。
            </p>
            <p v-else-if="canEdit" class="editor-hint">
              现在可以在左侧改 Markdown 源码，右侧预览实时更新；另一个标签页能看到你的输入。切回「富文本」会把源码转回富文本正文。
            </p>
            <p v-else-if="mode === 'markdown'" class="editor-hint">
              Markdown 源码只读（演示：持锁的人改了源码，你这边左侧源码和右侧预览都会实时更新）
            </p>
            <p v-else class="editor-hint">
              正文只读（演示：用不同账号的两个标签页同时打开同一文档，可以观察写锁与实时同步）
            </p>
          </div>

          <aside class="doc-side">
            <div class="card pad">
              <h3>写锁状态</h3>
              <div class="kv"><span>持有者</span><b>{{ isMine ? `你（${lock?.holderName ?? ''}）` : (lock?.holderName ?? '未锁定') }}</b></div>
              <div class="kv"><span>锁定时间</span><b>{{ lock?.lockedAt ?? '—' }}</b></div>
              <div class="kv"><span>编辑模式</span><b>{{ mode === 'markdown' ? 'Markdown 源码' : '富文本' }}</b></div>
              <div class="kv"><span>协作通道</span><b>{{ connectionText }}</b></div>
              <div class="kv"><span>我的角色</span><b>{{ doc.myRole }}</b></div>
              <p class="side-note">可编辑 {{ doc.editableCount }} 人 · 只读 {{ doc.readonlyCount }} 人</p>
            </div>
            <div class="card pad">
              <h3>怎么验证「多人编辑」</h3>
              <ol class="side-steps">
                <li>再开一个浏览器标签页，登录另一个账号（例如 苏婉青）。</li>
                <li>两个标签页打开同一份文档；只有持有写锁的人能编辑。</li>
                <li>先由 A 点「开始编辑」修改一段；B 的点「开始编辑」会被拦下（写锁被占用）。</li>
                <li>持锁的人把模式切到「Markdown 源码」：正文转成 Markdown 放进 Y.Text，左边源码、右边预览；另一个人自动跟着切。</li>
                <li>A 点「结束编辑」后 B 领锁继续改；切回「富文本」后内容仍是富文本；刷新或重连后正文仍在。</li>
              </ol>
            </div>
          </aside>
        </div>
      </template>
    </main>
  </div>
</template>

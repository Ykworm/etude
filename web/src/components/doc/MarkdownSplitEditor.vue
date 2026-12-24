<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import type { HocuspocusProvider } from '@hocuspocus/provider'
import * as Y from 'yjs'
import { basicSetup } from 'codemirror'
import { Compartment, EditorState } from '@codemirror/state'
import { EditorView } from '@codemirror/view'
import { markdown } from '@codemirror/lang-markdown'
import { yCollab } from 'y-codemirror.next'
import { ApiError, hydrateFileImages, uploadDocumentImage } from '../../api'
import { renderMarkdown } from '../../markdown'

const props = defineProps<{
  tenantId: string
  docId: string
  canEdit: boolean
  mdText: Y.Text
  provider: HocuspocusProvider
}>()

const emit = defineEmits<{
  error: [message: string]
  uploading: [busy: boolean]
}>()

const IMAGE_TYPES = ['image/png', 'image/jpeg', 'image/gif', 'image/webp']
const IMAGE_MAX_BYTES = 5 * 1024 * 1024
const MD_SPLIT_KEY = 'etude_md_split'

function readMdSplit(): number {
  const raw = Number(window.localStorage.getItem(MD_SPLIT_KEY))
  return Number.isFinite(raw) && raw >= 20 && raw <= 80 ? raw : 50
}

const previewHtml = ref('')
const previewHost = ref<HTMLElement | null>(null)
const cmHost = ref<HTMLElement | null>(null)
const mdSplit = ref<number>(readMdSplit())
const mdResizing = ref(false)

let cmView: EditorView | null = null
let cmUndo: Y.UndoManager | null = null
let previewObserver: (() => void) | null = null
const editableComp = new Compartment()
const readOnlyComp = new Compartment()

function startMdSplit(event: PointerEvent) {
  if (event.button !== 0) return
  const host = (event.currentTarget as HTMLElement).parentElement
  if (!host) return
  event.preventDefault()
  mdResizing.value = true
  const rect = host.getBoundingClientRect()
  const onMove = (e: PointerEvent) => {
    const pct = ((e.clientX - rect.left) / rect.width) * 100
    mdSplit.value = Math.min(80, Math.max(20, Math.round(pct)))
    cmView?.requestMeasure()
  }
  const finish = () => {
    mdResizing.value = false
    window.removeEventListener('pointermove', onMove)
    window.removeEventListener('pointerup', finish)
    window.removeEventListener('pointercancel', finish)
    window.localStorage.setItem(MD_SPLIT_KEY, String(mdSplit.value))
    cmView?.requestMeasure()
  }
  window.addEventListener('pointermove', onMove)
  window.addEventListener('pointerup', finish)
  window.addEventListener('pointercancel', finish)
}

function resetMdSplit() {
  mdSplit.value = 50
  window.localStorage.setItem(MD_SPLIT_KEY, '50')
  cmView?.requestMeasure()
}

function refreshPreview() {
  previewHtml.value = renderMarkdown(props.mdText.toString())
  void nextTick(() => {
    if (previewHost.value) {
      void hydrateFileImages(previewHost.value)
    }
  })
}

function handleMarkdownPaste(event: ClipboardEvent): void {
  if (!props.canEdit || !cmView) return
  const items = event.clipboardData?.items
  if (!items) return
  const files: File[] = []
  for (let i = 0; i < items.length; i++) {
    const item = items[i]
    if (item.kind === 'file' && item.type.startsWith('image/')) {
      const file = item.getAsFile()
      if (file) files.push(file)
    }
  }
  if (files.length === 0) return
  event.preventDefault()
  event.stopImmediatePropagation()
  void (async () => {
    for (const file of files) {
      if (!IMAGE_TYPES.includes(file.type)) {
        emit('error', '只支持 PNG / JPEG / GIF / WebP 图片')
        continue
      }
      if (file.size > IMAGE_MAX_BYTES) {
        emit('error', '图片不能超过 5MB')
        continue
      }
      emit('error', '')
      emit('uploading', true)
      try {
        const uploaded = await uploadDocumentImage(props.tenantId, props.docId, file)
        if (!cmView) return
        const alt = uploaded.name.replace(/[[\]\r\n]/g, ' ').trim() || 'image'
        const md = `![${alt}](${uploaded.url})`
        const sel = cmView.state.selection.main
        cmView.dispatch({
          changes: { from: sel.from, to: sel.to, insert: md },
          selection: { anchor: sel.from + md.length },
        })
        cmView.focus()
      } catch (e) {
        emit('error', e instanceof ApiError ? e.message : '图片上传失败，请稍后重试')
      } finally {
        emit('uploading', false)
      }
    }
  })()
}

function syncEditability() {
  if (!cmView) return
  cmView.dispatch({
    effects: [
      editableComp.reconfigure(EditorView.editable.of(props.canEdit)),
      readOnlyComp.reconfigure(EditorState.readOnly.of(!props.canEdit)),
    ],
  })
}

watch(() => props.canEdit, syncEditability)

onMounted(() => {
  if (!cmHost.value) return
  refreshPreview()
  cmUndo = new Y.UndoManager(props.mdText)
  const state = EditorState.create({
    doc: props.mdText.toString(),
    extensions: [
      basicSetup,
      markdown(),
      EditorView.lineWrapping,
      editableComp.of(EditorView.editable.of(props.canEdit)),
      readOnlyComp.of(EditorState.readOnly.of(!props.canEdit)),
      yCollab(props.mdText, props.provider.awareness, { undoManager: cmUndo }),
    ],
  })
  cmView = new EditorView({ state, parent: cmHost.value })
  cmView.dom.addEventListener('paste', handleMarkdownPaste, true)
  previewObserver = () => refreshPreview()
  props.mdText.observe(previewObserver)
})

onBeforeUnmount(() => {
  if (previewObserver) {
    props.mdText.unobserve(previewObserver)
    previewObserver = null
  }
  if (cmView) {
    cmView.dom.removeEventListener('paste', handleMarkdownPaste, true)
    cmView.destroy()
    cmView = null
  }
  if (cmUndo) {
    cmUndo.destroy()
    cmUndo = null
  }
  previewHtml.value = ''
})
</script>

<template>
  <div
    class="md-editor"
    :class="{ 'md-resizing': mdResizing }"
    :style="{ '--md-split': `${mdSplit}%` }"
  >
    <div class="md-pane">
      <div class="md-pane-head">
        <span>Markdown 源码</span>
        <span class="muted">{{ canEdit ? '可编辑（Y.Text 协同）' : '只读' }}</span>
      </div>
      <div ref="cmHost" class="md-cm-host"></div>
    </div>
    <div
      class="md-splitter"
      :class="{ dragging: mdResizing }"
      role="separator"
      aria-orientation="vertical"
      aria-label="拖动调整 Markdown 源码与预览的宽度"
      title="拖动调整宽度，双击恢复等宽"
      @pointerdown="startMdSplit"
      @dblclick="resetMdSplit"
    ></div>
    <div class="md-pane">
      <div class="md-pane-head">
        <span>预览</span>
        <span class="muted">markdown-it 实时渲染</span>
      </div>
      <div ref="previewHost" class="md-preview" v-html="previewHtml"></div>
    </div>
  </div>
</template>

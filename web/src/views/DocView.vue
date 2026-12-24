<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { EditorContent, useEditor } from '@tiptap/vue-3'
import StarterKit from '@tiptap/starter-kit'
import { Collaboration } from '@tiptap/extension-collaboration'
import { CollaborationCaret } from '@tiptap/extension-collaboration-caret'
import { HocuspocusProvider } from '@hocuspocus/provider'
import * as Y from 'yjs'
import AppHeader from '../components/AppHeader.vue'
import { api, ApiError, session, type DocumentDetail } from '../api'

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

// 协作文档：每个标签页一个 Y.Doc + HocuspocusProvider，鉴权用当前登录令牌
const ydoc = new Y.Doc()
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

watch(
  [editor, canEdit],
  () => {
    if (editor.value) {
      editor.value.setEditable(canEdit.value)
    }
  },
  { immediate: true },
)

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
})

onBeforeUnmount(() => {
  if (pollTimer) window.clearInterval(pollTimer)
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
              <span>{{ canEdit ? '编辑中（可改，正文由文档引擎实时合并）' : '只读（不能修改正文）' }}</span>
            </div>
            <EditorContent :editor="editor" class="doc-editor" />
            <p v-if="canEdit" class="editor-hint">
              现在可以打字了；再开一个标签页用另一账号打开同一份文档，能看到你正在编辑、光标与修改实时出现。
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
                <li>A 点「结束编辑」后 B 领锁继续改；两人的修改都保留，刷新或重连后正文仍在。</li>
              </ol>
            </div>
          </aside>
        </div>
      </template>
    </main>
  </div>
</template>

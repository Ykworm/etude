import { computed, onBeforeUnmount, ref } from 'vue'
import { HocuspocusProvider } from '@hocuspocus/provider'
import * as Y from 'yjs'
import { appendTraceparent } from '../trace'

export type EditMode = 'rich' | 'markdown'
export type OnlineUser = { name: string; color: string }

function hashCode(text: string): number {
  let h = 0
  for (let i = 0; i < text.length; i++) {
    h = (h * 31 + text.charCodeAt(i)) | 0
  }
  return h
}

/** 封装 Yjs + Hocuspocus 协作文档连接与在线协作者感知。 */
export function useCollabDoc(
  docId: string,
  collabUrl: string,
  token: string,
  userId: string,
  userName: string,
) {
  const palette = ['#2f6fb5', '#b26a00', '#2f8f5b', '#8f3f56', '#6b5bd2', '#0e7c86']
  const color = palette[Math.abs(hashCode(userId || 'x')) % palette.length]

  const connection = ref<'connecting' | 'synced' | 'failed'>('connecting')
  const connectionError = ref('')
  const onlineUsers = ref<OnlineUser[]>([])

  const ydoc = new Y.Doc()
  const mdText = ydoc.getText('markdown')
  const meta = ydoc.getMap<EditMode>('meta')

  const provider = new HocuspocusProvider({
    // 保守方案：浏览器只透传 traceparent，doc-service 以它为父上下文串起鉴权与权限回调
    url: appendTraceparent(collabUrl),
    name: docId,
    document: ydoc,
    token,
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

  function refreshOnlineUsers() {
    const seen = new Map<string, OnlineUser>()
    provider.awareness?.getStates().forEach((value) => {
      const u = (value as { user?: { name?: string; color?: string } } | undefined)?.user
      if (!u?.name) return
      const c = typeof u.color === 'string' && u.color ? u.color : '#2f6fb5'
      seen.set(`${u.name}|${c}`, { name: u.name, color: c })
    })
    onlineUsers.value = [...seen.values()]
  }

  provider.awareness?.on('change', refreshOnlineUsers)
  refreshOnlineUsers()

  const connectionText = computed(() => {
    if (connection.value === 'synced') return '已连接'
    if (connection.value === 'failed') return '连接失败'
    return '连接中…'
  })

  onBeforeUnmount(() => {
    provider.awareness?.off('change', refreshOnlineUsers)
    provider.destroy()
    ydoc.destroy()
  })

  return {
    ydoc,
    mdText,
    meta,
    provider,
    userColor: color,
    connection,
    connectionError,
    connectionText,
    onlineUsers,
  }
}

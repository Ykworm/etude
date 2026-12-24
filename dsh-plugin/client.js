/* Client 半：侧边栏 tako-j 图标 + 登录面板（走 Host 半的 RPC：/tako-j-auth）。 */
window.__ModuleLoader__.load({
  id: 'tako-j-plugin',
  factory: (require) => {
    var module = { exports: {} }
    var exports = module.exports

    const React = require('react')
    const h = React.createElement
    const { useCallback, useEffect, useRef, useState } = React
    const PANEL_ID = 'tako-j-login'
    const RPC_CHANNEL = '/tako-j-auth'

    function TakoIcon({ size }) {
      return h(
        'svg',
        {
          width: size,
          height: size,
          viewBox: '0 0 24 24',
          fill: 'none',
          stroke: 'currentColor',
          strokeWidth: 1.8,
          strokeLinecap: 'round',
          strokeLinejoin: 'round',
          'aria-hidden': true,
        },
        h('circle', { cx: 12, cy: 12, r: 8 }),
        h('path', { d: 'M8 12h8M12 8v8' }),
      )
    }

    function formatTime(ms) {
      if (typeof ms !== 'number' || !ms) return ''
      try {
        return new Date(ms).toLocaleString()
      } catch {
        return ''
      }
    }

    function buttonStyle(disabled) {
      return {
        padding: '8px 16px',
        fontSize: '14px',
        borderRadius: '8px',
        border: '1px solid currentColor',
        background: 'transparent',
        color: 'inherit',
        cursor: disabled ? 'default' : 'pointer',
        opacity: disabled ? 0.5 : 1,
      }
    }

    function apply(ctx) {
      const connection = ctx.get ? ctx.get('connection') : ctx.connection

      async function rpc(method, payload) {
        const controller = new AbortController()
        try {
          const result = await connection.rpc.call(
            RPC_CHANNEL,
            method,
            payload || {},
            controller.signal,
          )
          if (!result || !result.ok) {
            throw new Error(result && result.error ? result.error.message : 'tako-j 插件调用失败')
          }
          return result.value
        } finally {
          controller.abort()
        }
      }

      function TakoPanel() {
        const [state, setState] = useState({
          loading: true,
          busy: false,
          status: null,
          error: '',
          selectedModel: '',
        })
        const mounted = useRef(true)

        useEffect(() => {
          mounted.current = true
          return () => {
            mounted.current = false
          }
        }, [])

        const applyResult = useCallback((next, extra) => {
          if (!mounted.current) return
          setState((prev) => ({
            loading: false,
            busy: false,
            status: next !== undefined ? next : prev.status,
            error: '',
            selectedModel: prev.selectedModel,
            ...(extra || {}),
          }))
        }, [])

        const applyError = useCallback((error) => {
          if (!mounted.current) return
          setState((prev) => ({
            ...prev,
            loading: false,
            busy: false,
            error: error instanceof Error ? error.message : '操作失败',
          }))
        }, [])

        const loadStatus = useCallback(async () => {
          setState((prev) => ({ ...prev, loading: true, error: '' }))
          try {
            const next = await rpc('status')
            applyResult(next)
          } catch (error) {
            applyError(error)
          }
        }, [applyResult, applyError])

        useEffect(() => {
          loadStatus()
        }, [loadStatus])

        const onLogin = useCallback(async () => {
          setState((prev) => ({ ...prev, busy: true, error: '' }))
          try {
            const next = await rpc('login')
            applyResult(next)
          } catch (error) {
            applyError(error)
          }
        }, [applyResult, applyError])

        const onLogout = useCallback(async () => {
          setState((prev) => ({ ...prev, busy: true, error: '' }))
          try {
            const next = await rpc('logout')
            applyResult(next)
          } catch (error) {
            applyError(error)
          }
        }, [applyResult, applyError])

        const onRefresh = useCallback(async () => {
          setState((prev) => ({ ...prev, busy: true, error: '' }))
          try {
            const next = await rpc('refresh')
            applyResult(next)
          } catch (error) {
            applyError(error)
          }
        }, [applyResult, applyError])

        const onBootstrap = useCallback(async () => {
          setState((prev) => ({ ...prev, busy: true, error: '' }))
          try {
            await rpc('bootstrap')
            const next = await rpc('status')
            applyResult(next)
          } catch (error) {
            applyError(error)
          }
        }, [applyResult, applyError])

        const onSetDefault = useCallback(async () => {
          setState((prev) => ({ ...prev, busy: true, error: '' }))
          try {
            const next = await rpc('setDefaultModel', { model: state.selectedModel })
            applyResult(next)
          } catch (error) {
            applyError(error)
          }
        }, [applyResult, applyError, state.selectedModel])

        const status = state.status
        const loggedIn = !!(status && status.loggedIn)
        const user = status && status.user ? status.user : null
        const workspace = status && status.workspace ? status.workspace : null
        const models = workspace && Array.isArray(workspace.models) ? workspace.models : []
        const selectedModel =
          state.selectedModel ||
          (workspace && workspace.defaultModel && workspace.defaultModel.provider === 'tako-j'
            ? workspace.defaultModel.model
            : models[0] && models[0].id) ||
          ''

        return h(
          'div',
          { style: { padding: '32px', fontFamily: 'inherit', maxWidth: '560px' } },
          h('h2', { style: { margin: '0 0 8px', fontSize: '20px' } }, 'tako-j 账号'),
          h(
            'p',
            { style: { margin: '0 0 20px', fontSize: '13px', opacity: 0.7 } },
            '在 DSH 里登录企业 tako-j，令牌保存在系统钥匙串里。',
          ),
          state.loading
            ? h('p', { style: { margin: 0, fontSize: '14px' } }, '读取登录状态…')
            : loggedIn
              ? h(
                  'div',
                  {
                    style: {
                      border: '1px solid rgba(128,128,128,0.35)',
                      borderRadius: '10px',
                      padding: '16px',
                      marginBottom: '16px',
                    },
                  },
                  h(
                    'div',
                    { style: { fontSize: '15px', fontWeight: 500, marginBottom: '8px' } },
                    user && user.name ? user.name : '已登录',
                  ),
                  user
                    ? h(
                        'div',
                        { style: { fontSize: '13px', opacity: 0.75, marginBottom: '6px' } },
                        `成员 ${user.id || ''}${user.enterpriseId ? ' · 企业 ' + user.enterpriseId : ''}`,
                      )
                    : null,
                  status.expiresAt
                    ? h(
                        'div',
                        { style: { fontSize: '13px', opacity: 0.75 } },
                        `访问令牌有效期至 ${formatTime(status.expiresAt)}${status.expired ? '（已过期，可刷新）' : ''}`,
                      )
                    : null,
                  workspace
                    ? h(
                        'div',
                        { style: { fontSize: '13px', opacity: 0.75, marginTop: '8px' } },
                        `网关 ${workspace.gatewayUrl || '—'} · 模型 ${models.length} 个${
                          workspace.virtualKey && workspace.virtualKey.name
                            ? ' · 虚拟 Key ' + workspace.virtualKey.name
                            : ''
                        }`,
                      )
                    : null,
                  status.workspaceError
                    ? h(
                        'div',
                        { style: { fontSize: '13px', color: '#dc2626', marginTop: '8px' } },
                        status.workspaceError,
                      )
                    : null,
                )
              : h(
                  'p',
                  { style: { margin: '0 0 16px', fontSize: '14px' } },
                  '尚未登录。点下面按钮会打开浏览器，登录 tako-j 并确认授权后自动回到这里。',
                ),
          h(
            'div',
            { style: { display: 'flex', gap: '10px', flexWrap: 'wrap' } },
            loggedIn
              ? h(
                  'button',
                  {
                    type: 'button',
                    onClick: onLogout,
                    disabled: state.busy,
                    style: buttonStyle(state.busy),
                  },
                  state.busy ? '处理中…' : '退出登录',
                )
              : h(
                  'button',
                  {
                    type: 'button',
                    onClick: onLogin,
                    disabled: state.busy,
                    style: buttonStyle(state.busy),
                  },
                  state.busy ? '等待浏览器授权…' : '登录 tako-j',
                ),
            loggedIn
              ? h(
                  'button',
                  {
                    type: 'button',
                    onClick: onRefresh,
                    disabled: state.busy,
                    style: buttonStyle(state.busy),
                  },
                  '刷新令牌',
                )
              : null,
            loggedIn
              ? h(
                  'button',
                  {
                    type: 'button',
                    onClick: onBootstrap,
                    disabled: state.busy,
                    style: buttonStyle(state.busy),
                  },
                  '同步配置',
                )
              : null,
            h(
              'button',
              {
                type: 'button',
                onClick: loadStatus,
                disabled: state.busy || state.loading,
                style: buttonStyle(state.busy || state.loading),
              },
              '刷新状态',
            ),
          ),
          loggedIn && models.length > 0
            ? h(
                'div',
                { style: { marginTop: '16px', display: 'flex', gap: '10px', flexWrap: 'wrap', alignItems: 'center' } },
                h(
                  'select',
                  {
                    value: selectedModel,
                    disabled: state.busy,
                    onChange: (event) =>
                      setState((prev) => ({ ...prev, selectedModel: event.target.value })),
                    style: { padding: '8px 10px', fontSize: '14px', borderRadius: '8px' },
                  },
                  models.map((model) =>
                    h('option', { key: model.id, value: model.id }, model.name || model.id),
                  ),
                ),
                h(
                  'button',
                  {
                    type: 'button',
                    onClick: onSetDefault,
                    disabled: state.busy || !selectedModel,
                    style: buttonStyle(state.busy || !selectedModel),
                  },
                  '用 tako-j 模型作为默认',
                ),
                workspace && workspace.defaultModel
                  ? h(
                      'span',
                      { style: { fontSize: '12px', opacity: 0.65 } },
                      `当前默认 ${workspace.defaultModel.provider}/${workspace.defaultModel.model}`,
                    )
                  : null,
              )
            : null,
          state.error
            ? h(
                'p',
                { style: { marginTop: '14px', fontSize: '13px', color: '#dc2626' } },
                state.error,
              )
            : null,
          status && status.deviceId
            ? h(
                'p',
                { style: { marginTop: '18px', fontSize: '12px', opacity: 0.55, wordBreak: 'break-all' } },
                `设备 ID：${status.deviceId} · 服务：${status.serverUrl || ''}`,
              )
            : null,
        )
      }

      ctx.slots.inject('main', () =>
        ctx.slots.register({ name: 'main', key: PANEL_ID, inject: () => ({}) }, TakoPanel),
      )
      ctx.slots.inject('sidebar.panellist', () =>
        ctx.slots.register(
          { name: 'sidebar.panellist', id: PANEL_ID, order: 50, label: 'tako-j' },
          TakoIcon,
        ),
      )
    }

    exports.apply = apply
    exports.inject = ['slots', 'connection']
    return module.exports
  },
})

/* Client 半：侧边栏加一个图标 + 主面板，面板里一个按钮，点了弹 alert。
 * 校验前先用最小依赖：不引 React JSX 编译器，直接 React.createElement。 */
window.__ModuleLoader__.load({
  id: 'tako-j-plugin',
  factory: (require) => {
    var module = { exports: {} }
    var exports = module.exports

    const React = require('react')
    const h = React.createElement
    const PANEL_ID = 'tako-j-login'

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

    function TakoPanel() {
      return h(
        'div',
        { style: { padding: '32px', fontFamily: 'inherit' } },
        h('h2', { style: { margin: '0 0 16px', fontSize: '20px' } }, 'tako-j 测试插件'),
        h(
          'button',
          {
            type: 'button',
            onClick: () => window.alert('你好，tako-j 插件生效了！'),
            style: {
              padding: '8px 16px',
              fontSize: '14px',
              borderRadius: '8px',
              border: '1px solid currentColor',
              background: 'transparent',
              color: 'inherit',
              cursor: 'pointer',
            },
          },
          '点我',
        ),
      )
    }

    function apply(ctx) {
      ctx.slots.inject('main', () =>
        ctx.slots.register({ name: 'main', key: PANEL_ID, inject: () => ({}) }, TakoPanel),
      )
      ctx.slots.inject('sidebar.panellist', () =>
        ctx.slots.register({ name: 'sidebar.panellist', id: PANEL_ID, order: 50, label: 'tako-j' }, TakoIcon),
      )
    }

    exports.apply = apply
    exports.inject = ['slots']
    return module.exports
  },
})

<script setup lang="ts">
import { computed } from 'vue'
import {
  fmtNumber,
  fmtTokens,
  roleBadgeClass,
  roleLabel,
  sourceLabel,
  statusBadgeClass,
  type Member,
  type MemberProject,
} from '../console'

const props = defineProps<{
  member: Member
  projects: MemberProject[]
  projectsTotal: number
  busy?: boolean
}>()

const emit = defineEmits<{
  (e: 'deactivate'): void
  (e: 'activate'): void
  (e: 'rotate'): void
  (e: 'move'): void
}>()

const vk = computed(() => props.member.virtualKey ?? null)
const usage = computed(() => props.member.usage ?? null)

const maxCalls = computed(() => {
  const series = usage.value?.series ?? []
  return Math.max(1, ...series.map((s) => s.calls))
})

const hasActions = computed(() => {
  if (props.member.role !== 'owner') return true
  return !!vk.value && vk.value.status !== '已停用'
})

function projectRoleClass(role: string): string {
  if (role === '负责人') return 'badge badge-primary'
  if (role === '成员') return 'badge badge-info'
  return 'badge badge-muted'
}
</script>

<template>
  <div>
    <div class="detail-head">
      <div class="avatar avatar-lg" :class="{ gray: member.status !== '正常' }">
        {{ member.name.charAt(0) }}
      </div>
      <div class="detail-head-main">
        <div class="detail-name">
          {{ member.name }}
          <span :class="roleBadgeClass(member.role)">{{ roleLabel(member.role) }}</span>
        </div>
        <div class="small muted">{{ member.email || '—' }}</div>
      </div>
      <span :class="statusBadgeClass(member.status)">{{ member.status }}</span>
    </div>

    <div class="section-title">基本信息</div>
    <div class="detail-box">
      <div class="desc-list">
        <div class="desc-label">成员编号</div>
        <div class="desc-value mono">{{ member.id }}</div>
        <div class="desc-label">账号</div>
        <div class="desc-value mono">{{ member.account }}</div>
        <div class="desc-label">部门</div>
        <div class="desc-value">{{ member.deptName || '未分配部门' }}</div>
        <div class="desc-label">企业角色</div>
        <div class="desc-value">
          <span :class="roleBadgeClass(member.role)">{{ roleLabel(member.role) }}</span>
        </div>
        <div class="desc-label">邮箱</div>
        <div class="desc-value">{{ member.email || '—' }}</div>
        <div class="desc-label">手机</div>
        <div class="desc-value">{{ member.phone || '—' }}</div>
        <div class="desc-label">来源</div>
        <div class="desc-value">{{ sourceLabel(member.source) }}</div>
        <div class="desc-label">加入时间</div>
        <div class="desc-value">{{ member.createdAt || '—' }}</div>
        <div class="desc-label">最近登录</div>
        <div class="desc-value">{{ member.lastLoginAt || '从未登录' }}</div>
      </div>
    </div>

    <div class="section-title">虚拟 Key（模型网关）</div>
    <div class="detail-box">
      <div class="vkey-line">
        <span :class="statusBadgeClass(vk?.status || '已停用')">{{ vk?.status || '已停用' }}</span>
        <span class="mono faint">{{ vk?.name || '—' }}</span>
      </div>
      <div class="small faint">
        创建于 {{ vk?.createdAt || '—' }} · 最近轮换 {{ vk?.rotatedAt || '未轮换' }} · 过期
        {{ vk?.expiresAt || '—' }}
      </div>
      <div v-if="member.status === '正常' && vk && vk.status === '已停用'" class="md-tip">
        成员账号正常，但虚拟 Key 已在模型网关侧停用（通常因长期未登录被回收），客户端暂时无法调用模型。
      </div>
      <div v-else-if="member.status === '停用中'" class="md-tip">
        成员处于「停用中」，虚拟 Key 同步停用。确认后点「完成停用」删除虚拟 Key，状态变为「已停用」。
      </div>
      <div v-else-if="member.status === '已停用'" class="md-tip">
        成员已停用，虚拟 Key 已删除。重新启用时会重新开通虚拟 Key。
      </div>
    </div>

    <div class="section-title">
      近 30 天用量
      <span v-if="usage" class="section-title-sub">{{ usage.from }} 至 {{ usage.to }}</span>
    </div>
    <div class="detail-box">
      <template v-if="usage">
        <div class="detail-stats">
          <div>
            <div class="detail-stat-num">{{ fmtNumber(usage.calls) }}<span class="unit">次</span></div>
            <div class="detail-stat-cap">模型调用</div>
          </div>
          <div>
            <div class="detail-stat-num">{{ fmtTokens(usage.tokens) }}<span class="unit">令牌</span></div>
            <div class="detail-stat-cap">总用量</div>
          </div>
          <div>
            <div class="detail-stat-num">
              {{ fmtNumber(usage.dailyAvgCalls) }}<span class="unit">次</span>
            </div>
            <div class="detail-stat-cap">日均调用</div>
          </div>
        </div>
        <template v-if="usage.calls > 0">
          <div class="usage-bars" role="img" aria-label="近 30 天每日调用趋势">
            <div
              v-for="s in usage.series"
              :key="s.date"
              class="usage-bar"
              :title="`${s.date}：${fmtNumber(s.calls)} 次 / ${fmtTokens(s.tokens)} 令牌`"
            >
              <div
                class="usage-bar-fill"
                :class="{ zero: s.calls === 0 }"
                :style="{
                  height: s.calls === 0 ? '3px' : `${Math.max(6, Math.round((s.calls / maxCalls) * 100))}%`,
                }"
              ></div>
            </div>
          </div>
          <div v-if="usage.byModel.length" class="model-list">
            <div class="model-list-title">分模型用量</div>
            <div v-for="item in usage.byModel" :key="item.modelId" class="model-row">
              <span>{{ item.modelName || item.modelId }}</span>
              <span class="faint">{{ fmtNumber(item.calls) }} 次</span>
              <span class="mono">{{ fmtTokens(item.tokens) }}</span>
            </div>
          </div>
        </template>
        <div v-else class="md-tip">
          近 30 天没有模型调用。{{
            member.status !== '正常'
              ? '成员处于停用状态，不产生用量。'
              : vk && vk.status !== '已开通'
                ? '虚拟 Key 未开通，不产生用量。'
                : ''
          }}
        </div>
      </template>
      <div v-else class="small faint">暂无用量数据</div>
    </div>

    <div class="section-title">所属项目（{{ projectsTotal }}）</div>
    <div class="detail-box projects-box">
      <div v-if="!projects.length" class="small faint">没有参加任何项目</div>
      <div v-for="p in projects" :key="p.id" class="project-row">
        <span class="project-mark">▸</span>
        <span>{{ p.name }}</span>
        <span class="small faint">{{ p.deptName || '—' }}</span>
        <span class="project-role" :class="projectRoleClass(p.role)">{{ p.role }}</span>
      </div>
    </div>

    <div class="detail-actions">
      <template v-if="hasActions">
        <button
          v-if="member.status === '正常' && member.role !== 'owner'"
          class="btn btn-danger-plain"
          type="button"
          :disabled="busy"
          @click="emit('deactivate')"
        >
          停用
        </button>
        <button
          v-if="member.status === '停用中'"
          class="btn btn-danger-plain"
          type="button"
          :disabled="busy"
          @click="emit('deactivate')"
        >
          完成停用
        </button>
        <button
          v-if="member.status !== '正常'"
          class="btn btn-primary"
          type="button"
          :disabled="busy"
          @click="emit('activate')"
        >
          启用
        </button>
        <button
          v-if="vk && vk.status !== '已停用'"
          class="btn"
          type="button"
          :disabled="busy"
          @click="emit('rotate')"
        >
          轮换 Key
        </button>
        <button
          v-if="member.role !== 'owner'"
          class="btn"
          type="button"
          :disabled="busy"
          @click="emit('move')"
        >
          调整部门
        </button>
      </template>
      <span v-else class="small faint">主管理员没有可执行的停用 / 调岗操作</span>
      <slot name="extra" />
    </div>
  </div>
</template>

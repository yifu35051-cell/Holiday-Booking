export const money = (value: string | number) =>
  new Intl.NumberFormat('zh-CN', { style: 'currency', currency: 'CNY' }).format(Number(value))
export const time = (value?: string | null) =>
  value
    ? new Date(value).toLocaleString('zh-CN', { hour12: false, timeZone: 'Asia/Shanghai' })
    : '—'
export const day = (offset = 1) => {
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Shanghai',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).formatToParts(new Date())
  const part = (type: string) => parts.find((p) => p.type === type)!.value
  const calendar = new Date(`${part('year')}-${part('month')}-${part('day')}T00:00:00Z`)
  calendar.setUTCDate(calendar.getUTCDate() + offset)
  return calendar.toISOString().slice(0, 10)
}
const labels: Record<string, string> = {
  CONFIRMATION: '预订确认',
  REMINDER_D1: '入住前 1 天提醒',
  REMINDER_D3: '入住前 3 天提醒',
  PENDING_PAYMENT: '待付款',
  CONFIRMED: '已确认',
  CANCELLED: '已取消',
  EXPIRED: '已过期',
  PENDING: '处理中',
  SUCCEEDED: '已成功',
  READY: '待投递',
  SENT: '邮件服务已接受',
  INTERNAL: '站内已送达',
  SIMULATED: '模拟完成',
  RETRY: '等待重试',
  SENDING: '投递中',
  FAILED: '失败',
  UNKNOWN: '结果待核实',
  SKIPPED: '已跳过',
  APPLIED: '已生效',
  QUOTED: '待确认',
  AWAITING_PAYMENT: '等待补款',
  CUSTOMER: '顾客',
  STAFF: '员工',
  ADMIN: '管理员',
  ACTIVE: '有效',
  CLOSED: '已关闭',
  CREATED: '已创建',
  PROCESSING: '处理中',
}
export const label = (value: string) => labels[value] ?? value
export function discount(ratio: string) {
  const rate = Number(ratio)
  if (!Number.isFinite(rate)) return ratio
  return rate === 1 ? '标准房价' : (rate * 10).toFixed(2).replace(/\.?0+$/, '') + ' 折'
}

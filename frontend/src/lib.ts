import { STATUS_LABEL, PRIORITY_LABEL, type Task, type Activity } from './api'

export const PRIORITIES = ['LOW', 'MEDIUM', 'HIGH', 'URGENT']
const PRI_RANK: Record<string, number> = { URGENT: 0, HIGH: 1, MEDIUM: 2, LOW: 3 }

export function todayStr(d = new Date()): string {
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`
}
export function addDays(dateStr: string, days: number): string {
  const d = new Date(dateStr + 'T00:00:00')
  d.setDate(d.getDate() + days)
  return todayStr(d)
}
export const isOverdue = (t: Task, today: string) =>
  t.status !== 'DONE' && !!t.dueDate && t.dueDate < today
export const completionRate = (tasks: Task[]) =>
  tasks.length === 0 ? 0 : Math.round((tasks.filter(t => t.status === 'DONE').length / tasks.length) * 100)

export type SortKey = 'default' | 'due' | 'priority' | 'title'
export interface Filters {
  q: string; priority: string; assignee: string; onlyMine: boolean
  projectId: number | null; sort: SortKey
}
export const EMPTY_FILTERS: Filters =
  { q: '', priority: '', assignee: '', onlyMine: false, projectId: null, sort: 'default' }

export function filterTasks(tasks: Task[], f: Filters, userId: number): Task[] {
  const q = f.q.trim().toLowerCase()
  const out = tasks.filter(t =>
    (f.projectId == null || t.projectId === f.projectId) &&
    (!f.priority || t.priority === f.priority) &&
    (!f.assignee || (f.assignee === 'none' ? t.assigneeId == null : t.assigneeId === Number(f.assignee))) &&
    (!f.onlyMine || t.assigneeId === userId) &&
    (!q || t.title.toLowerCase().includes(q) || (t.labels ?? '').toLowerCase().includes(q) ||
      (t.description ?? '').toLowerCase().includes(q)))
  return sortTasks(out, f.sort)
}
export function sortTasks(tasks: Task[], sort: SortKey): Task[] {
  const arr = [...tasks]
  if (sort === 'due') arr.sort((a, b) =>
    (a.dueDate ?? '9999-12-31').localeCompare(b.dueDate ?? '9999-12-31') || a.id - b.id)
  else if (sort === 'priority') arr.sort((a, b) =>
    (PRI_RANK[a.priority] ?? 9) - (PRI_RANK[b.priority] ?? 9) ||
    (a.dueDate ?? '9999-12-31').localeCompare(b.dueDate ?? '9999-12-31'))
  else if (sort === 'title') arr.sort((a, b) => a.title.localeCompare(b.title, 'zh-Hant'))
  return arr
}

export interface MineGroups { overdue: Task[]; today: Task[]; upcoming: Task[]; later: Task[]; done: Task[] }
export function groupMine(tasks: Task[], userId: number, today: string): MineGroups {
  const mine = tasks.filter(t => t.assigneeId === userId)
  const open = mine.filter(t => t.status !== 'DONE')
  const week = addDays(today, 7)
  const byDue = (a: Task, b: Task) => (a.dueDate ?? '9999').localeCompare(b.dueDate ?? '9999')
  return {
    overdue: open.filter(t => t.dueDate && t.dueDate < today).sort(byDue),
    today: open.filter(t => t.dueDate === today),
    upcoming: open.filter(t => t.dueDate && t.dueDate > today && t.dueDate <= week).sort(byDue),
    later: open.filter(t => !t.dueDate || t.dueDate > week).sort(byDue),
    done: mine.filter(t => t.status === 'DONE'),
  }
}

export interface Notice { key: string; kind: 'overdue' | 'dueSoon' | 'activity'; text: string; taskId?: number }
/** 站內提醒：由逾期／即將到期任務與最近活動衍生，不是即時推播。 */
export function deriveNotices(tasks: Task[], activity: Activity[], today: string): Notice[] {
  const soon = addDays(today, 3)
  const out: Notice[] = []
  for (const t of sortTasks(tasks.filter(t => isOverdue(t, today)), 'due'))
    out.push({ key: `overdue:${t.id}:${t.dueDate}`, kind: 'overdue', taskId: t.id,
      text: `「${t.title}」已逾期（截止 ${t.dueDate}）` })
  for (const t of sortTasks(tasks.filter(t =>
    t.status !== 'DONE' && t.dueDate && t.dueDate >= today && t.dueDate <= soon), 'due'))
    out.push({ key: `dueSoon:${t.id}:${t.dueDate}`, kind: 'dueSoon', taskId: t.id,
      text: `「${t.title}」${t.dueDate === today ? '今天到期' : `將於 ${t.dueDate} 到期`}` })
  for (const a of activity.slice(0, 5))
    out.push({ key: `activity:${a.id}`, kind: 'activity', text: `${a.actorName}：${a.detail}` })
  return out
}

export interface CalCell { date: string; day: number; inMonth: boolean }
/** 月檢視格子（週一為第一天），補齊前後月日期。 */
export function calendarCells(year: number, month: number): CalCell[] {
  const first = new Date(year, month, 1)
  const lead = (first.getDay() + 6) % 7
  const start = new Date(year, month, 1 - lead)
  const daysInMonth = new Date(year, month + 1, 0).getDate()
  const total = Math.ceil((lead + daysInMonth) / 7) * 7
  return Array.from({ length: total }, (_, i) => {
    const d = new Date(start.getFullYear(), start.getMonth(), start.getDate() + i)
    return { date: todayStr(d), day: d.getDate(), inMonth: d.getMonth() === month }
  })
}

const csvCell = (v: string) => `"${v.replace(/"/g, '""')}"`
export function buildCsv(tasks: Task[], projectName: (id: number) => string): string {
  const head = ['標題', '專案', '狀態', '優先級', '負責人', '截止日', '標籤', '子任務進度']
  const rows = tasks.map(t => [t.title, projectName(t.projectId), STATUS_LABEL[t.status],
    PRIORITY_LABEL[t.priority] ?? t.priority, t.assigneeName ?? '', t.dueDate ?? '', t.labels ?? '',
    t.subtaskTotal ? `${t.subtaskDone}/${t.subtaskTotal}` : ''].map(csvCell).join(','))
  return '﻿' + [head.map(csvCell).join(','), ...rows].join('\r\n')
}

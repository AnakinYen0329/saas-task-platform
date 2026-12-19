import '@testing-library/jest-dom/vitest'
import { render, screen } from '@testing-library/react'
import { describe, it, expect } from 'vitest'
import App from './App'
import { STATUS_LABEL, ROLE_LABEL, type Task } from './api'
import { EMPTY_FILTERS, filterTasks, groupMine, deriveNotices, calendarCells,
  buildCsv, completionRate } from './lib'

const mk = (p: Partial<Task>): Task => ({ id: 1, projectId: 1, title: '任務', description: null,
  status: 'TODO', priority: 'MEDIUM', assigneeId: null, assigneeName: null, dueDate: null,
  labels: null, subtaskTotal: 0, subtaskDone: 0, ...p })
const TODAY = '2026-12-19'

describe('App', () => {
  it('shows login when no session', () => { localStorage.clear(); render(<App />)
    expect(screen.getByText('團隊任務')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '登入' })).toBeInTheDocument() })
  it('labels statuses and roles in Chinese', () => {
    expect(STATUS_LABEL.TODO).toBe('待辦'); expect(ROLE_LABEL.VIEWER).toBe('唯讀') })
})

describe('board filters', () => {
  const tasks = [mk({ id: 1, title: '寫文件', priority: 'HIGH', assigneeId: 7, labels: 'docs' }),
    mk({ id: 2, title: '修 bug', priority: 'URGENT', assigneeId: null, dueDate: '2026-12-20' }),
    mk({ id: 3, title: '開會', priority: 'LOW', assigneeId: 8, dueDate: '2026-12-18' })]
  it('filters by search, priority, assignee and only-mine', () => {
    expect(filterTasks(tasks, { ...EMPTY_FILTERS, q: 'docs' }, 7).map(t => t.id)).toEqual([1])
    expect(filterTasks(tasks, { ...EMPTY_FILTERS, priority: 'URGENT' }, 7).map(t => t.id)).toEqual([2])
    expect(filterTasks(tasks, { ...EMPTY_FILTERS, assignee: 'none' }, 7).map(t => t.id)).toEqual([2])
    expect(filterTasks(tasks, { ...EMPTY_FILTERS, onlyMine: true }, 7).map(t => t.id)).toEqual([1])
  })
  it('sorts by due date and priority', () => {
    expect(filterTasks(tasks, { ...EMPTY_FILTERS, sort: 'due' }, 7).map(t => t.id)).toEqual([3, 2, 1])
    expect(filterTasks(tasks, { ...EMPTY_FILTERS, sort: 'priority' }, 7).map(t => t.id)).toEqual([2, 1, 3])
  })
})

describe('my tasks & notices', () => {
  const tasks = [mk({ id: 1, assigneeId: 7, dueDate: '2026-12-18' }),
    mk({ id: 2, assigneeId: 7, dueDate: TODAY }),
    mk({ id: 3, assigneeId: 7, dueDate: '2026-12-25' }),
    mk({ id: 4, assigneeId: 7, status: 'DONE', dueDate: '2026-12-01' }),
    mk({ id: 5, assigneeId: 8, dueDate: '2026-12-18' })]
  it('groups overdue / today / upcoming / done', () => {
    const g = groupMine(tasks, 7, TODAY)
    expect(g.overdue.map(t => t.id)).toEqual([1])
    expect(g.today.map(t => t.id)).toEqual([2])
    expect(g.upcoming.map(t => t.id)).toEqual([3])
    expect(g.done.map(t => t.id)).toEqual([4])
  })
  it('derives notices from overdue, due-soon and activity', () => {
    const n = deriveNotices(tasks,
      [{ id: 9, action: 'X', detail: '建立任務', actorName: '小明', createdAt: TODAY }], TODAY)
    expect(n.filter(x => x.kind === 'overdue')).toHaveLength(2)
    expect(n.some(x => x.kind === 'dueSoon' && x.taskId === 2)).toBe(true)
    expect(n.some(x => x.kind === 'activity')).toBe(true)
  })
  it('completion rate', () => { expect(completionRate(tasks)).toBe(20) })
})

describe('calendar & csv', () => {
  it('builds a Monday-first month grid', () => {
    const cells = calendarCells(2026, 11) // 2026-12, 12/1 is Tuesday
    expect(cells.length % 7).toBe(0)
    expect(cells[0].date).toBe('2026-11-30')
    expect(cells.filter(c => c.inMonth)).toHaveLength(31)
  })
  it('exports csv with quoting and subtask progress', () => {
    const csv = buildCsv([mk({ title: 'a,"b"', subtaskTotal: 3, subtaskDone: 1 })], () => '專案甲')
    expect(csv).toContain('"a,""b"""')
    expect(csv).toContain('專案甲'); expect(csv).toContain('1/3')
  })
})

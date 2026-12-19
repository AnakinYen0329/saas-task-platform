import { useCallback, useEffect, useMemo, useRef, useState, type RefObject } from 'react'
import { api, post, patch, del, setTokens, clearTokens, hasSession,
  STATUS_LABEL, ROLE_LABEL, PRIORITY_LABEL, type User, type Workspace, type Project, type Task,
  type Member, type Comment, type Activity, type Subtask, type Status, type Role } from './api'
import { PRIORITIES, EMPTY_FILTERS, todayStr, addDays, isOverdue, completionRate,
  filterTasks, groupMine, deriveNotices, calendarCells, buildCsv,
  type Filters, type SortKey } from './lib'

const STATUSES: Status[] = ['TODO', 'IN_PROGRESS', 'REVIEW', 'DONE']
type View = 'dashboard' | 'board' | 'mine' | 'calendar' | 'projects' | 'members' | 'activity'
const VIEWS: [View, string][] = [['dashboard', '儀表板'], ['board', '看板'], ['mine', '我的任務'],
  ['calendar', '行事曆'], ['projects', '專案'], ['members', '成員'], ['activity', '活動']]

export default function App() {
  const [user, setUser] = useState<User | null>(null)
  const [workspaces, setWorkspaces] = useState<Workspace[]>([])
  const [ws, setWs] = useState<Workspace | null>(null)
  const [projects, setProjects] = useState<Project[]>([])
  const [tasks, setTasks] = useState<Task[]>([])
  const [members, setMembers] = useState<Member[]>([])
  const [activity, setActivity] = useState<Activity[]>([])
  const [selectedId, setSelectedId] = useState<number | null>(null)
  const [view, setView] = useState<View>('dashboard')
  const [filters, setFilters] = useState<Filters>(EMPTY_FILTERS)
  const [showNotices, setShowNotices] = useState(false)
  const [dismissed, setDismissed] = useState<string[]>([])
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const searchRef = useRef<HTMLInputElement>(null)
  const newTaskRef = useRef<HTMLInputElement>(null)
  const readOnly = ws?.role === 'VIEWER'
  const isAdmin = ws?.role === 'OWNER' || ws?.role === 'ADMIN'
  const today = todayStr()
  const selected = tasks.find(t => t.id === selectedId) ?? null
  const projectName = useCallback(
    (id: number) => projects.find(p => p.id === id)?.name ?? '', [projects])

  const loadWorkspaces = useCallback(async () => {
    const list = await api<Workspace[]>('/api/workspaces'); setWorkspaces(list)
    setWs(prev => list.find(w => w.id === prev?.id) ?? list[0] ?? null)
  }, [])
  const loadAll = useCallback(async () => {
    if (!ws) return
    const [p, t, m, a] = await Promise.all([
      api<Project[]>(`/api/workspaces/${ws.id}/projects`),
      api<Task[]>(`/api/workspaces/${ws.id}/tasks`),
      api<Member[]>(`/api/workspaces/${ws.id}/members`),
      api<Activity[]>(`/api/workspaces/${ws.id}/activity`),
    ])
    setProjects(p); setTasks(t); setMembers(m); setActivity(a)
  }, [ws])

  useEffect(() => { if (hasSession()) api<User>('/api/me').then(u => { setUser(u); loadWorkspaces() }).catch(() => clearTokens()) }, [loadWorkspaces])
  useEffect(() => { loadAll().catch(e => setError(e.message)) }, [loadAll])
  useEffect(() => {
    if (!ws) return
    try { setDismissed(JSON.parse(localStorage.getItem(`notifDismissed:${ws.id}`) ?? '[]')) }
    catch { setDismissed([]) }
  }, [ws])
  useEffect(() => {
    function onKey(e: KeyboardEvent) {
      if (e.metaKey || e.ctrlKey || e.altKey) return
      const el = e.target as HTMLElement
      if (e.key === 'Escape') { setSelectedId(null); setShowNotices(false); return }
      if (['INPUT', 'TEXTAREA', 'SELECT'].includes(el.tagName) || el.isContentEditable) return
      if (e.key === '/') { e.preventDefault(); setView('board'); setTimeout(() => searchRef.current?.focus(), 0) }
      if ((e.key === 'n' || e.key === 'N') && !readOnly) {
        e.preventDefault(); setView('board'); setTimeout(() => newTaskRef.current?.focus(), 0)
      }
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [readOnly])

  async function guard(fn: () => Promise<void>) { setError(''); try { await fn() } catch (e) { setError((e as Error).message) } }
  const setF = (p: Partial<Filters>) => setFilters(f => ({ ...f, ...p }))
  const filtered = useMemo(
    () => (user ? filterTasks(tasks, filters, user.id) : []), [tasks, filters, user])
  const notices = useMemo(
    () => deriveNotices(tasks, activity, today).filter(n => !dismissed.includes(n.key)),
    [tasks, activity, today, dismissed])

  if (!user) return <Auth onDone={u => { setUser(u); loadWorkspaces() }} />

  function exportCsv() {
    const blob = new Blob([buildCsv(filtered, projectName)], { type: 'text/csv;charset=utf-8' })
    const a = document.createElement('a')
    a.href = URL.createObjectURL(blob); a.download = 'tasks.csv'; a.click()
    URL.revokeObjectURL(a.href)
  }
  async function copyTask(t: Task) {
    if (!ws) return
    const created = await post<Task>(`/api/workspaces/${ws.id}/tasks`, {
      projectId: t.projectId, title: `${t.title}（複本）`.slice(0, 200), description: t.description,
      priority: t.priority, assigneeId: t.assigneeId, dueDate: t.dueDate, labels: t.labels })
    const subs = await api<Subtask[]>(`/api/workspaces/${ws.id}/tasks/${t.id}/subtasks`)
    for (const s of subs) {
      const c = await post<Subtask>(`/api/workspaces/${ws.id}/tasks/${created.id}/subtasks`, { title: s.title })
      if (s.done) await patch(`/api/workspaces/${ws.id}/tasks/${created.id}/subtasks/${c.id}`, { done: true })
    }
    await loadAll(); setSelectedId(created.id); setNotice('已複製任務（含子任務）')
  }

  return <div className="layout">
    <aside>
      <h1>團隊任務</h1>
      <div className="me">{user.displayName}<span>{user.email}</span></div>
      <h2>工作區</h2>
      {workspaces.map(w => <button key={w.id} className={ws?.id === w.id ? 'ws active' : 'ws'}
        onClick={() => { setWs(w); setFilters(EMPTY_FILTERS); setSelectedId(null) }}>
        {w.name}<span>{ROLE_LABEL[w.role]}</span></button>)}
      <NewWorkspace onCreate={name => guard(async () => {
        const w = await post<Workspace>('/api/workspaces', { name }); await loadWorkspaces(); setWs({ ...w, role: 'OWNER' }) })} />
      <AcceptInvite onDone={() => guard(loadWorkspaces)} onError={setError} />
      <button className="ghost" onClick={() => guard(async () => {
        await post('/api/auth/logout', { refreshToken: localStorage.getItem('refreshToken') }).catch(() => {})
        clearTokens(); setUser(null) })}>登出</button>
    </aside>
    <main>
      {error && <div className="error">{error}</div>}
      {notice && <div className="notice">{notice}</div>}
      {!ws ? <div className="empty">先建立一個工作區，或接受邀請加入團隊。</div> : <>
        <header>
          <div><h2>{ws.name}</h2><span className="muted">你的角色：{ROLE_LABEL[ws.role]}{readOnly ? '（只能查看）' : ''}</span></div>
          <div className="headRight">
            <span className="stats">共 {tasks.length} 件 · 完成 {tasks.filter(t => t.status === 'DONE').length} · 成員 {members.length}</span>
            <button className="bell" onClick={() => setShowNotices(v => !v)} aria-label="通知">
              通知{notices.length > 0 && <span className="badge">{notices.length}</span>}
            </button>
          </div>
        </header>
        {showNotices && <div className="panel notices">
          <div className="row"><strong>站內提醒</strong>
            {notices.length > 0 && <button className="ghost" onClick={() => {
              const keys = [...dismissed, ...notices.map(n => n.key)]
              setDismissed(keys); localStorage.setItem(`notifDismissed:${ws.id}`, JSON.stringify(keys))
            }}>全部標示已讀</button>}
          </div>
          {notices.map(n => <div key={n.key} className="row">
            <span className={n.kind === 'overdue' ? 'overdueText' : ''}>{n.text}</span>
            {n.taskId && <button className="ghost" onClick={() => { setSelectedId(n.taskId!); setShowNotices(false) }}>查看</button>}
          </div>)}
          {notices.length === 0 && <div className="empty">目前沒有提醒</div>}
          <p className="muted small">提醒依逾期／即將到期任務與最近活動整理，不是即時推播。</p>
        </div>}
        <nav className="tabs">
          {VIEWS.map(([v, label]) => <button key={v} className={view === v ? 'active' : ''}
            onClick={() => setView(v)}>{label}</button>)}
        </nav>

        {view === 'dashboard' && <Dashboard tasks={tasks} members={members} activity={activity}
          today={today} onOpen={setSelectedId} />}
        {view === 'mine' && <Mine tasks={tasks} userId={user.id} today={today} readOnly={readOnly}
          onOpen={setSelectedId} onToggle={(t, done) => guard(async () => {
            await patch(`/api/workspaces/${ws.id}/tasks/${t.id}`, { status: done ? 'DONE' : 'TODO' }); await loadAll() })} />}
        {view === 'calendar' && <Calendar tasks={tasks} today={today} onOpen={setSelectedId} />}
        {view === 'projects' && <Projects projects={projects} tasks={tasks} today={today}
          onBoard={id => { setF({ projectId: id }); setView('board') }} />}

        {view === 'board' && <>
          <div className="toolbar">
            <select value={filters.projectId ?? ''} aria-label="專案"
              onChange={e => setF({ projectId: e.target.value ? Number(e.target.value) : null })}>
              <option value="">全部專案</option>
              {projects.map(p => <option key={p.id} value={p.id}>{p.name}</option>)}
            </select>
            <input ref={searchRef} placeholder="搜尋任務、標籤或說明（/）" value={filters.q}
              onChange={e => setF({ q: e.target.value })} />
            <select value={filters.priority} aria-label="優先級" onChange={e => setF({ priority: e.target.value })}>
              <option value="">全部優先級</option>
              {PRIORITIES.map(p => <option key={p} value={p}>{PRIORITY_LABEL[p]}</option>)}
            </select>
            <select value={filters.assignee} aria-label="負責人" onChange={e => setF({ assignee: e.target.value })}>
              <option value="">全部負責人</option><option value="none">未指派</option>
              {members.map(m => <option key={m.userId} value={m.userId}>{m.displayName}</option>)}
            </select>
            <select value={filters.sort} aria-label="排序" onChange={e => setF({ sort: e.target.value as SortKey })}>
              <option value="default">預設排序</option><option value="due">依截止日</option>
              <option value="priority">依優先級</option><option value="title">依標題</option>
            </select>
            <label className="check"><input type="checkbox" checked={filters.onlyMine}
              onChange={e => setF({ onlyMine: e.target.checked })} />只看我的</label>
            <button onClick={() => setFilters(EMPTY_FILTERS)}>清除篩選</button>
            <button onClick={exportCsv}>匯出 CSV</button>
            {!readOnly && <NewProject onCreate={name => guard(async () => {
              await post(`/api/workspaces/${ws.id}/projects`, { name }); await loadAll() })} />}
          </div>
          {!readOnly && projects.length > 0 && <NewTask projects={projects} members={members}
            inputRef={newTaskRef} onCreate={body => guard(async () => {
              await post(`/api/workspaces/${ws.id}/tasks`, body); await loadAll() })} />}
          <p className="muted small">快捷鍵：/ 搜尋、N 新增任務、Esc 關閉。顯示 {filtered.length} / {tasks.length} 件。</p>
          <div className="board">
            {STATUSES.map(s => <section key={s} className="col"
              onDragOver={e => e.preventDefault()}
              onDrop={e => { const id = Number(e.dataTransfer.getData('text/plain'))
                if (id && !readOnly) guard(async () => {
                  await patch(`/api/workspaces/${ws.id}/tasks/${id}`, { status: s }); await loadAll() }) }}>
              <h3>{STATUS_LABEL[s]}<span>{filtered.filter(t => t.status === s).length}</span></h3>
              {filtered.filter(t => t.status === s).map(t =>
                <TaskCard key={t.id} t={t} today={today} readOnly={readOnly}
                  projectLabel={filters.projectId == null ? projectName(t.projectId) : ''}
                  onOpen={() => setSelectedId(t.id)} />)}
            </section>)}
          </div>
        </>}

        {view === 'members' && <div className="panel">
          {members.map(m => <div key={m.userId} className="row">
            <div>{m.displayName}<span className="muted"> {m.email}</span></div>
            {isAdmin && m.userId !== user.id ? <>
              <select value={m.role} onChange={e => guard(async () => {
                await patch(`/api/workspaces/${ws.id}/members/${m.userId}`, { role: e.target.value })
                await loadAll(); await loadWorkspaces() })}>
                {(Object.keys(ROLE_LABEL) as Role[]).map(r => <option key={r} value={r}>{ROLE_LABEL[r]}</option>)}
              </select>
              <button className="ghost danger" onClick={() => guard(async () => {
                await del(`/api/workspaces/${ws.id}/members/${m.userId}`); await loadAll() })}>移除</button>
            </> : <span>{ROLE_LABEL[m.role]}</span>}
          </div>)}
          {isAdmin && <InviteForm onInvite={(email, role) => guard(async () => {
            const r = await post<{ token: string }>(`/api/workspaces/${ws.id}/invites`, { email, role })
            setNotice(`邀請連結代碼（只顯示一次，請傳給對方）：${r.token}`) })} />}
        </div>}
        {view === 'activity' && <div className="panel">
          {activity.map(a => <div key={a.id} className="row"><div>{a.detail}</div>
            <span className="muted">{a.actorName} · {new Date(a.createdAt).toLocaleString()}</span></div>)}
          {activity.length === 0 && <div className="empty">尚無活動紀錄</div>}
        </div>}
      </>}
    </main>
    {selected && ws && <Drawer key={selected.id} wsId={ws.id} task={selected} projects={projects}
      members={members} readOnly={readOnly} onClose={() => setSelectedId(null)}
      onChanged={() => guard(loadAll)} onError={setError}
      onCopy={() => guard(() => copyTask(selected))} />}
  </div>
}

function TaskCard({ t, today, readOnly, projectLabel, onOpen }:
  { t: Task; today: string; readOnly: boolean; projectLabel: string; onOpen: () => void }) {
  return <article className="card" draggable={!readOnly}
    onDragStart={e => e.dataTransfer.setData('text/plain', String(t.id))} onClick={onOpen}>
    <strong>{t.title}</strong>
    <div className="meta"><span className={`pri ${t.priority}`}>{PRIORITY_LABEL[t.priority] ?? t.priority}</span>
      {projectLabel && <span>{projectLabel}</span>}
      {t.assigneeName && <span>{t.assigneeName}</span>}
      {t.dueDate && <span className={isOverdue(t, today) ? 'overdueText' : ''}>
        {isOverdue(t, today) ? '逾期 ' : ''}{t.dueDate}</span>}</div>
    {t.subtaskTotal > 0 && <div className="subProgress">
      <div className="bar"><i style={{ width: `${(t.subtaskDone / t.subtaskTotal) * 100}%` }} /></div>
      <span>子任務 {t.subtaskDone}/{t.subtaskTotal}</span></div>}
    {t.labels && <div className="labels">{t.labels.split(',').map(l => <span key={l}>{l.trim()}</span>)}</div>}
  </article>
}

function Bar({ label, value, max }: { label: string; value: number; max: number }) {
  return <div className="barRow"><span>{label}</span>
    <div className="bar"><i style={{ width: max ? `${(value / max) * 100}%` : '0%' }} /></div>
    <b>{value}</b></div>
}

function Dashboard({ tasks, members, activity, today, onOpen }:
  { tasks: Task[]; members: Member[]; activity: Activity[]; today: string; onOpen: (id: number) => void }) {
  const open = tasks.filter(t => t.status !== 'DONE')
  const overdue = open.filter(t => isOverdue(t, today))
  const upcoming = open.filter(t => t.dueDate && t.dueDate <= addDays(today, 7))
    .sort((a, b) => (a.dueDate ?? '').localeCompare(b.dueDate ?? '')).slice(0, 8)
  const workload = members.map(m => ({
    name: m.displayName,
    open: open.filter(t => t.assigneeId === m.userId).length,
    done: tasks.filter(t => t.assigneeId === m.userId && t.status === 'DONE').length,
  })).sort((a, b) => b.open - a.open)
  const maxWork = Math.max(1, ...workload.map(w => w.open))
  return <>
    <div className="kpis">
      <div className="kpi"><span>總任務</span><b>{tasks.length}</b></div>
      <div className="kpi"><span>完成率</span><b>{completionRate(tasks)}%</b></div>
      <div className="kpi"><span>進行中</span><b>{tasks.filter(t => t.status === 'IN_PROGRESS').length}</b></div>
      <div className="kpi"><span>逾期</span><b className={overdue.length ? 'overdueText' : ''}>{overdue.length}</b></div>
    </div>
    <div className="grid2">
      <section className="panel"><h3>狀態分布</h3>
        {STATUSES.map(s => <Bar key={s} label={STATUS_LABEL[s]}
          value={tasks.filter(t => t.status === s).length} max={Math.max(1, tasks.length)} />)}
        <h3>優先級分布</h3>
        {PRIORITIES.map(p => <Bar key={p} label={PRIORITY_LABEL[p]}
          value={tasks.filter(t => t.priority === p).length} max={Math.max(1, tasks.length)} />)}
      </section>
      <section className="panel"><h3>成員工作量（未完成）</h3>
        {workload.map(w => <Bar key={w.name} label={`${w.name}（已完成 ${w.done}）`} value={w.open} max={maxWork} />)}
        {members.length === 0 && <div className="empty">尚無成員</div>}
      </section>
      <section className="panel"><h3>即將到期（含逾期）</h3>
        {upcoming.map(t => <div key={t.id} className="row clickable" onClick={() => onOpen(t.id)}>
          <span>{t.title}</span>
          <span className={isOverdue(t, today) ? 'overdueText' : 'muted'}>{t.dueDate}
            {t.assigneeName ? ` · ${t.assigneeName}` : ''}</span></div>)}
        {upcoming.length === 0 && <div className="empty">未來 7 天沒有到期任務</div>}
      </section>
      <section className="panel"><h3>最近活動</h3>
        {activity.slice(0, 6).map(a => <div key={a.id} className="row"><span>{a.detail}</span>
          <span className="muted">{a.actorName}</span></div>)}
        {activity.length === 0 && <div className="empty">尚無活動紀錄</div>}
      </section>
    </div>
  </>
}

function Mine({ tasks, userId, today, readOnly, onOpen, onToggle }:
  { tasks: Task[]; userId: number; today: string; readOnly: boolean;
    onOpen: (id: number) => void; onToggle: (t: Task, done: boolean) => void }) {
  const g = groupMine(tasks, userId, today)
  const groups: [string, Task[]][] = [['逾期', g.overdue], ['今天到期', g.today],
    ['即將到期（7 天內）', g.upcoming], ['之後／無截止日', g.later], ['已完成', g.done]]
  if (groups.every(([, list]) => list.length === 0))
    return <div className="panel empty">目前沒有指派給你的任務</div>
  return <>{groups.filter(([, list]) => list.length > 0).map(([label, list]) =>
    <section key={label} className="panel mineGroup"><h3>{label}<span className="muted"> {list.length}</span></h3>
      {list.map(t => <div key={t.id} className="row">
        <label className="check grow">
          <input type="checkbox" checked={t.status === 'DONE'} disabled={readOnly}
            onChange={e => onToggle(t, e.target.checked)} />
          <span className={t.status === 'DONE' ? 'doneText' : ''}>{t.title}</span>
        </label>
        <span className="muted">{STATUS_LABEL[t.status]} · {PRIORITY_LABEL[t.priority] ?? t.priority}
          {t.dueDate ? ` · ${t.dueDate}` : ''}</span>
        <button className="ghost" onClick={() => onOpen(t.id)}>詳情</button>
      </div>)}
    </section>)}</>
}

function Calendar({ tasks, today, onOpen }:
  { tasks: Task[]; today: string; onOpen: (id: number) => void }) {
  const now = new Date()
  const [cursor, setCursor] = useState({ y: now.getFullYear(), m: now.getMonth() })
  const cells = calendarCells(cursor.y, cursor.m)
  const byDate = useMemo(() => {
    const map = new Map<string, Task[]>()
    for (const t of tasks) if (t.dueDate) map.set(t.dueDate, [...(map.get(t.dueDate) ?? []), t])
    return map
  }, [tasks])
  const move = (d: number) => setCursor(c => {
    const n = new Date(c.y, c.m + d, 1); return { y: n.getFullYear(), m: n.getMonth() } })
  return <div className="panel">
    <div className="row calHead">
      <button onClick={() => move(-1)}>上個月</button>
      <strong>{cursor.y} 年 {cursor.m + 1} 月</strong>
      <span><button onClick={() => setCursor({ y: now.getFullYear(), m: now.getMonth() })}>今天</button>{' '}
        <button onClick={() => move(1)}>下個月</button></span>
    </div>
    <div className="calGrid calWeek">{['一', '二', '三', '四', '五', '六', '日'].map(d => <div key={d}>{d}</div>)}</div>
    <div className="calGrid">
      {cells.map(c => { const list = byDate.get(c.date) ?? []; return <div key={c.date}
        className={`calCell${c.inMonth ? '' : ' dim'}${c.date === today ? ' todayCell' : ''}`}>
        <span className="calDay">{c.day}</span>
        {list.slice(0, 3).map(t => <button key={t.id} title={t.title}
          className={`chip${t.status === 'DONE' ? ' doneText' : isOverdue(t, today) ? ' overdueChip' : ''}`}
          onClick={() => onOpen(t.id)}>{t.title}</button>)}
        {list.length > 3 && <span className="muted small">+{list.length - 3} 件</span>}
      </div> })}
    </div>
    <p className="muted small">依任務截止日顯示；紅色為逾期，劃線為已完成。</p>
  </div>
}

function Projects({ projects, tasks, today, onBoard }:
  { projects: Project[]; tasks: Task[]; today: string; onBoard: (id: number) => void }) {
  if (projects.length === 0) return <div className="panel empty">尚無專案，先到看板新增。</div>
  return <div className="grid2">{projects.map(p => {
    const list = tasks.filter(t => t.projectId === p.id)
    const done = list.filter(t => t.status === 'DONE').length
    const overdue = list.filter(t => isOverdue(t, today)).length
    return <section key={p.id} className="panel projectCard">
      <div className="row"><strong>{p.name}</strong>{p.archived && <span className="muted">已封存</span>}</div>
      {p.description && <p className="muted">{p.description}</p>}
      <div className="barRow"><span>完成 {done}/{list.length}</span>
        <div className="bar"><i style={{ width: `${completionRate(list)}%` }} /></div>
        <b>{completionRate(list)}%</b></div>
      <p className="muted small">進行中 {list.filter(t => t.status === 'IN_PROGRESS').length}
        {overdue > 0 && <span className="overdueText"> · 逾期 {overdue}</span>}</p>
      <button onClick={() => onBoard(p.id)}>查看看板</button>
    </section>
  })}</div>
}

function Drawer({ wsId, task, projects, members, readOnly, onClose, onChanged, onError, onCopy }:
  { wsId: number; task: Task; projects: Project[]; members: Member[]; readOnly: boolean;
    onClose: () => void; onChanged: () => void; onError: (m: string) => void; onCopy: () => void }) {
  const [form, setForm] = useState({ title: task.title, description: task.description ?? '',
    status: task.status, priority: task.priority, projectId: task.projectId,
    assigneeId: task.assigneeId == null ? '' : String(task.assigneeId),
    dueDate: task.dueDate ?? '', labels: task.labels ?? '' })
  const [subs, setSubs] = useState<Subtask[]>([])
  const [comments, setComments] = useState<Comment[]>([])
  const [newSub, setNewSub] = useState('')
  const base = `/api/workspaces/${wsId}/tasks/${task.id}`
  const loadSubs = useCallback(() =>
    api<Subtask[]>(`${base}/subtasks`).then(setSubs).catch(e => onError(e.message)), [base, onError])
  useEffect(() => { loadSubs() }, [loadSubs])
  useEffect(() => { api<Comment[]>(`${base}/comments`).then(setComments).catch(() => {}) }, [base])
  async function run(fn: () => Promise<void>) {
    onError(''); try { await fn() } catch (e) { onError((e as Error).message) } }
  const doneCount = subs.filter(s => s.done).length
  return <div className="overlay" onClick={onClose}>
    <div className="drawer" onClick={e => e.stopPropagation()}>
      <button className="ghost close" onClick={onClose}>關閉</button>
      <h2>任務詳情</h2>
      <div className="form">
        <label>標題<input value={form.title} disabled={readOnly}
          onChange={e => setForm({ ...form, title: e.target.value })} /></label>
        <label>說明<textarea rows={3} value={form.description} disabled={readOnly}
          onChange={e => setForm({ ...form, description: e.target.value })} /></label>
        <div className="formGrid">
          <label>狀態<select value={form.status} disabled={readOnly}
            onChange={e => setForm({ ...form, status: e.target.value as Status })}>
            {STATUSES.map(s => <option key={s} value={s}>{STATUS_LABEL[s]}</option>)}</select></label>
          <label>優先級<select value={form.priority} disabled={readOnly}
            onChange={e => setForm({ ...form, priority: e.target.value })}>
            {PRIORITIES.map(p => <option key={p} value={p}>{PRIORITY_LABEL[p]}</option>)}</select></label>
          <label>專案<select value={form.projectId} disabled={readOnly}
            onChange={e => setForm({ ...form, projectId: Number(e.target.value) })}>
            {projects.map(p => <option key={p.id} value={p.id}>{p.name}</option>)}</select></label>
          <label>負責人<select value={form.assigneeId} disabled={readOnly}
            onChange={e => setForm({ ...form, assigneeId: e.target.value })}>
            <option value="">未指派</option>
            {members.map(m => <option key={m.userId} value={m.userId}>{m.displayName}</option>)}</select></label>
          <label>截止日<input type="date" value={form.dueDate} disabled={readOnly}
            onChange={e => setForm({ ...form, dueDate: e.target.value })} /></label>
          <label>標籤<input value={form.labels} disabled={readOnly} placeholder="逗號分隔"
            onChange={e => setForm({ ...form, labels: e.target.value })} /></label>
        </div>
        {!readOnly && <div className="row">
          <button className="primary" onClick={() => run(async () => {
            if (!form.title.trim()) throw new Error('標題不能空白')
            await patch(base, { title: form.title.trim(), description: form.description || null,
              status: form.status, priority: form.priority, projectId: form.projectId,
              assigneeId: form.assigneeId ? Number(form.assigneeId) : null,
              dueDate: form.dueDate || null, labels: form.labels || null })
            onChanged() })}>儲存變更</button>
          <span><button onClick={onCopy}>複製任務</button>{' '}
            <button className="ghost danger" onClick={() => run(async () => {
              await del(base); onClose(); onChanged() })}>刪除任務</button></span>
        </div>}
      </div>
      <h3>子任務{subs.length > 0 && <span className="muted"> {doneCount}/{subs.length}</span>}</h3>
      {subs.length > 0 && <div className="bar"><i style={{ width: `${(doneCount / subs.length) * 100}%` }} /></div>}
      {subs.map(s => <div key={s.id} className="row">
        <label className="check grow"><input type="checkbox" checked={s.done} disabled={readOnly}
          onChange={e => run(async () => {
            await patch(`${base}/subtasks/${s.id}`, { done: e.target.checked })
            await loadSubs(); onChanged() })} />
          <span className={s.done ? 'doneText' : ''}>{s.title}</span></label>
        {!readOnly && <button className="ghost danger" onClick={() => run(async () => {
          await del(`${base}/subtasks/${s.id}`); await loadSubs(); onChanged() })}>刪除</button>}
      </div>)}
      {subs.length === 0 && <p className="muted small">尚無子任務</p>}
      {!readOnly && <div className="inline">
        <input placeholder="新增子任務" value={newSub} onChange={e => setNewSub(e.target.value)}
          onKeyDown={e => { if (e.key === 'Enter' && newSub.trim()) run(async () => {
            await post(`${base}/subtasks`, { title: newSub.trim() }); setNewSub('')
            await loadSubs(); onChanged() }) }} />
        <button onClick={() => { if (newSub.trim()) run(async () => {
          await post(`${base}/subtasks`, { title: newSub.trim() }); setNewSub('')
          await loadSubs(); onChanged() }) }}>新增</button>
      </div>}
      <h3>留言</h3>
      {comments.map(c => <div key={c.id} className="comment"><strong>{c.authorName}</strong>
        <span className="muted"> {new Date(c.createdAt).toLocaleString()}</span><p>{c.body}</p></div>)}
      {!readOnly && <CommentForm onSend={body => run(async () => {
        await post(`${base}/comments`, { body })
        setComments(await api<Comment[]>(`${base}/comments`)) })} />}
    </div>
  </div>
}

function Auth({ onDone }: { onDone: (u: User) => void }) {
  const [mode, setMode] = useState<'login' | 'register'>('login')
  const [form, setForm] = useState({ username: '', email: '', password: '', displayName: '' })
  const [error, setError] = useState('')
  async function submit() {
    setError('')
    try {
      const r = await post<{ accessToken: string; refreshToken: string; user: User }>(
        mode === 'login' ? '/api/auth/login' : '/api/auth/register',
        mode === 'login' ? { username: form.username, password: form.password } : form)
      setTokens(r.accessToken, r.refreshToken); onDone(r.user)
    } catch (e) { setError((e as Error).message) }
  }
  return <div className="auth"><div className="authCard">
    <h1>團隊任務</h1><p className="muted">多個團隊，各自的工作區與權限。</p>
    {error && <div className="error">{error}</div>}
    <input placeholder="帳號" value={form.username} onChange={e => setForm({ ...form, username: e.target.value })} />
    {mode === 'register' && <>
      <input placeholder="Email" value={form.email} onChange={e => setForm({ ...form, email: e.target.value })} />
      <input placeholder="顯示名稱" value={form.displayName} onChange={e => setForm({ ...form, displayName: e.target.value })} />
    </>}
    <input type="password" placeholder="密碼（至少 8 字元）" value={form.password}
      onChange={e => setForm({ ...form, password: e.target.value })} onKeyDown={e => e.key === 'Enter' && submit()} />
    <button className="primary" onClick={submit}>{mode === 'login' ? '登入' : '註冊'}</button>
    <button className="ghost" onClick={() => setMode(mode === 'login' ? 'register' : 'login')}>
      {mode === 'login' ? '還沒有帳號？註冊' : '已有帳號？登入'}</button>
    <p className="muted small">示範帳號 demo / demo1234（需以示範資料啟動）</p>
  </div></div>
}
function NewWorkspace({ onCreate }: { onCreate: (n: string) => void }) {
  const [name, setName] = useState('')
  return <div className="inline"><input placeholder="新工作區名稱" value={name} onChange={e => setName(e.target.value)} />
    <button onClick={() => { if (name.trim()) { onCreate(name.trim()); setName('') } }}>建立</button></div>
}
function AcceptInvite({ onDone, onError }: { onDone: () => void; onError: (m: string) => void }) {
  const [token, setToken] = useState('')
  return <div className="inline"><input placeholder="貼上邀請代碼" value={token} onChange={e => setToken(e.target.value)} />
    <button onClick={async () => { if (!token.trim()) return
      try { await post('/api/invites/accept', { token: token.trim() }); setToken(''); onDone() }
      catch (e) { onError((e as Error).message) } }}>加入</button></div>
}
function NewProject({ onCreate }: { onCreate: (n: string) => void }) {
  const [name, setName] = useState('')
  return <span className="inline"><input placeholder="新專案名稱" value={name} onChange={e => setName(e.target.value)} />
    <button onClick={() => { if (name.trim()) { onCreate(name.trim()); setName('') } }}>新增專案</button></span>
}
function NewTask({ projects, members, inputRef, onCreate }:
  { projects: Project[]; members: Member[]; inputRef: RefObject<HTMLInputElement | null>;
    onCreate: (b: unknown) => void }) {
  const [title, setTitle] = useState(''); const [projectId, setProjectId] = useState(projects[0]?.id)
  const [priority, setPriority] = useState('MEDIUM'); const [assigneeId, setAssigneeId] = useState('')
  const [dueDate, setDueDate] = useState(''); const [labels, setLabels] = useState('')
  return <div className="toolbar wrap">
    <input ref={inputRef} placeholder="新任務標題（N）" value={title} onChange={e => setTitle(e.target.value)} />
    <select value={projectId} onChange={e => setProjectId(Number(e.target.value))} aria-label="專案">
      {projects.map(p => <option key={p.id} value={p.id}>{p.name}</option>)}</select>
    <select value={priority} onChange={e => setPriority(e.target.value)} aria-label="優先級">
      {PRIORITIES.map(p => <option key={p} value={p}>{PRIORITY_LABEL[p]}</option>)}</select>
    <select value={assigneeId} onChange={e => setAssigneeId(e.target.value)} aria-label="負責人">
      <option value="">未指派</option>{members.map(m => <option key={m.userId} value={m.userId}>{m.displayName}</option>)}</select>
    <input type="date" value={dueDate} onChange={e => setDueDate(e.target.value)} aria-label="截止日" />
    <input placeholder="標籤（逗號分隔）" value={labels} onChange={e => setLabels(e.target.value)} />
    <button className="primary" onClick={() => { if (title.trim()) { onCreate({ projectId, title: title.trim(), priority,
      assigneeId: assigneeId ? Number(assigneeId) : null, dueDate: dueDate || null, labels: labels || null }); setTitle('') } }}>新增任務</button>
  </div>
}
function InviteForm({ onInvite }: { onInvite: (email: string, role: string) => void }) {
  const [email, setEmail] = useState(''); const [role, setRole] = useState('MEMBER')
  return <div className="toolbar wrap"><input placeholder="邀請 Email" value={email} onChange={e => setEmail(e.target.value)} />
    <select value={role} onChange={e => setRole(e.target.value)}>
      {(['ADMIN', 'MEMBER', 'VIEWER'] as Role[]).map(r => <option key={r} value={r}>{ROLE_LABEL[r]}</option>)}</select>
    <button className="primary" onClick={() => { if (email.trim()) { onInvite(email.trim(), role); setEmail('') } }}>邀請成員</button></div>
}
function CommentForm({ onSend }: { onSend: (b: string) => void }) {
  const [body, setBody] = useState('')
  return <div className="inline"><input placeholder="寫留言" value={body} onChange={e => setBody(e.target.value)} />
    <button onClick={() => { if (body.trim()) { onSend(body.trim()); setBody('') } }}>送出</button></div>
}

const BASE = import.meta.env.VITE_API_BASE_URL ?? ''
export type Role = 'OWNER'|'ADMIN'|'MEMBER'|'VIEWER'
export type Status = 'TODO'|'IN_PROGRESS'|'REVIEW'|'DONE'
export interface User { id:number; username:string; email:string; displayName:string }
export interface Workspace { id:number; name:string; slug:string; role:Role }
export interface Project { id:number; name:string; description:string|null; archived:boolean }
export interface Task { id:number; projectId:number; title:string; description:string|null; status:Status;
  priority:string; assigneeId:number|null; assigneeName:string|null; dueDate:string|null; labels:string|null; subtaskTotal:number; subtaskDone:number }
export interface Member { userId:number; username:string; displayName:string; email:string; role:Role }
export interface Subtask { id:number; taskId:number; title:string; done:boolean; position:number }
export interface Comment { id:number; body:string; authorName:string; createdAt:string }
export interface Activity { id:number; action:string; detail:string; actorName:string; createdAt:string }

let access = localStorage.getItem('accessToken') ?? ''
let refresh = localStorage.getItem('refreshToken') ?? ''
export const hasSession = () => !!access
export function setTokens(a:string,r:string){access=a;refresh=r;localStorage.setItem('accessToken',a);localStorage.setItem('refreshToken',r)}
export function clearTokens(){access='';refresh='';localStorage.removeItem('accessToken');localStorage.removeItem('refreshToken')}

async function raw(path:string,init:RequestInit){
  return fetch(BASE+path,{...init,headers:{'Content-Type':'application/json',...(access?{Authorization:`Bearer ${access}`}:{})}})
}
export async function api<T>(path:string,init:RequestInit={}):Promise<T>{
  let res = await raw(path,init)
  if(res.status===401 && refresh && !path.startsWith('/api/auth/')){
    const r = await raw('/api/auth/refresh',{method:'POST',body:JSON.stringify({refreshToken:refresh})})
    if(r.ok){const d=await r.json();setTokens(d.accessToken,d.refreshToken);res=await raw(path,init)}
  }
  if(!res.ok){const d=await res.json().catch(()=>({}));throw new Error(d.message??`請求失敗 (${res.status})`)}
  return res.json()
}
export const post = <T,>(path:string,body:unknown)=>api<T>(path,{method:'POST',body:JSON.stringify(body)})
export const patch = <T,>(path:string,body:unknown)=>api<T>(path,{method:'PATCH',body:JSON.stringify(body)})
export const del = <T,>(path:string)=>api<T>(path,{method:'DELETE'})
export const STATUS_LABEL:Record<Status,string>={TODO:'待辦',IN_PROGRESS:'進行中',REVIEW:'待確認',DONE:'完成'}
export const ROLE_LABEL:Record<Role,string>={OWNER:'擁有者',ADMIN:'管理員',MEMBER:'成員',VIEWER:'唯讀'}
export const PRIORITY_LABEL:Record<string,string>={LOW:'低',MEDIUM:'中',HIGH:'高',URGENT:'緊急'}

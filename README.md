# 多租戶 SaaS 任務平台

多個團隊共用一套系統，資料與權限完全隔離的任務管理平台。Java 21 / Spring Boot + PostgreSQL + Redis + React/TypeScript。

## 功能

- **多租戶隔離**：工作區（租戶）之間資料互不可見；非成員存取一律回 404，不洩漏資源是否存在
- **RBAC 權限**：擁有者 / 管理員 / 成員 / 唯讀四種角色，寫入與管理操作在後端強制檢查
- **邀請成員**：Email 邀請、一次性 token（DB 只存 hash）、7 天過期、可撤銷、Email 不符不能接受
- **儀表板**：完成率、狀態／優先級分布、成員工作量、即將到期與最近活動
- **專案與任務看板**：待辦 / 進行中 / 待確認 / 完成四欄，拖放移動、優先級、指派、截止日、標籤；搜尋／優先級／負責人篩選、排序、只看我的、CSV 匯出、快捷鍵（`/` 搜尋、`N` 新增）
- **我的任務與行事曆**：逾期／今天／即將到期分組勾選完成；月檢視依截止日顯示
- **任務詳情**：編輯全部欄位（含換專案）、複製任務（含子任務）、留言
- **子任務**：新增／勾選／刪除、卡片顯示進度；同樣受租戶隔離與 RBAC 保護（唯讀不能寫、非成員 404）
- **專案總覽與站內提醒**：各專案完成率與逾期數；通知由逾期／即將到期與最近活動衍生（非即時推播）
- **任務留言與活動紀錄**：每個工作區有完整 audit log
- **統計儀表**：Redis 快取 60 秒，Redis 掛掉自動降級查資料庫
- **帳號安全**：BCrypt、JWT access token、refresh token 輪替與撤銷、登入限流（Redis，掛掉降級）
- Swagger API 文件、Flyway 資料庫版控、Docker Compose 一鍵啟動

## 架構

```mermaid
flowchart LR
  FE[React 前端] -->|REST + JWT| BE[Spring Boot]
  BE --> PG[(PostgreSQL<br/>所有資料帶 workspace_id)]
  BE --> RD[(Redis<br/>統計快取 / 登入限流)]
  BE -.->|每筆查詢先驗證成員身分| PG
```

多租戶採 **shared database + workspace_id**：所有租戶資料表都有 `workspace_id`，service 層每個操作先驗證「使用者是該工作區成員且角色足夠」，查詢一律帶 workspace 條件。相較 schema-per-tenant，部署與 migration 簡單、跨租戶統計容易；代價是隔離靠程式紀律，所以用整合測試鎖住（非成員 404、跨租戶 projectId 拒絕、唯讀不能寫）。

## 快速開始

需要 Docker：

```bash
git clone https://github.com/AnakinYen0329/saas-task-platform.git
cd saas-task-platform
cp .env.example .env   # 改 JWT_SECRET
docker compose up --build
```

開啟 http://localhost:5175 ，示範帳號 `demo / demo1234`（另有 alice / alice1234），已含示範團隊、專案與任務。API 文件：http://localhost:8085/swagger-ui.html

停止並清除資料：`docker compose down -v`

## 測試

```bash
mvn test          # 後端整合測試（H2）
cd frontend && npm test && npm run build
```

後端 9 個整合測試涵蓋：租戶隔離（非成員 404）、RBAC（唯讀不能寫、成員不能邀請）、邀請（Email 不符、撤銷後失效）、最後一位擁有者保護、任務生命週期與留言/統計/活動、refresh token 輪替與登出撤銷、跨租戶參照拒絕、子任務權限與隔離。前端 9 個測試涵蓋看板篩選/排序、我的任務分組、站內提醒衍生、行事曆格子與 CSV 匯出。GitHub Actions 另跑 Docker Compose 全棧 smoke test。

## 技術對照

| 能力 | 實作 |
|---|---|
| 多租戶隔離 | workspace_id + service 層成員驗證 + 整合測試 |
| RBAC | OWNER/ADMIN/MEMBER/VIEWER，後端強制 |
| 認證 | Spring Security + JWT + refresh 輪替（hash 儲存） |
| 資料庫 | PostgreSQL + JPA + Flyway |
| 快取/限流 | Redis，失效自動降級 |
| 前端 | React + TypeScript + Vite，看板拖放 |
| 部署 | Docker Compose（前端 nginx + 後端 + PG + Redis） |

## 誠實限制

- 未正式部署；本機 Docker 一鍵可重現
- 邀請 token 目前回傳給邀請者轉交，未串寄信服務（介面已預留，正式環境應寄 email）
- 無計費/訂閱、無 SSO、無即時推播（通知為站內衍生提醒，依截止日與最近活動整理；活動紀錄為查詢式）
- JWT 存前端 localStorage；正式產品可改 httpOnly cookie（即時聊天作品已示範該做法）
- 單體架構；租戶量大時可演進為 schema-per-tenant 或分庫

## 作者

顏聖峰 · https://github.com/AnakinYen0329

# 墨页 0.8 技术设计规格

状态：**FROZEN / 2026-09-17**  
范围：里程碑 A——百万字作品的数据底座。实现若与本文冲突，先修改本文、记录原因并重新冻结，禁止让文档追认代码。

## 1. 目标、边界与不变量

0.8 将定稿章节正文、正文版本、分支引用和请求记录迁入 SQLite。Knowledge、StoryState、Pacing、PlanTree、草稿及非正文作品元数据继续留在 `library.json`；不引入 Fact 原子体系、BM25/向量检索、连续自动生成、Agent 流水线、深色模式或平板双栏。

必须始终成立：

1. Revision 创建后不可修改。编辑正文等于创建新 Revision，再以同一事务更新当前 Branch 的引用。
2. Branch 只拥有“章节 → Revision”引用，不拥有正文副本。创建分支只复制引用。
3. 双写仅存在于迁移期。切换后 SQLite 是章节正文、Revision、Branch 引用和请求记录的唯一真相源；旧 JSON 只读保存。
4. 删除章节、分支和 Revision 候选均先逻辑删除或移除引用。有任何引用的 Revision 不得物理删除。
5. 目录查询不加载正文。正文仅在打开章节、组装上下文、导出或校验时按 `revision_id` 加载。
6. 迁移失败保留原文件，不静默修复半损坏数据；切换后的 SQLite 故障不得悄悄回退到已过期 JSON。
7. UNKNOWN 请求绝不自动重发。

## 2. SQLite Schema

数据库：`moye.db`，schema version 1。启用 `PRAGMA foreign_keys=ON`、WAL 和 `synchronous=FULL`；迁移、引用切换、GC 均使用显式事务。时间存储为 UTC epoch milliseconds，界面再格式化。

```sql
CREATE TABLE books_storage (
  book_id TEXT PRIMARY KEY,
  current_branch_id TEXT NOT NULL,
  canonical_branch_id TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL
);

CREATE TABLE branches (
  branch_id TEXT PRIMARY KEY,
  book_id TEXT NOT NULL REFERENCES books_storage(book_id) ON DELETE RESTRICT,
  name TEXT NOT NULL,
  status TEXT NOT NULL CHECK(status IN ('ACTIVE','PRUNED','DELETED')),
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  pruned_at INTEGER,
  deleted_at INTEGER
);
CREATE INDEX idx_branches_book_status ON branches(book_id,status);

CREATE TABLE chapters (
  chapter_id TEXT PRIMARY KEY,
  book_id TEXT NOT NULL REFERENCES books_storage(book_id) ON DELETE RESTRICT,
  initial_ordinal INTEGER NOT NULL CHECK(initial_ordinal >= 0),
  initial_title TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  deleted_at INTEGER
);
CREATE INDEX idx_chapters_book_identity ON chapters(book_id,deleted_at,initial_ordinal);

CREATE TABLE revisions (
  revision_id TEXT PRIMARY KEY,
  chapter_id TEXT NOT NULL REFERENCES chapters(chapter_id) ON DELETE RESTRICT,
  content TEXT NOT NULL,
  content_hash TEXT NOT NULL CHECK(length(content_hash)=64),
  created_at INTEGER NOT NULL,
  source_kind TEXT NOT NULL CHECK(source_kind IN ('MIGRATION','EDIT','CONFIRM','RESTORE')),
  source_revision_id TEXT REFERENCES revisions(revision_id) ON DELETE RESTRICT
);
CREATE INDEX idx_revisions_chapter_created ON revisions(chapter_id,created_at);
CREATE INDEX idx_revisions_chapter_id ON revisions(chapter_id,revision_id);
CREATE INDEX idx_revisions_hash ON revisions(content_hash);

CREATE TRIGGER revisions_no_update
BEFORE UPDATE ON revisions BEGIN
  SELECT RAISE(ABORT,'REVISION_IMMUTABLE');
END;

CREATE TABLE branch_refs (
  branch_id TEXT NOT NULL REFERENCES branches(branch_id) ON DELETE RESTRICT,
  chapter_id TEXT NOT NULL REFERENCES chapters(chapter_id) ON DELETE RESTRICT,
  revision_id TEXT NOT NULL REFERENCES revisions(revision_id) ON DELETE RESTRICT,
  ordinal INTEGER NOT NULL CHECK(ordinal >= 0),
  title TEXT NOT NULL,
  instruction TEXT NOT NULL DEFAULT '',
  metadata_json TEXT NOT NULL DEFAULT '{}',
  attached_at INTEGER NOT NULL,
  PRIMARY KEY(branch_id,chapter_id),
  UNIQUE(branch_id,ordinal)
);
CREATE INDEX idx_branch_refs_revision ON branch_refs(revision_id);
CREATE INDEX idx_branch_refs_branch_chapter ON branch_refs(branch_id,chapter_id);

CREATE TABLE checkpoints (
  checkpoint_id TEXT PRIMARY KEY,
  book_id TEXT NOT NULL REFERENCES books_storage(book_id) ON DELETE RESTRICT,
  branch_id TEXT REFERENCES branches(branch_id) ON DELETE RESTRICT,
  reason TEXT NOT NULL,
  metadata_json TEXT NOT NULL DEFAULT '{}',
  created_at INTEGER NOT NULL,
  deleted_at INTEGER
);
CREATE TABLE checkpoint_refs (
  checkpoint_id TEXT NOT NULL REFERENCES checkpoints(checkpoint_id) ON DELETE RESTRICT,
  chapter_id TEXT NOT NULL REFERENCES chapters(chapter_id) ON DELETE RESTRICT,
  revision_id TEXT NOT NULL REFERENCES revisions(revision_id) ON DELETE RESTRICT,
  ordinal INTEGER NOT NULL CHECK(ordinal >= 0),
  title TEXT NOT NULL,
  instruction TEXT NOT NULL DEFAULT '',
  metadata_json TEXT NOT NULL DEFAULT '{}',
  PRIMARY KEY(checkpoint_id,chapter_id)
);
CREATE INDEX idx_checkpoint_refs_revision ON checkpoint_refs(revision_id);

-- 0.9 的 Fact 等外部模块只登记引用，不在 0.8 实现 Fact 数据模型。
CREATE TABLE revision_external_refs (
  owner_type TEXT NOT NULL,
  owner_id TEXT NOT NULL,
  revision_id TEXT NOT NULL REFERENCES revisions(revision_id) ON DELETE RESTRICT,
  created_at INTEGER NOT NULL,
  PRIMARY KEY(owner_type,owner_id,revision_id)
);
CREATE INDEX idx_external_refs_revision ON revision_external_refs(revision_id);

CREATE TABLE gc_candidates (
  revision_id TEXT PRIMARY KEY REFERENCES revisions(revision_id) ON DELETE CASCADE,
  discovered_at INTEGER NOT NULL,
  reason TEXT NOT NULL
);

CREATE TABLE request_runs (
  request_id TEXT PRIMARY KEY,
  retry_of_request_id TEXT REFERENCES request_runs(request_id) ON DELETE SET NULL,
  provider_request_id TEXT,
  book_id TEXT,
  branch_id TEXT,
  chapter_id TEXT,
  revision_id TEXT,
  request_type TEXT NOT NULL,
  model TEXT NOT NULL DEFAULT '',
  status TEXT NOT NULL CHECK(status IN
    ('RUNNING','SUCCEEDED','FAILED','CANCELLED','UNKNOWN','ABANDONED')),
  prompt_summary TEXT NOT NULL,
  material_summary TEXT NOT NULL DEFAULT '',
  estimated_tokens INTEGER,
  prompt_tokens INTEGER,
  completion_tokens INTEGER,
  total_tokens INTEGER,
  output_excerpt TEXT NOT NULL DEFAULT '',
  error_summary TEXT NOT NULL DEFAULT '',
  created_at INTEGER NOT NULL,
  dispatched_at INTEGER,
  finished_at INTEGER,
  updated_at INTEGER NOT NULL
);
CREATE INDEX idx_request_runs_time ON request_runs(created_at DESC);
CREATE INDEX idx_request_runs_book_time ON request_runs(book_id,created_at DESC);
CREATE INDEX idx_request_runs_status ON request_runs(status,updated_at);

CREATE TABLE migration_meta (
  migration_id TEXT PRIMARY KEY,
  state TEXT NOT NULL CHECK(state IN
    ('NOT_MIGRATED','BACKUP_CREATED','DUAL_WRITE_VALIDATING',
     'SWITCHED_TO_SQLITE','FAILED_ROLLED_BACK')),
  schema_version INTEGER NOT NULL,
  backup_path TEXT,
  backup_sha256 TEXT,
  consecutive_write_checks INTEGER NOT NULL DEFAULT 0,
  required_write_checks INTEGER NOT NULL DEFAULT 3,
  full_validation_hash TEXT,
  last_error TEXT,
  started_at INTEGER,
  updated_at INTEGER NOT NULL,
  switched_at INTEGER
);
```

`chapters` 故意不保存 `current_revision_id`：当前 Revision 因分支而异，只能由 `(current_branch_id, chapter_id) → branch_refs.revision_id` 得出。额外指针会产生第二真相源。`chapters` 保存稳定身份、所属作品及首次创建时的审计元数据；当前章名、顺序、细纲和小型章节元数据随分支保存在 `branch_refs`，Checkpoint 中保存相同的轻量元数据。这样切换/恢复可保持分支差异，但不复制正文。大正文只在 `revisions.content`。

在代码层还要验证 `branch_refs.chapter_id` 与目标 `revision.chapter_id` 相同；SQLite 普通外键不能表达这一跨表等值约束，写引用的唯一入口必须先检查并在同一事务提交。

## 3. Revision / Branch 关系与状态机

```mermaid
erDiagram
  BOOKS_STORAGE ||--o{ BRANCHES : owns
  BOOKS_STORAGE ||--o{ CHAPTERS : owns
  CHAPTERS ||--o{ REVISIONS : has_immutable_versions
  BRANCHES ||--o{ BRANCH_REFS : selects
  CHAPTERS ||--o{ BRANCH_REFS : addressed_by
  REVISIONS ||--o{ BRANCH_REFS : referenced_by
  CHECKPOINTS ||--o{ CHECKPOINT_REFS : preserves
  REVISIONS ||--o{ CHECKPOINT_REFS : referenced_by
  REVISIONS ||--o{ REVISION_EXTERNAL_REFS : reserved_for_0_9
```

正文编辑事务：

```text
读取当前 Branch 引用 → 创建 immutable Revision → 校验 SHA-256
→ 更新该 Branch 的 branch_ref → 提交
```

如果任一步失败，事务回滚，旧引用仍然有效。禁止 `UPDATE revisions`；触发器和代码测试双重保证。标题、顺序或细纲修改只更新当前 `branch_refs` 的轻量元数据，不产生正文 Revision。创建分支在一个事务内插入 Branch 并执行 `INSERT ... SELECT` 浅拷贝引用与轻量元数据，不复制 `revisions.content`。切换分支只更新 `books_storage.current_branch_id`。剪枝/恢复只改变 Branch 状态；删除 Branch 先标记 `DELETED` 并移除其引用，不直接删除 Revision。

Branch 状态：

```mermaid
stateDiagram-v2
  [*] --> ACTIVE
  ACTIVE --> PRUNED: prune（非当前、非正史）
  PRUNED --> ACTIVE: restore
  ACTIVE --> DELETED: logical delete（非当前、非正史）
  PRUNED --> DELETED: logical delete
```

`current_branch_id` 与 `canonical_branch_id` 必须指向 ACTIVE Branch。正史提升不切换当前工作线，也不合并引用。

## 4. 内容哈希与读取规则

`content_hash = lowercase hex(SHA-256(UTF-8(content)))`。创建 Revision 时计算；同章相同内容仍允许创建新 Revision，以保留用户操作时间线，但调用层可在无变化时跳过。

下列场景强制重算并比较哈希：迁移导入、全量迁移校验、备份恢复、物理回收前抽查。正常打开章节默认不重算，以免重复扫描大正文；健康检查可由用户显式启动全量校验。哈希不匹配时进入只读保护并报告 revision_id，不返回未经确认的正文。

目录与书架只查询当前 Branch 的 `branch_refs` 轻量字段并连接 `chapters` 身份列，不选择 `revisions.content`。打开章节时先从当前 Branch 的 `branch_refs` 取 revision_id，再按主键加载正文。上下文、导出、备份必须通过 `ChapterRepository` 分批读取，禁止重新把百万字正文长期装入根 JSON。

## 5. 迁移状态机

```mermaid
stateDiagram-v2
  [*] --> NOT_MIGRATED
  NOT_MIGRATED --> BACKUP_CREATED: 原始JSON备份写入且SHA-256复核
  NOT_MIGRATED --> FAILED_ROLLED_BACK: 备份创建或复核失败
  BACKUP_CREATED --> DUAL_WRITE_VALIDATING: SQLite全量导入事务成功
  DUAL_WRITE_VALIDATING --> DUAL_WRITE_VALIDATING: 保存并逐次校验
  DUAL_WRITE_VALIDATING --> SWITCHED_TO_SQLITE: 退出条件全部满足
  BACKUP_CREATED --> FAILED_ROLLED_BACK: 导入失败
  DUAL_WRITE_VALIDATING --> FAILED_ROLLED_BACK: 双写或校验失败
  FAILED_ROLLED_BACK --> BACKUP_CREATED: 明确重试且旧JSON再次备份
```

禁止跳过状态。每次迁移记录状态、备份路径/哈希、连续校验次数、全量校验哈希和错误摘要。

迁移步骤：

1. 校验现有 JSON schema、所有章节ID和历史结构。半损坏数据立即拒绝。
2. 使用 AtomicFile 创建独立、可读的完整 JSON 备份，关闭后重新读取并验证 SHA-256，才进入 `BACKUP_CREATED`。
3. 在单一 SQLite 事务中导入书、Branch 元数据、章节元数据、每份唯一历史正文 Revision、当前 Branch 和 Checkpoint 引用；请求记录导入 `request_runs`。事务失败不留下半套引用。
4. 全量比较当前 JSON 的每个 `(book, branch, chapter)` 与 SQLite 内容哈希。成功后进入 `DUAL_WRITE_VALIDATING`。
5. 双写期以 JSON 为旧版安全真相，正文保存先在 SQLite 事务创建 Revision/更新引用，再写 JSON，随后比较双方哈希。任何一步失败，恢复迁移前备份、隔离本次数据库并进入 `FAILED_ROLLED_BACK`。
6. 双写退出条件固定为：连续 **3** 次正文保存逐次校验通过；执行一次全库/全分支/Checkpoint哈希一致；`PRAGMA foreign_key_check` 无结果；数据库 `quick_check='ok'`；备份仍可读且SHA-256一致；没有未完成迁移事务。条件全部满足后在事务中进入 `SWITCHED_TO_SQLITE`，界面显示“章节存储迁移完成”。
7. 切换后停止写 JSON 正文。下一次成功保存 JSON 元数据时移除活动 `chapters[].text` 和 Branch/备份快照中的正文，只保留 revision_id 映射和迁移备份位置；原完整 JSON 备份保持只读。

双写不是长期模式。若用户没有产生3次正文保存，迁移器使用3次独立、无修改的校验轮次完成计数，不伪造 Revision。应用最多在3次成功启动/校验后退出双写；失败则回滚，不无限双写。

### 5.1 回滚与降级

- `SWITCHED_TO_SQLITE` 前失败：关闭数据库，恢复已验证 JSON 备份到 AtomicFile，重读并校验；失败数据库重命名隔离；记录 `FAILED_ROLLED_BACK`。若恢复也失败，进入只读保护，绝不覆盖原文件。
- `SWITCHED_TO_SQLITE` 后 SQLite 是唯一真相源。数据库打开、哈希或外键检查失败时进入只读恢复中心，可导出数据库/旧备份并尝试数据库备份恢复；禁止自动启用旧 JSON 正文。
- 迁移幂等：已存在的 revision_id/content_hash 和引用以确定性迁移键识别；重复执行先清理未切换的隔离数据库，再从已验证备份重建。`SWITCHED_TO_SQLITE` 重启只检查，不重新导入。

## 6. 引用检查与 GC

`isRevisionReferenced(revisionId)` 必须在同一数据库连接内依次检查 `branch_refs`、`checkpoint_refs`、`revision_external_refs`。任何表存在一行即返回 true。未来 Fact 通过 `revision_external_refs(owner_type='FACT', ...)` 登记，不要求0.8实现 Fact。

逻辑删除章节：标记 `chapters.deleted_at`，从目标 Branch 移除引用；其他 Branch/Checkpoint 仍可引用该章节 Revision。逻辑删除分支：标记 Branch `DELETED` 后移除其 `branch_refs`。每次移除引用后将“当前无任何引用”的 Revision 以 `INSERT OR IGNORE` 加入 `gc_candidates`。

物理回收仅由显式“永久清理无引用版本”调用：

1. 开始事务并重新执行引用检查，不能信任旧候选结果。
2. 强制抽查候选哈希；发现损坏则停止整批。
3. 仅删除仍无引用的 Revision；外键为 RESTRICT，竞态引用会使事务失败。
4. 删除对应候选记录，提交后按需执行 WAL checkpoint；不在前台自动 VACUUM。
5. 默认不自动物理回收；界面必须显示数量与预计空间，用户明确确认后执行。0.8至少提供 repository API、健康中心入口和测试。

## 7. Request 生命周期与 UNKNOWN

```mermaid
stateDiagram-v2
  [*] --> RUNNING: 用户明确发起且记录落盘
  RUNNING --> SUCCEEDED: 收到并保存完整结果
  RUNNING --> FAILED: 明确未发送或服务端明确失败
  RUNNING --> CANCELLED: 发送前取消或供应商确认取消
  RUNNING --> UNKNOWN: 超时/进程死亡/发送后连接中断
  UNKNOWN --> ABANDONED: 用户标记放弃
  UNKNOWN --> RUNNING: 用户手动重新发起（创建新记录）
```

UNKNOWN 表示供应商可能已处理和计费，但本地无可信最终结果。应用启动时把遗留 RUNNING 改为 UNKNOWN；请求发送后超时或网络断连也进入 UNKNOWN。发送前校验失败不创建运行记录，或记录为明确 FAILED。UNKNOWN 绝不自动重试。

手动重发必须由用户点击，创建新的 request_id，并以 `retry_of_request_id` 指向旧记录；旧记录状态不改。用户可将 UNKNOWN 标记为 ABANDONED。预留 `provider_request_id` 和 `queryProviderStatus(requestId)` 接口，0.8默认返回“不支持”。

请求中心按时间列出类型、状态、作品/章节、usage。详情只保存和显示 prompt 摘要、材料范围、输出短摘及错误摘要，不保存接口地址或密钥；完整正文不进入 `prompt_summary`。永久删除作品时请求记录保留审计元数据，但清空内容摘要并解除书/章节关联，除非用户在请求中心另行永久清理。

## 8. Repository 与事务边界

新增组件：

- `MoyeDatabase`：SQLiteOpenHelper、schema、事务和健康检查。
- `ChapterRepository`：章节元数据、Revision、Branch refs、Checkpoint refs、GC API；UI和上下文读取正文的唯一入口。
- `MigrationManager`：状态机、备份、导入、双写校验、切换与回滚。
- `SqlRequestJournal`：请求生命周期与列表；`RequestJournal` 保留为迁移适配层后退出。
- `StorageCoordinator`：依据迁移状态选择 legacy、dual-write 或 SQLite 路径；`SWITCHED_TO_SQLITE` 后不存在 legacy正文写入口。

Revision创建和Branch引用更新必须同事务。JSON元数据仍通过现有 `LibraryTransaction + AtomicFile`；跨 SQLite/JSON 没有真正两阶段提交，因此双写期任何不一致都触发整次迁移回滚，切换后章节正文操作只涉及 SQLite。

0.8不得把 SQLite Cursor 或数据库对象暴露给 UI；返回轻量 `ChapterMeta`、`RevisionRecord` 和分页列表。上下文组装器按需获取最近正文/命中章节，完成后释放字符串引用。

## 9. 标准数据集与 Benchmark

固定生成器：`tests/fixtures/generate_million_novel.java`（实现时提供），种子 `MOYE_080_20260917`，相同代码和参数必须生成相同 manifest SHA-256。

标准数据集：

- 1部作品，300个活动章节；每章3340个中文字符左右，当前正史正文总计 **1,002,000 ± 1,000** 字符。
- 1000个 Revision：300个初始版本，700个确定性局部改写版本；每个 Revision 均有不同的正确 SHA-256。
- 20个 Branch：1条当前正史、15条活动、4条剪枝；每条约300个 `branch_refs`，引用已有 Revision，不复制正文。
- 100个Checkpoint，500条设定/事实占位元数据（只用于测JSON元数据规模，不建立0.9 Fact表）。
- 200条请求记录，包含 SUCCEEDED/FAILED/CANCELLED/UNKNOWN/ABANDONED。
- 数据集 manifest 记录字符数、UTF-8字节数、表行数、各文件SHA-256。

### 9.1 基准设备与条件

本版指定实测基准设备：**vivo V2157A（iQOO Neo5 SE）、Android 14、1080×2400**，以当前可连接实机为准。验收时记录RAM/存储可用量、系统版本和构建号。目标中端机下限画像：8核64位CPU、6GB RAM、UFS 2.2级存储、Android 12–14。

测试前电量高于30%，关闭省电模式、屏幕录制和无关前台应用；每项预热5次，正式测量30次，报告 median、p95、max。时间使用 `SystemClock.elapsedRealtimeNanos()`；内存使用 `dumpsys meminfo cn.moye.app` 的 TOTAL PSS。数据库大小在 WAL checkpoint 后统计 db+wal+shm。

缓存定义：

- 冷启动：`am force-stop` 后启动，进程和SQLite连接均不存在；不声称清除了不可控的Linux页缓存。另记录重启手机后的首次结果一次。
- 冷切章：新进程首次打开该章节，应用内无正文缓存；报告OS页缓存未强制清除。
- 热切章：同进程已打开数据库且该章至少读取一次，再重复读取。
- 保存/建分支：同进程、数据库已打开；每次使用独立测试目标并回滚或重新装载fixture。

验收目标（基准设备，release-like debug关闭额外日志）：

| 场景 | 目标 |
|---|---:|
| 冷启动并打开作品目录 p95 | < 1500 ms |
| 冷切章正文加载 p95 | < 500 ms |
| 热切章正文加载 p95 | < 300 ms |
| 保存单章：新Revision+切引用 p95 | < 200 ms |
| 创建分支：浅拷贝约300条引用 p95 | < 100 ms |
| 目录查询300章 p95 | < 150 ms，且查询计划不读取content |
| 峰值 TOTAL PSS | < 256 MB |
| 数据库体积 | <= 全部Revision UTF-8正文与fixture元数据字节之和的1.5倍 |

若设备状态导致未达标，报告实测值、条件和瓶颈，不修改数字掩盖失败。指标只有绑定设备、数据集manifest及冷/热定义才有效。

## 10. 功能与工程验收

功能必须自动或手动跑通：旧库备份、成功迁移、重复迁移幂等、半损坏拒绝、导入失败回滚、双写失败回滚、切换后SQLite唯一读写；创建/编辑/切章/创建分支/切换/剪枝/恢复/Checkpoint；引用检查、逻辑删除、仅无引用Revision物理回收；UNKNOWN启动恢复、无自动重发、手动重发新建记录、标记放弃。

测试要求：原182项继续通过；新增至少覆盖 Revision触发器不可变、来源 Revision 同章约束、同事务引用切换、跨章节及跨作品错误引用拒绝、分支浅拷贝、引用与GC、迁移全部状态/非法跳转/幂等/回滚、哈希损坏、UNKNOWN不自动重发与手动重试审计。

工程要求：补齐 Gradle Wrapper；GitHub Actions 在 push、pull_request 和 workflow_dispatch 上运行 assembleDebug、lintDebug、testDebugUnitTest；用户可见字符串迁入 `strings.xml`，清理可修复的 SetTextI18n；适度拆分 MainActivity 的启动存储与请求生命周期，不改变其他业务。

交付物：debug APK、测试与Lint报告、本文最终规格、基准fixture/脚本与结果、迁移说明、CHANGELOG-0.8.0、README、PROJECT-STATUS、ROADMAP、完整工程ZIP和逐文件SHA-256。

## 11. 设计冻结检查

- [x] 表、字段、索引、约束
- [x] Revision / Branch 引用图与状态机
- [x] 迁移状态机、固定退出条件、失败回滚
- [x] Request生命周期与UNKNOWN
- [x] GC引用检查与物理回收规则
- [x] 可重复标准数据集
- [x] 指定实机、冷/热条件、量化功能与性能验收
- [x] 0.8范围外事项明确

实现阶段不得以“兼容旧代码”为由保留长期双写、原地修改Revision或把正文重新塞回Branch快照。

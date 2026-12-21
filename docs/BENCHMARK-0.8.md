# 墨页 0.8 存储基准

## 固定数据集

生成器：`tests/fixtures/GenerateMillionNovel.java`；种子：`MOYE_080_20260917`。

| 项目 | 数量 |
|---|---:|
| 章节 | 300 |
| 当前正文字符 | 1,002,000 |
| Revision | 1,000 |
| Revision 正文字符 | 3,340,000 |
| Branch | 20 |
| Checkpoint | 100 |
| Request Run | 200 |

2026-09-17 在 Windows/JDK 17 生成验证：`revisions.jsonl` 为 10,161,534 bytes，SHA-256 `f68957268a69942fec1009da4ac8f939848f337d668f7fcac118575c400e265d`。生成器还会在 `manifest.json` 写出全部输出文件的哈希，便于复跑核对。

## 目标设备与条件

基准设备固定为 vivo V2157A（Android 14，1080×2400，360dp）；同等对照画像为 2020–2022 年中端 Android、8 GB 内存、UFS 2.x。测试前关闭无关后台，电量不低于 30%，设备温度恢复到日常范围。

- 冷启动打开作品：每轮关闭 SQLite 连接，重新建连并读取 300 章目录和 1 章正文；系统页缓存未清，报告 30 轮中位数与 P95。
- 冷切章：关闭 SQLite 连接后首次按 Revision 主键读取；不能清除 Linux 页缓存，因此结果明确标作“连接冷、系统页缓存未清”。
- 热切章：同进程、同连接预热 5 次，再测 30 次。
- 保存、目录、浅拷贝分支：各 30 次，报告 P95。
- 内存：数据生成和操作结束后请求 GC，等待 120ms，再读取进程 total PSS。
- 数据库大小：执行 WAL checkpoint 后统计 db、wal、shm 总字节。

## 目标与结果

| 指标 | 0.8 目标 | vivo V2157A 实测 |
|---|---:|---:|
| 冷启动打开作品 | < 1500ms | P50 3ms / P95 3ms |
| 冷切章 P95 | < 500ms | < 1ms（毫秒计时显示 0） |
| 热切章 P95 | < 300ms | < 1ms（毫秒计时显示 0） |
| 保存单章 Revision P95 | < 200ms | 2ms |
| 创建分支（300 引用）P95 | < 100ms | 2ms |
| 峰值/稳态 total PSS | < 256MB | 41,679KB |
| 数据库/有效 Revision 正文 UTF-8 比例 | ≤ 1.5 | 1.218（12,554,240 / 10,309,264 bytes） |

debug APK 暴露仅调试版的 `cn.moye.app.StorageBenchmarkActivity`。它使用独立 `moye-benchmark.db`，不会读取或改写用户 `moye.db`；原始结果保存在 `docs/benchmark-vivo-v2157a-0.8.json`。本轮产生 1,030 个 Revision（固定样本 1,000 个，加 30 次保存测量），数据库 `quick_check=ok`、外键检查为空，目录查询 P95 为 1ms。

另用真实应用进程和已迁移的小型用户库执行 10 次 `am force-stop` + `am start -W`，Android 报告启动耗时中位数 390ms、P95 412ms。该结果用于启动链路对照，不替代上表的百万字标准数据集“打开作品”指标。

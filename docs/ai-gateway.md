# AI 网关：服务端持 Key、按人限额、前端零密钥

## 为什么这么做

100–200 人的律所共用一套模型 Key，Key 绝对不能落在浏览器里（任何人 F12 就能拿走，还可能被拿去刷量）。
所以调用链改成：浏览器 → 本系统后端 → 模型服务商。前端只知道「有个 /lv/ai/chat 接口」。

## 链路

```
浏览器（lv-env.js 的 callAI）
  → POST /dev-api/lv/ai/chat { module, system, prompt }      ← 带 RuoYi JWT
    → LvAiController.chat
      → LvAiService.chat(userId, module, system, prompt)
         · 限额：Redis 键 lv:ai:calls:{userId}:{yyyyMMdd}，默认 30 次/人/天（失败也计数）
         · 落库：lv_ai_call（module / input_chars / prompt_tokens / output_tokens / latency_ms / status）
         · 截断：正文 > lvheng.ai.max-chars（默认 20000 字）时截断并标 truncated
         → https://ark.cn-beijing.volces.com/api/v3/chat/completions
```

## 配置（`application.yml`）

```yaml
lvheng:
  ai:
    api-key: ${HUOSHAN_API_KEY:}     # 生产用环境变量，不要写进代码库
    base-url: https://ark.cn-beijing.volces.com/api/v3
    model: deepseek-v4-1-flash-261017
    daily-calls: 30                  # 每人每天
    max-chars: 20000                 # 单次送审正文上限
    timeout-seconds: 240             # 单次调用超时（审查类长回答实测 60–95 秒）
    retry: false                     # 长回答不重试（重试=再等一个超时）
```

启动脚本 `D:\律衡\tools\start-backend.ps1` 会从 DSH 凭据库读 `HUOSHAN_API_KEY` 注入环境变量后启动 java，
所以本机开发不用手动 export；生产环境应由服务管理器注入。

## 前端怎么用

`public/lvheng/js/lv-env.js` 末尾「服务端 AI 网关接入」段覆盖了旧的「手动模式」实现：

| 函数 | 行为 |
|---|---|
| `loadAISettings()` | 恒返回 `{base:'/dev-api/lv/ai', key:'server-side', model:'…'}`（review.js 用它判断「已配置」） |
| `callAI(prompt, onChunk)` | `POST /lv/ai/chat`，带 JWT；每 4 秒用 `onChunk` 推进「已等待 N 秒」，避免用户以为卡死 |
| `openAISettings()` | 弹「配额」：模型、今日已用、每人上限、剩余（读 `GET /lv/ai/quota`） |

送审前脱敏（`maskSensitiveText`）仍生效：身份证号 / 手机号 / 银行卡号 / 邮箱 → 占位符，本机原文不动。
「复制审查提示词」走同一个 `buildReviewPrompt`，所以复制出去的文本也是脱敏后的。

## 实测数据（2026-11-18）

| 场景 | 耗时 | 输入 token | 输出 token |
|---|---|---|---|
| 自检「只回答两个字：可以」 | 1.2 s | 35 | 30 |
| 860 字合同片段，要求「收到」 | 1.3 s | 585 | 50 |
| 真实审查提示词（最多 12 项） | 64.0 s | 316 | 9397 |
| 真实审查（示例合同，最多 8 项） | 81–91 s | 1107–1119 | 10998–12058 |

**结论：慢在模型侧（推理型模型，输出上万 token），不在本系统。** 所以：
1. 超时给到 240 秒，且默认不重试（否则超时=再等 90 秒，用户体感更差）；
2. 前端每 4 秒推一次「已等待 N 秒」，可随时点「停止」；
3. 提示词从「最多 12 项」改为「最多 8 项，只写最要命的几条，不要凑数」；
4. 要更快可把 `model` 换成非推理小模型（如 `deepseek-v3` 系列），代价是结论质量下降——演示用真模型、批量用便宜模型是常见做法。

## 边界（写在页面上也写在这里）

- 只发合同条款正文，不发本机文件路径、不发历史记录、不发案件台账；
- 每人 30 次/天是硬上限，用完自动降级为「复制提示词手动模式」，规则引擎与语义层不受影响；
- 模型结论会做「原文定位」再合并：`quote` 能在原文里找到才给高亮位置，找不到就只列在「AI 深审」标签页里，不会污染「风险明细」的条款定位。

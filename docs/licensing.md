# 律衡软件授权（License）说明

本文档面向实施/运维与销售，说明律衡（lvheng）系统的授权模型、机器码、授权文件格式、
生成与导入流程、席位口径，以及当前实现的已知限制。

配套文件：

| 文件 | 用途 |
| --- | --- |
| `ruoyi/ruoyi-admin/src/main/java/com/ruoyi/lvheng/domain/LvLicense.java` | 授权记录实体（表 `lv_license`） |
| `ruoyi/ruoyi-admin/src/main/java/com/ruoyi/lvheng/mapper/LvLicenseMapper.java` | 读写 `lv_license`、统计启用账号数 |
| `ruoyi/ruoyi-admin/src/main/java/com/ruoyi/lvheng/service/LvLicenseService.java` | 机器码、签名校验、试用计时、状态计算 |
| `ruoyi/ruoyi-admin/src/main/java/com/ruoyi/lvheng/controller/LvLicenseController.java` | `/lv/license` 接口 |
| `ruoyi/ruoyi-admin/src/main/java/com/ruoyi/lvheng/config/LvLicenseGuardInterceptor.java` | 只读模式 / 席位护栏 |
| `ruoyi/ruoyi-admin/src/main/java/com/ruoyi/lvheng/config/LvWebConfig.java` | 拦截器注册 |
| `tools/sql/lv_license.sql` | 建表脚本 |
| `tools/license/keygen.py` | 授权文件生成/校验工具（Python 3.12，纯标准库） |

---

## 1. 授权模型

系统始终处于以下三种状态之一，状态由 `GET /lv/license` 返回的 `mode` 字段给出。

| mode | 触发条件 | `readonly` | 席位上限 | 说明 |
| --- | --- | --- | --- | --- |
| `trial` | 未导入授权文件，且试用未满 30 天 | `false` | 3 | 首次访问自动开始计时，功能全开但只能建 3 个启用账号 |
| `licensed` | 已导入授权，且 `expire` 不早于今天 | `false` | 授权文件里的 `seats` | 正式授权 |
| `expired` | 试用满 30 天仍未导入授权，**或**已导入的授权已过期 | `true` | 授权文件里的 `seats`（无授权则为 3） | 系统进入只读：可查看、可导出，不能新增/修改 |

要点：

- **过期不锁死数据**。只读模式下 `GET`/`HEAD`/`OPTIONS` 一律放行，导出类接口（如 `/system/user/export`、
  律衡各模块的导出）因此仍然可用；写操作被拦在拦截器里，返回 HTTP 200 + `code=403`。
- **试用期到期不会自动删除数据**，也不影响已存在的账号，只是不能再新增/修改。
- 试用起始时间写在 `sys_config`（`config_key = 'lv.license.trial_start'`），值是 `yyyy-MM-dd HH:mm:ss`。
  **首次查询授权状态时若该记录不存在，就写入当前时间**，因此「装好就开始计时」。
  想重置试用：删除该 `sys_config` 行（或清空 `lv_license` 表并删该行），刷新页面即重新计时。
- 导入的新授权总是覆盖旧授权（`lv_license` 只有 id=1 一行）。

---

## 2. 机器码

### 2.1 算法

机器码输入串由三段用 `|` 连接：

```
主机名(小写) | 所有非回环网卡 MAC(大写十六进制、无分隔符、排序后逗号连接) | PROCESSOR_IDENTIFIER 环境变量(没有则空串)
```

然后：

```
机器码 = 大写十六进制 SHA-256(输入串) 的前 16 位，每 4 位插一个连字符
```

例：`ABCD-EFGH-IJKL-MNOP`。

### 2.2 为什么会有「候选集合」

服务器常有多块网卡（物理 + VMware/Hyper-V/虚拟网卡），插拔网线、启用禁用网卡、更换虚拟机都会让
「全部 MAC 排序拼接」的结果变化。为了让授权不至于因为多一块虚拟网卡就失效，服务端会算出
**N+1 个候选机器码**：

1. 每个单独 MAC 各算一个（N 个）；
2. 所有 MAC 排序拼接后算一个（1 个）。

授权文件里的 `machine` **命中任意一个候选**即视为匹配。所以签授权时拿 `GET /lv/license/machine`
返回的 `candidates` 里任意一个都能用，推荐直接用返回的 `machine`。

### 2.3 站点授权

`machine` 写成 `"*"` 表示**不绑定机器**：任何机器导入后都有效。适用于所内统一部署、后续可能换服务器、
或客户自己装机的场景。代价是文件可被复制到其他机器，通常配合合同约束使用。

### 2.4 取机器码

管理员登录后：

```
GET /lv/license/machine
→ { "machine": "ABCD-EFGH-IJKL-MNOP", "candidates": ["ABCD-...", "..."] }
```

`machine` 就是当前这台机器「最常用」的候选（客户端申请授权时抄这个即可）。
换机器/迁移服务器后机器码会变，需要重新签发授权文件。

---

## 3. 授权文件（`.lic`）格式

`.lic` 是一个 **UTF-8 编码的 JSON 对象**（无 BOM，单行或多行均可），内容示例：

```json
{"v":1,"customer":"浙江某某律师事务所","machine":"ABCD-EFGH-IJKL-MNOP","seats":30,"edition":"enterprise","issued":"2026-11-19","expire":"2027-11-19","features":["contract","approval","client"],"sig":"3f0c...9a"}
```

### 3.1 字段表

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `v` | int | 是 | 格式版本，当前只能是 `1` |
| `customer` | string | 是 | 客户名称（律所名），用于页面展示与对账 |
| `machine` | string | 是 | 机器码 `XXXX-XXXX-XXXX-XXXX`，或 `"*"` 表示站点授权 |
| `seats` | int | 是 | 席位上限（同时启用的账号数），正整数 |
| `edition` | string | 是 | 版本标识，如 `enterprise` / `standard` / `basic` |
| `issued` | string | 是 | 签发日期 `yyyy-MM-dd` |
| `expire` | string | 是 | 到期日期 `yyyy-MM-dd`（含当天，当天仍有效） |
| `features` | string[] | 是（可为空数组） | 功能点标识，页面展示用；空数组写作 `[]` |
| `sig` | string | 是 | 签名，小写十六进制 64 字符 |

### 3.2 签名

```
签名串 = v | customer | machine | seats | edition | issued | expire | features
sig    = HMAC-SHA256(签名串, SECRET)  的小写十六进制
```

- `features` 用英文逗号连接，空数组时该段为空串；因此签名串 **末尾会有一个 `|`** 前是 expire，其后为空。
- `seats` 用十进制字符串（`30` 而不是 `30.0`）。
- `SECRET` 当前值：`${LVHENG_LICENSE_SECRET}`，定义在 `LvLicenseService` 与 `keygen.py` 两处，
  **必须完全一致**；改任何一处，已发出的全部授权立即失效。

### 3.3 校验顺序与失败提示

导入时按顺序校验，任一失败即拒绝，并把下面这句中文提示给到界面：

| 顺序 | 校验 | 失败提示 |
| --- | --- | --- |
| 1 | 能解析成 JSON、字段齐全、`seats` 为正整数 | 授权文件格式不对 |
| 2 | `v == 1` | 授权文件格式不对 |
| 3 | 签名一致 | 授权文件签名不对，可能被改过 |
| 4 | `machine` 命中本机候选，或为 `*` | 这份授权不是给这台机器的（本机机器码 XXXX） |
| 5 | `expire` 不早于今天 | 授权已于 YYYY-MM-DD 到期 |

---

## 4. 生成授权文件

工具：`D:\律衡\tools\license\keygen.py`（Python 3.12，只用标准库，无需 pip 安装）。

### 4.1 绑定机器（推荐）

```bash
python tools/license/keygen.py ^
  --customer "浙江某某律师事务所" ^
  --machine ABCD-EFGH-IJKL-MNOP ^
  --seats 30 ^
  --edition enterprise ^
  --expire 2027-11-19 ^
  --features contract,approval,client ^
  --out 浙江某某律师事务所-2027.lic
```

PowerShell / Git Bash 里把 `^` 换成反引号或 `\`，或整行写一行。

- 不带 `--out` 时直接把 JSON 打到屏幕，可复制粘贴发给客户手工创建 `.lic`；
- 带 `--out` 时写入 **UTF-8 无 BOM** 文件；
- `--issued` 默认今天，一般不用传；
- 若 `--expire` 已经早于今天，会打印警告（导入后立即只读）。

### 4.2 站点授权（不绑机器）

```bash
python tools/license/keygen.py --customer "某某律所（所内站点授权）" ^
  --machine "*" --seats 50 --edition enterprise ^
  --expire 2027-12-31 --features contract,approval,client,presence ^
  --out site.lic
```

### 4.3 校验已生成的授权文件

```bash
python tools/license/keygen.py --check 浙江某某律师事务所-2027.lic
```

输出客户、机器码、席位、签发/到期、签名是否正确、剩余天数，并以「授权文件有效 / 无效」结尾；
**有效退出码 0，无效退出码 1**，可以接进脚本。

### 4.4 查看本机机器码（开发自测）

```bash
python tools/license/keygen.py --machine-code
```

注意：Python 只能取到一块网卡的 MAC（`uuid.getnode()`），多网卡/虚拟机上可能与本系统
`GET /lv/license/machine` 的「合算机器码」不同，但一定落在候选集合里。
**正式签发以 `/lv/license/machine` 返回的 `machine` 为准。**

---

## 5. 导入 / 移除授权

### 5.1 页面流程（建议）

1. 客户登录后在「授权」页看到本机机器码和当前状态（试用剩余天数 / 已过期）；
2. 客户把机器码发给销售，销售用 `keygen.py` 生成 `.lic` 发回；
3. 管理员在「授权」页粘贴 `.lic` 全文（或上传文件读出文本）并提交；
4. 校验通过即生效，页面刷新后 `mode` 变成 `licensed`，显示客户名、席位、到期日。

### 5.2 接口

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| `GET` | `/lv/license` | 任何登录用户 | 返回当前授权状态（见下） |
| `GET` | `/lv/license/machine` | 任何登录用户 | 返回本机 `machine` 与 `candidates` |
| `POST` | `/lv/license/import` | 仅管理员 | body `{"text":"<.lic 全文>"}`，校验通过则写入并返回新状态；同时记审计 `license.import` |
| `DELETE` | `/lv/license` | 仅管理员 | 清空授权、回到试用（试用已满则只读），记审计 `license.remove` |

状态响应字段：

```json
{
  "mode": "licensed",
  "customer": "浙江某某律师事务所",
  "edition": "enterprise",
  "seats": 30,
  "used": 12,
  "expire": "2027-11-19",
  "daysLeft": 365,
  "machine": "ABCD-EFGH-IJKL-MNOP",
  "features": ["contract", "approval", "client"],
  "trialStart": "2026-11-01 09:30:00",
  "trialDaysLeft": 0,
  "readonly": false,
  "message": "授权有效，剩余 365 天"
}
```

### 5.3 手工导入（无界面时）

```sql
-- 先跑建表脚本
source tools/sql/lv_license.sql;
-- 再把 .lic 的每个字段填进 lv_license（id 固定为 1）
```

实际更省事的方式是直接调接口（需管理员 token）：

```bash
curl -X POST http://127.0.0.1:8080/lv/license/import ^
  -H "Authorization: Bearer <token>" -H "Content-Type: application/json" ^
  -d "{\"text\":\"<把 .lic 全文塞进来，注意转义引号>\"}"
```

注意 `POST /lv/license/import` 与 `DELETE /lv/license` 已在拦截器里**特意放行**，
所以即使系统已过期只读，管理员仍能导入新授权恢复；万一接口不可用，也保留数据库直连手段兜底
（把 `lv_license` 的 `expire` 改到未来，或删该行回到试用）。

---

## 6. 席位计算口径

- **已用席位 `used`** = `SELECT COUNT(*) FROM sys_user WHERE del_flag = '0' AND status = '0'`
  —— 即「未删除且已启用」的账号数，管理员账号也计入。
- **上限**：`licensed` 用授权文件里的 `seats`；`trial` 固定 3；`expired` 用授权文件里的 `seats`
  （没有授权文件则为 3），但此时已只读，本来也不能新增账号。
- **拦截位置**：
  - `LvLicenseGuardInterceptor`（新增 / 启用）：
    - `POST /system/user`（新增用户）：`used >= seats` 时拒绝；
    - `PUT /system/user` 与 `PUT /system/user/changeStatus`（启用开关）：仅当请求体把 `status` 改成 `'0'`、
      目标账号当前并未启用、且 `used >= seats` 时拒绝。已经启用的账号再保存不算新占席位。
      **admin（userId=1 或用户名 admin）启用自己不拦**，避免席位满了以后没有人能把管理员打开。
    - 其它写操作不拦，避免误伤。
  - `LvLoginAdmission`（登录，密码校验通过、发 token 之前）：
    启用账号按 `user_id` 升序排名，名次大于 `seats` 的账号拒绝登录，提示
    「授权席位已满（已用 N / 上限 M）。当前账号不在可登录席位内，无法登录。……」。
    **admin 不参与名次淘汰**，席位统计异常时也不会被关在外面。
    演示库里 admin、ry、lawyer01 占前 3 席，第 4 个（lawyer02）起登录会被拒。
- 新增 / 启用被拒返回 HTTP 200 + `{"code":403,"msg":"授权席位已满（已用 N / 上限 M），请先停用不用的账号或导入新授权。"}`。
  登录被拒走若依业务异常（`code=500`），登录页以错误提示弹出上面那句中文。
- 因此**「停用」比「删除」更划算**：停用即立刻释放席位，历史数据与关联关系都保留。
  停用后名次会前移，原先被拦下的账号可以再登录。
- 批量导入用户（`/system/user/importData`）走的是另一个入口，当前**不拦**席位（导入前请自行核对）；
  导入完成后 `used` 会真实反映，若已超限，后续新增用户会被拦，超出席位的账号登录也会被拒。

---

## 7. 只读模式拦截范围

拦截器注册在 `/lv/**` 与 `/system/user`、`/system/user/**`：

- 放行：`GET`、`HEAD`、`OPTIONS`；
- 额外放行：路径以 `/export`、`/exportData`、`/download` 结尾的请求（若依的导出大多是
  `POST /xxx/export`，如 `/system/user/export`），保证只读模式下「数据仍可导出、查看」这句提示为真；
- 额外放行：授权管理接口本身（`POST /lv/license/import`、`DELETE /lv/license`），
  否则授权到期后连新授权都导不进去，只能改库；
- 拦截：其余 `POST`/`PUT`/`DELETE`/`PATCH`，返回 HTTP 200 + `{"code":403,"msg":"授权已到期，系统进入只读模式（数据仍可导出、查看）。请联系管理员导入新的授权文件。"}`。
- 只读请求不查库、不读 body，不影响性能。

---

## 8. 已知限制

1. **对称密钥**。`SECRET` 同时存在于后端 class 与 `keygen.py`，能反编译 jar 的人可以自己造授权。
   当前定位是「防误用 + 合同约束」，不是强防破解。正式对外售卖建议改成 **RSA/Ed25519 非对称签名**
   （私钥只在销售侧 `keygen`，后端只存公钥），并把 keygen 拆成不放给客户的内网工具。
2. **到期靠本机时间**。用户把系统时间改回去即可延寿，如需严格可增加「上次运行时间只增不减」落库检查。
3. **机器码会变**。换网卡、改主机名、容器化重建都会导致机器码变化；多网卡场景已用候选集合兜底，
   但仍建议对可能迁移的客户直接发站点授权（`machine: "*"`）。
4. **席位在登录和新增/启用入口上是硬限制**。直接改 `sys_user` 仍可能把启用人数撑过上限，但多出来的账号（admin 除外）登录会被拒。批量导入接口当前不预检席位。
5. **无在线激活/回收**。离线 `.lic` 文件，无法远程吊销；换发靠发新文件覆盖。
6. **单租户单授权**。`lv_license` 只有 id=1 一行，不支持一个部署内多客户。

---

## 9. 建议套餐

| 套餐 | 建议席位 `seats` | `edition` | `features` | 适用 |
| --- | --- | --- | --- | --- |
| 基础版（20 席） | 20 | `basic` | `contract,approval` | 10~15 人小所，合同审查 + 审批 |
| 标准版（30 席） | 30 | `standard` | `contract,approval,client` | 20~30 人所，加客户与案件管理 |
| 专业版（50 席） | 50 | `enterprise` | `contract,approval,client,presence` | 30~50 人所，全模块 |

说明：

- 席位按「启用账号数」卖，建议留 10%~20% 余量（离职换人不至于卡住），上表已按此放宽。
- 期限建议 1 年一签，`expire` 设为合同到期日，续费时换发新文件即可，历史数据不受影响。
- `features` 目前仅用于展示与后续扩展，**不做功能级硬开关**；若要按功能售卖，需在拦截器或接口层加判断。

---

## 10. 快速自检清单（实施时）

```bash
# 1. 生成一份样例并校验
python tools/license/keygen.py --customer "自测律所" --machine "*" --seats 30 \
  --edition enterprise --expire 2027-11-19 --features contract --out /tmp/t.lic
python tools/license/keygen.py --check /tmp/t.lic     # 期望：结论 有效，退出码 0

# 2. 改一个字符后再校验，签名必须报错
python tools/license/keygen.py --check 被改过的.lic    # 期望：签名 不正确，退出码 1

# 3. 建表
mysql -u root -p ruoyi < tools/sql/lv_license.sql

# 4. 启动后端，管理员登录后
curl http://127.0.0.1:8080/lv/license -H "Authorization: Bearer <token>"   # mode=trial
curl http://127.0.0.1:8080/lv/license/machine -H "Authorization: Bearer <token>"
```

# 数据库迁移记录（MIGRATIONS）

> 律衡 RuoYi 平台 lvheng 库的变更登记。新增变更必须在此登记，按序号顺序执行，禁止跳号/乱序。
> 每个 SQL 必须幂等（可重复执行）。回滚方式：软删除表用 del_flag 还原；物理删表需从备份恢复。

## 迁移清单（按执行顺序）

| 序号 | 文件名 | 内容 | 状态 |
|---|---|---|---|
| 1 | tools/sql/ry_20261117.sql + quartz.sql | RuoYi 原生系统表（30 张） | 已执行 |
| 2 | tools/sql/lv_business_tables.sql | 17 张业务表（合同/案件/文书/法条/历史等） | 已执行 |
| 3 | tools/sql/lv_law_data.sql | 法条数据 1504 部 / 56082 条 | 已执行 |
| 4 | tools/sql/lv_init_users.sql | 初始用户（admin/ry/lawyer01/lawyer02/assist01/firmadmin） | 已执行 |
| 5 | tools/sql/lv_init_users_viewer.sql | 只读演示账号 viewer01 | 已执行 |
| 6 | tools/sql/lv_menus.sql | 基础菜单 3000-3142 | 已执行 |
| 7 | tools/sql/lv_menus_roles.sql | 角色菜单授权（2100-2103） | 已执行 |
| 8 | tools/sql/lv_menus_patch.sql ~ patch9.sql | 菜单补丁 1-9（审批/期限/成员/客户等） | 已执行 |
| 9 | tools/sql/lv_menus_order.sql | 一级菜单排序 | 已执行 |
| 10 | tools/sql/lv_org_finance.sql | 部门负责人 + finance 角色 2104 | 已执行 |
| 11 | tools/sql/lv_presence.sql | 成员状态表 | 已执行 |
| 12 | tools/sql/lv_approval.sql | 审批中心（4 表 + 18 类型） | 已执行 |
| 13 | tools/sql/lv_delegate.sql | 代理审批（表 + acted_by 列） | 已执行 |
| 14 | tools/sql/lv_seal_use.sql | 用印台账表 + 菜单 3307 | 已执行 |
| 15 | tools/sql/lv_client.sql | 客户管理表 + 菜单 3400/3401 | 已执行 |
| 16 | （已删除）tools/sql/lv_license.sql | 旧的软件授权表，不再使用 | 已退役 |
| 17 | （已删除）tools/sql/lv_license_menu.sql | 旧的授权菜单，不再使用 | 已退役 |
| 18 | tools/sql/lv_soft_delete_docno_org.sql | 软删除 del_flag(16 表) + 法条 doc_no + org_id 预留(8 表) | 已执行 |
| 19 | tools/sql/lv_menus_patch10.sql | 隐藏菜单 111 数据监控（Druid），只改 visible | 待执行 |
| 20 | tools/sql/lv_menus_patch11.sql | 隐藏菜单 3141 案例与类案占位页，只改 visible | 待执行 |
| 21 | tools/sql/lv_case_ledger.sql | 案件大类/细分/负责律师/当事人；客户等级加宽；客户迁入委托人；停用客户与成员菜单；案件台账升为一级菜单 | 待执行 |
| 22 | tools/sql/lv_license_remove.sql | 删除旧的软件授权表、菜单和配置 | 待执行 |

## 18 号迁移明细（2026-11-20 阶段二 D1）

- **软删除 del_flag**（16 张文档型业务表）：lv_contract / lv_case / lv_case_analysis / lv_caselaw_query / lv_document / lv_history / lv_template / lv_review_result / lv_review_rule / lv_version_compare / lv_deadline / lv_seal_use / lv_approval / lv_approval_node / lv_approval_cc / lv_approval_delegate。
- **物理删保持**（2 张）：lv_batch_job（批处理）/ lv_presence（成员状态）。旧的 `lv_license` 表由 22 号迁移删除。
- **法条 doc_no**：lv_law 加 doc_no varchar(64)。
- **org_id 预留**（8 张核心表）：lv_contract / lv_case / lv_document / lv_history / lv_template / lv_client / lv_review_rule / lv_approval。

## 21 号迁移明细（案件台账）

- **lv_client.level**：`CHAR(1)` 改为 `VARCHAR(32)`。原列存不下「普通」，保存会报数据过长。
- **lv_case** 增列：`case_category`（民事/刑事）、`case_subtype`、`case_subtype_path`、`case_type_custom`、`lawyer_id`、`client_party_copied`。`case_type` 加宽到 `VARCHAR(200)`，旧短码保留。
- **lv_case_party**：委托人 / 对方当事人 / 第三人。`level VARCHAR(32)`，迁入时原样抄客户等级。
- 关联客户只抄一次（`client_party_copied`），重复执行不插重行，也不会把用户后来删掉的当事人加回来。
- 旧短码（sale/loan/…）回填为民事及对应细分。
- 菜单 3200/3210（成员）、3400/3401（客户）改为 `visible=1` 且 `status=1`，路由不再下发。表和菜单行都不删。系统管理及其用户、角色不动。
- 3101「案件台账」改为一级菜单：`parent_id=0`、`order_num=0`（排在首页下面）、`path=lv/case/list`。RuoYi 对一级菜单类型 C 包一层 Layout，地址仍是 `/lv/case/list`。原目录 3100 停用。

## 注意事项

- 软删除表已把 mapper 的 @Delete 改为 @Update del_flag=1，@Select 补 del_flag=0 过滤。
- 回滚：软删除数据执行 UPDATE 表 SET del_flag=0 即恢复；物理删需从每日备份（data/backup）恢复。

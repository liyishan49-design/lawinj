-- =====================================================================
-- V1__13_clean_demo_dept.sql
-- 清理若依默认演示组织架构（若依科技 dept_id=100 及其全部分/子部门），
-- 并把保留的组织根节点统一命名为「所内成员」，下挂合伙人 / 诉讼部 / 非诉部 / 行政部。
-- 幂等：可重复执行；不破坏 admin 账号（仅迁移其 dept_id）。
-- 执行：tools\migrate-v1.ps1 会自动登记到 lv_schema_migration。
-- =====================================================================

-- 1. 定位原「律衡律师事务所」（或已改名的「所内成员」）节点 ID
SET @firm_dept_id = (
  SELECT dept_id FROM sys_dept
  WHERE dept_name IN ('律衡律师事务所', '所内成员')
  ORDER BY dept_id ASC LIMIT 1
);

-- 2. 将其设为顶级根节点并统一更名为「所内成员」
UPDATE sys_dept
SET dept_name = '所内成员',
    parent_id = 0,
    ancestors = '0',
    order_num = 1
WHERE dept_id = @firm_dept_id;

-- 3. 确保下属「合伙人、诉讼部、非诉部、行政部」直接归属「所内成员」
UPDATE sys_dept
SET parent_id = @firm_dept_id,
    ancestors = CONCAT('0,', @firm_dept_id)
WHERE dept_name IN ('合伙人', '诉讼部', '非诉部', '行政部')
  AND @firm_dept_id IS NOT NULL;

-- 4. 将原本归属「若依科技」(dept_id=100) 及其子部门的用户（含 admin）迁移到「所内成员」
UPDATE sys_user
SET dept_id = @firm_dept_id
WHERE @firm_dept_id IS NOT NULL
  AND (dept_id = 100 OR dept_id IN (
    SELECT dept_id FROM (
      SELECT dept_id FROM sys_dept WHERE FIND_IN_SET(100, ancestors)
    ) AS tmp
  ));

-- 5. 清理角色部门关联及「若依科技」演示组织架构
DELETE FROM sys_role_dept
WHERE dept_id = 100 OR dept_id IN (
  SELECT dept_id FROM (
    SELECT dept_id FROM sys_dept WHERE FIND_IN_SET(100, ancestors)
  ) AS tmp
);

DELETE FROM sys_dept WHERE FIND_IN_SET(100, ancestors);
DELETE FROM sys_dept WHERE dept_id = 100 OR dept_name = '若依科技';

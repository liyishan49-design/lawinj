-- Drop leftover software-license rows from earlier installs.
-- Idempotent. LawinJ is free software and does not read a license file.

DELETE rm FROM sys_role_menu rm
INNER JOIN sys_menu m ON m.menu_id = rm.menu_id
WHERE m.component = 'system/license/index'
   OR m.perms = 'system:license:view'
   OR (m.parent_id = 1 AND m.path = 'license' AND m.menu_name = '授权信息');

DELETE FROM sys_menu
WHERE component = 'system/license/index'
   OR perms = 'system:license:view'
   OR (parent_id = 1 AND path = 'license' AND menu_name = '授权信息');

DELETE FROM sys_config WHERE config_key = 'lv.license.trial_start';

DROP TABLE IF EXISTS lv_license;

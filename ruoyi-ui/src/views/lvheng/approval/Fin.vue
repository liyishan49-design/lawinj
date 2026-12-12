<template>
  <group-page
    group-code="fin"
    page-title="财务审批"
    en-name="FINANCE APPROVAL"
    intro="报销、采购、开票、收款与付款五类单据，金额超过 5000 元会自动加一道财务复核节点。"
  />
</template>

<script>
import GroupPage from './GroupPage.vue'

/** 财务审批：费用报销 / 采购申请 / 开票申请 / 收款认领 / 付款申请（金额>5000 追加财务复核）。 */
export default {
  name: 'LvApprovalFin',
  components: { GroupPage }
}
</script>

<style lang="scss" scoped>
/* 本页只负责把分组编码与文案传给 GroupPage，具体样式集中在 GroupPage.vue；
   这里仅统一页头说明的行宽，保证三张分组页读起来一致。 */
.lv-approval-group ::v-deep .lv-page-sub {
  max-width: 760px;
}
</style>

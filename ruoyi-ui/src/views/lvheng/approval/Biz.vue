<template>
  <group-page
    group-code="biz"
    page-title="业务审批"
    en-name="BUSINESS APPROVAL"
    intro="立案、利冲、用印、公函、委托合同、结案与超期说明的审批都从业务口走，通过后自动落到对应案件。"
  />
</template>

<script>
import GroupPage from './GroupPage.vue'

/** 业务审批：立案立项 / 利益冲突复核 / 用印 / 公函 / 委托合同 / 结案归档 / 案件超期说明。 */
export default {
  name: 'LvApprovalBiz',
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

<template>
  <div class="navbar" :class="'nav' + navType">
    <!-- 中段（弹性）：全局命令搜索 -->
    <button
      v-if="device!=='mobile'"
      class="lv-cmd-trigger lv-cmd-center"
      type="button"
      title="快速跳转（Ctrl + K）"
      @click="openCommand"
    >
      <span class="lv-cmd-ask">搜索 / 跳转</span>
      <span class="lv-kbd">Ctrl K</span>
    </button>

    <!-- 右段（固定宽度，永不压缩）：案件上下文 + 答复库 + 用户区 -->
    <div class="lv-navbar-right">
      <lv-current-case-select v-if="device!=='mobile'" class="lv-navbar-case" />

      <el-tooltip content="最高法实务答复库 (Ctrl+J)" effect="dark" placement="bottom">
        <button class="lv-kb-trigger" type="button" @click="openKb">
          <i class="el-icon-search" />
          <span class="lv-kb-trigger__full">最高法实务答复库</span>
          <span class="lv-kb-trigger__short">实务答复库</span>
        </button>
      </el-tooltip>
    </div>

    <breadcrumb v-if="navType == 1" id="breadcrumb-container" class="breadcrumb-container" />
    <top-nav v-if="navType == 2" id="topmenu-container" class="topmenu-container" />
    <template v-if="navType == 3">
      <logo v-show="showLogo" :collapse="false"></logo>
      <top-bar id="topbar-container" class="topbar-container" />
    </template>
    <div class="right-menu">
      <template v-if="device!=='mobile'">

        <search id="header-search" class="right-menu-item" />

        <screenfull id="screenfull" class="right-menu-item hover-effect" />

        <el-tooltip content="布局大小" effect="dark" placement="bottom">
          <size-select id="size-select" class="right-menu-item hover-effect" />
        </el-tooltip>

        <el-tooltip content="消息通知" effect="dark" placement="bottom">
          <header-notice id="header-notice" class="right-menu-item hover-effect" />
        </el-tooltip>

      </template>

      <span v-if="device!=='mobile'" class="lv-navbar-mark">LawinJ</span>

      <el-dropdown class="avatar-container right-menu-item hover-effect" trigger="hover">
        <div class="avatar-wrapper">
          <img :src="avatar" class="user-avatar">
          <span class="lv-user-meta">
            <span class="user-nickname">{{ nickName }}</span>
            <span class="lv-user-role">{{ roleLabel }}</span>
          </span>
        </div>
        <el-dropdown-menu slot="dropdown">
          <router-link to="/user/profile">
            <el-dropdown-item>个人中心</el-dropdown-item>
          </router-link>
          <el-dropdown-item @click.native="setLayout" v-if="setting">
            <span>布局设置</span>
          </el-dropdown-item>
          <el-dropdown-item @click.native="lockScreen">
            <span>锁定屏幕</span>
          </el-dropdown-item>
          <el-dropdown-item divided @click.native="logout">
            <span>退出登录</span>
          </el-dropdown-item>
        </el-dropdown-menu>
      </el-dropdown>
    </div>
  </div>
</template>

<script>
import { mapGetters } from 'vuex'
import Breadcrumb from '@/components/Breadcrumb'
import LvCurrentCaseSelect from '@/lvheng/workbench/CurrentCaseSelect'
import { useWorkbenchStore } from '@/store/pinia/workbench'
import { useCurrentCaseStore } from '@/store/pinia/currentCase'
import { currentSelectionText } from '@/lvheng/workbench/nativeInsert'
import TopNav from './TopNav'
import TopBar from './TopBar'
import Logo from './Sidebar/Logo'
import Hamburger from '@/components/Hamburger'
import Screenfull from '@/components/Screenfull'
import SizeSelect from '@/components/SizeSelect'
import Search from '@/components/HeaderSearch'
import HeaderNotice from './HeaderNotice'

export default {
  components: {
    Breadcrumb,
    Logo,
    TopNav,
    TopBar,
    Hamburger,
    Screenfull,
    SizeSelect,
    Search,
    HeaderNotice,
    LvCurrentCaseSelect
  },
  computed: {
    ...mapGetters([
      'sidebar',
      'avatar',
      'device',
      'nickName',
      'roles'
    ]),
    roleLabel() {
      const map = {
        admin: '超级管理员',
        firmAdmin: '所主任',
        lawyer: '律师',
        assistant: '律师助理',
        viewer: '只读账号',
        finance: '财务复核',
        common: '普通用户'
      }
      const list = this.roles || []
      for (let i = 0; i < list.length; i++) {
        if (map[list[i]]) return map[list[i]]
      }
      return list.length ? list[0] : '成员'
    },
    setting: {
      get() {
        return this.$store.state.settings.showSettings
      }
    },
    navType: {
      get() {
        return this.$store.state.settings.navType
      }
    },
    showLogo: {
      get() {
        return this.$store.state.settings.sidebarLogo
      }
    }
  },
  mounted() {
    window.addEventListener('keydown', this.onHotkey)
  },
  beforeDestroy() {
    window.removeEventListener('keydown', this.onHotkey)
  },
  methods: {
    onHotkey(e) {
      // Ctrl/Cmd + J 呼出右侧最高法实务答复库抽屉（Ctrl+K 已被全局命令面板占用）
      if ((e.ctrlKey || e.metaKey) && String(e.key).toLowerCase() === 'j') {
        e.preventDefault()
        this.openKb()
      }
    },
    openKb() {
      const workbench = useWorkbenchStore()
      const currentCase = useCurrentCaseStore()
      // 选区即检索：编辑器里有选中文字时优先用它，否则退回案由检索词
      const selected = (workbench.selectionText || currentSelectionText() || '').trim()
      if (selected) {
        workbench.openKb({ keyword: selected, origin: '选区检索：' + selected })
        return
      }
      workbench.openKb({
        keyword: currentCase.kbSeed || currentCase.caseName || '',
        origin: currentCase.hasCase ? '案件：' + currentCase.caseName : '全局检索'
      })
    },
    toggleSideBar() {
      this.$store.dispatch('app/toggleSideBar')
    },
    openCommand() {
      this.$root.$emit('lv-command-open')
    },
    setLayout(event) {
      this.$emit('setLayout')
    },
    lockScreen() {
      const currentPath = this.$route.fullPath
      this.$store.dispatch('lock/lockScreen', currentPath).then(() => {
        this.$router.push('/lock')
      })
    },
    logout() {
      this.$confirm('确定注销并退出系统吗？', '提示', {
        confirmButtonText: '确定',
        cancelButtonText: '取消',
        type: 'warning'
      }).then(() => {
        this.$store.dispatch('LogOut').then(() => {
          location.href = '/index'
        })
      }).catch(() => {})
    }
  }
}
</script>

<style lang="scss" scoped>
.navbar.nav3 {
  .hamburger-container {
    display: none !important;
  }
}

.navbar {
  height: 50px;
  overflow: hidden;
  position: relative;
  background: rgba(255, 255, 255, .96);
  backdrop-filter: saturate(160%) blur(6px);
  border-bottom: 1px solid #e6e8eb;
  display: flex;
  align-items: center;
  box-sizing: border-box;

  .hamburger-container {
    line-height: 46px;
    height: 100%;
    cursor: pointer;
    transition: background .3s;
    -webkit-tap-highlight-color:transparent;
    display: flex;
    align-items: center;
    flex-shrink: 0;
    margin-right: 10px;

    &:hover {
      background: rgba(0, 0, 0, .025)
    }
  }

  // 品牌块（文字部分随屏宽收敛，保持克制）
  .lv-navbar-brand-text {
    display: inline-flex;
    flex-direction: column;
    align-items: flex-start;
    justify-content: center;
    line-height: 1;
  }

  .breadcrumb-container {
    flex-shrink: 0;
    min-width: 0;
  }

  .topmenu-container {
    position: absolute;
    left: 50px;
  }

  .topbar-container {
    flex: 1;
    min-width: 0;
    display: flex;
    align-items: center;
    overflow: hidden;
    margin-left: 8px;
  }

  .right-menu {
    height: 100%;
    line-height: 50px;
    display: flex;
    align-items: center;
    margin-left: auto;
    padding-right: 4px;

    &:focus {
      outline: none;
    }

    .right-menu-item {
      display: inline-block;
      padding: 0 8px;
      height: 100%;
      font-size: 17px;
      color: var(--lv-ink-3);
      vertical-align: text-bottom;

      &.hover-effect {
        cursor: pointer;
        transition: background .3s;

        &:hover {
          background: rgba(0, 0, 0, .025)
        }
      }
    }

    .avatar-container {
      margin-right: 0px;
      padding-right: 0px;

      .avatar-wrapper {
        margin-top: 10px;
        right: 8px;
        position: relative;

        .user-avatar {
          cursor: pointer;
          width: 30px;
          height: 30px;
          border-radius: 50%;
        }

        .lv-user-meta {
          display: flex;
          flex-direction: column;
          justify-content: center;
          margin-left: 8px;
          line-height: 1.15;
        }

        .user-nickname{
          position: static;
          font-size: 13px;
          font-weight: 600;
          color: var(--g-ink, var(--lv-ink-2));
          white-space: nowrap;
        }

        .lv-user-role {
          margin-top: 2px;
          font-size: 10.5px;
          font-weight: 400;
          letter-spacing: .04em;
          color: var(--g-muted, var(--lv-ink-3));
          white-space: nowrap;
        }

        .el-icon-caret-bottom {
          cursor: pointer;
          position: absolute;
          right: -20px;
          top: 25px;
          font-size: 12px;
        }
      }
    }
  }
}

@media (max-width: 1180px) {
  .navbar .lv-navbar-brand-text {
    display: none;
  }
}

.lv-kb-trigger {
  display: inline-flex !important;
  align-items: center;
  gap: 4px;
  max-width: 220px;
}

.lv-kb-trigger__short {
  display: none;
}

@media (max-width: 1439px) {
  .lv-kb-trigger__full {
    display: none;
  }

  .lv-kb-trigger__short {
    display: inline;
  }

  .lv-kb-trigger {
    max-width: 128px;
  }
}
</style>

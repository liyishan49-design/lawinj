<template>
  <div class="login lv-login-ink">
    <!-- 背景：白天白宣底，夜里墨底，按本机时间自动过渡 -->
    <div class="ink-bg" aria-hidden="true">
      <div class="bg-day">
        <span class="day-wash" />
        <span class="day-grid" />
      </div>
      <div class="bg-night">
        <span class="night-glow" />
        <span class="night-beam" />
      </div>
      <span class="ink-ring r1" />
      <span class="ink-ring r2" />
      <span class="ink-vignette" />
      <canvas ref="dust" class="ink-dust" />
    </div>

    <!-- 主体：牌匾 + 朱红印章 -->
    <div class="monument">
      <div class="slab">
        <div class="seal">
          <b>律</b>
          <svg class="trace" viewBox="0 0 150 150" aria-hidden="true">
            <rect x="3" y="3" width="144" height="144" rx="5" pathLength="600" />
          </svg>
        </div>
        <span class="lamp" />
        <span class="sheen" />
      </div>
      <div class="plinth" />
    </div>

    <!-- 文案与表单 -->
    <main class="panel">
      <h1 class="hd">现在开始</h1>
      <p class="sub">
        <i />
        <span>{{ title }}</span>
        <i />
      </p>

      <el-form ref="loginForm" :model="loginForm" :rules="loginRules" class="form">
        <el-form-item prop="username">
          <el-input v-model="loginForm.username" placeholder="账号" auto-complete="off">
            <svg-icon slot="prefix" icon-class="user" class="el-input__icon input-icon" />
          </el-input>
        </el-form-item>

        <el-form-item prop="password">
          <el-input
            v-model="loginForm.password"
            type="password"
            placeholder="密码"
            auto-complete="off"
            @keyup.enter.native="handleLogin"
          >
            <svg-icon slot="prefix" icon-class="password" class="el-input__icon input-icon" />
          </el-input>
        </el-form-item>

        <div class="options">
          <el-checkbox v-model="loginForm.rememberMe">记住密码</el-checkbox>
          <span class="hint">30 天内免登录</span>
        </div>

        <el-form-item class="submit">
          <el-button :loading="loading" class="btn" @click.native.prevent="handleLogin">
            <span v-if="!loading">登 录</span>
            <span v-else>登 录 中…</span>
          </el-button>
        </el-form-item>
      </el-form>

      <p class="terms">
        登录即表示你已阅读并同意《使用规范》与《隐私说明》；<br />
        合同与客户资料仅存放于本机或本所服务器。<br />
        首次登录必须修改初始密码，未修改前不能使用其它功能。
      </p>
    </main>

    <div class="foot">{{ footerContent }}</div>
  </div>
</template>

<script>
import Cookies from "js-cookie"
import { encrypt, decrypt } from '@/utils/jsencrypt'
import defaultSettings from '@/settings'

// 时段（本机时间）：白天 = 08:00–17:30 全白；17:30 起转墨；07:30–08:00 由墨转白
const DAWN_START = 7 * 60 + 30   // 07:30 开始发白
const DAWN_END = 8 * 60          // 08:00 白天
const DUSK_START = 17 * 60 + 30  // 17:30 入夜
const DUSK_END = 18 * 60         // 18:00 全墨
const DAY_DUST = [150, 45, 38]
const NIGHT_DUST = [214, 196, 164]

function smooth(t) {
  return t * t * (3 - 2 * t)
}

// 返回 0（白天白版）到 1（夜里墨版）之间的连续值
function nightFactor(d) {
  const m = d.getHours() * 60 + d.getMinutes() + d.getSeconds() / 60
  if (m < DAWN_START) return 1
  if (m < DAWN_END) return 1 - smooth((m - DAWN_START) / (DAWN_END - DAWN_START))
  if (m < DUSK_START) return 0
  if (m < DUSK_END) return smooth((m - DUSK_START) / (DUSK_END - DUSK_START))
  return 1
}

export default {
  name: "Login",
  data() {
    return {
      title: defaultSettings.title,
      footerContent: defaultSettings.footerContent,
      loginForm: {
        username: "admin",
        password: "",
        rememberMe: false
      },
      loginRules: {
        username: [{ required: true, trigger: "blur", message: "请输入您的账号" }],
        password: [{ required: true, trigger: "blur", message: "请输入您的密码" }]
      },
      loading: false,
      redirect: undefined,
      dustRGB: NIGHT_DUST
    }
  },
  watch: {
    $route: {
      handler: function(route) {
        this.redirect = route.query && route.query.redirect
      },
      immediate: true
    }
  },
  created() {
    this.getCookie()
  },
  mounted() {
    this.initParallax()
    this.initDayNight()
    this.initDust()
    document.addEventListener("visibilitychange", this.onVisible)
  },
  beforeDestroy() {
    window.removeEventListener("mousemove", this.onMove)
    window.removeEventListener("resize", this.onResize)
    document.removeEventListener("visibilitychange", this.onVisible)
    if (this.nvTimer) clearTimeout(this.nvTimer)
    if (this.raf) cancelAnimationFrame(this.raf)
  },
  methods: {
    getCookie() {
      const username = Cookies.get("username")
      const password = Cookies.get("password")
      const rememberMe = Cookies.get('rememberMe')
      this.loginForm = {
        username: username === undefined ? this.loginForm.username : username,
        password: password === undefined ? this.loginForm.password : decrypt(password),
        rememberMe: rememberMe === undefined ? false : Boolean(rememberMe)
      }
    },
    handleLogin() {
      this.$refs.loginForm.validate(valid => {
        if (valid) {
          this.loading = true
          if (this.loginForm.rememberMe) {
            Cookies.set("username", this.loginForm.username, { expires: 30 })
            Cookies.set("password", encrypt(this.loginForm.password), { expires: 30 })
            Cookies.set('rememberMe', this.loginForm.rememberMe, { expires: 30 })
          } else {
            Cookies.remove("username")
            Cookies.remove("password")
            Cookies.remove('rememberMe')
          }
          this.$store.dispatch("Login", this.loginForm).then(() => {
            this.$router.push({ path: this.redirect || "/" }).catch(()=>{})
          }).catch(() => {
            this.loading = false
          })
        }
      })
    },
    // 按本机时间算黑白程度：0 = 白宣底，1 = 墨底；每 20 秒刷新一次
    initDayNight() {
      const tick = () => {
        const nv = nightFactor(new Date())
        if (this.$el && this.$el.style) {
          this.$el.style.setProperty("--nv", nv.toFixed(3))
          this.$el.classList.toggle("is-night", nv >= 0.5)
        }
        this.dustRGB = [
          Math.round(DAY_DUST[0] + (NIGHT_DUST[0] - DAY_DUST[0]) * nv),
          Math.round(DAY_DUST[1] + (NIGHT_DUST[1] - DAY_DUST[1]) * nv),
          Math.round(DAY_DUST[2] + (NIGHT_DUST[2] - DAY_DUST[2]) * nv)
        ]
        this.nvTimer = setTimeout(tick, 20000)
      }
      tick()
    },
    onVisible() {
      if (!document.hidden) {
        if (this.nvTimer) clearTimeout(this.nvTimer)
        this.initDayNight()
      }
    },
    // 视差：鼠标移动时牌匾轻微转动、光晕偏移
    initParallax() {
      const el = this.$el
      this.onMove = e => {
        const x = (e.clientX / window.innerWidth - 0.5) * 2
        const y = (e.clientY / window.innerHeight - 0.5) * 2
        el.style.setProperty("--lx", x.toFixed(3))
        el.style.setProperty("--ly", y.toFixed(3))
      }
      window.addEventListener("mousemove", this.onMove)
    },
    // 浮尘：颜色随黑白程度在朱红与铜金之间过渡
    initDust() {
      const cv = this.$refs.dust
      if (!cv || !cv.getContext) return
      if (window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches) return
      const ctx = cv.getContext("2d")
      const dpr = window.devicePixelRatio || 1
      let W = 0, H = 0, dots = []
      const size = () => {
        W = cv.clientWidth
        H = cv.clientHeight
        cv.width = Math.max(1, Math.round(W * dpr))
        cv.height = Math.max(1, Math.round(H * dpr))
        ctx.setTransform(dpr, 0, 0, dpr, 0, 0)
        const n = Math.min(60, Math.round((W * H) / 34000))
        dots = []
        for (let i = 0; i < n; i++) {
          dots.push({
            x: Math.random() * W,
            y: Math.random() * H,
            r: Math.random() * 1.3 + 0.3,
            vy: -(Math.random() * 0.12 + 0.03),
            vx: (Math.random() - 0.5) * 0.08,
            a: Math.random() * 0.3 + 0.06
          })
        }
      }
      const tick = () => {
        ctx.clearRect(0, 0, W, H)
        const c = this.dustRGB
        for (let i = 0; i < dots.length; i++) {
          const d = dots[i]
          d.x += d.vx
          d.y += d.vy
          if (d.y < -6) { d.y = H + 6; d.x = Math.random() * W }
          if (d.x < -6) d.x = W + 6
          if (d.x > W + 6) d.x = -6
          ctx.beginPath()
          ctx.arc(d.x, d.y, d.r, 0, 6.2832)
          ctx.fillStyle = "rgba(" + c[0] + "," + c[1] + "," + c[2] + "," + d.a + ")"
          ctx.fill()
        }
        this.raf = requestAnimationFrame(tick)
      }
      this.onResize = size
      size()
      window.addEventListener("resize", this.onResize)
      tick()
    }
  }
}
</script>

<style rel="stylesheet/scss" lang="scss" scoped>
/* 登录页随本机时间自动在「白宣底」与「墨底」之间过渡：
   --nv = 0 白天（白底黑字），--nv = 1 夜里（墨底米字），中间值是黎明/黄昏的连续过渡。
   颜色一律用字面值 + color-mix 计算，不引用 --lv-* 令牌，避免被全站日夜模式覆盖。 */

.login {
  --nv: 0;
  --nv-p: calc(var(--nv) * 100%);
  --lx: 0;
  --ly: 0;

  /* 色彩：白天 → 夜里 连续混色 */
  --c-bg: color-mix(in srgb, #fbfaf7, #0b0d0e var(--nv-p));
  --c-ink: color-mix(in srgb, #191917, #f3eee6 var(--nv-p));
  --c-ink-2: color-mix(in srgb, #6d6a64, #9a9288 var(--nv-p));
  --c-ink-3: color-mix(in srgb, #a5a09a, #6f6960 var(--nv-p));
  --c-ink-4: color-mix(in srgb, #b3aea6, #5f5a52 var(--nv-p));
  --c-line: color-mix(in srgb, rgba(24, 24, 22, 0.18), rgba(200, 161, 90, 0.26) var(--nv-p));
  --c-line-hover: color-mix(in srgb, rgba(168, 35, 31, 0.45), rgba(200, 161, 90, 0.45) var(--nv-p));
  --c-focus: color-mix(in srgb, #a8231f, #c8a15a var(--nv-p));
  --c-icon: color-mix(in srgb, #8d887f, rgba(200, 161, 90, 0.55) var(--nv-p));
  --c-ring: color-mix(in srgb, rgba(168, 35, 31, 0.26), rgba(200, 161, 90, 0.3) var(--nv-p));
  --c-hair: color-mix(in srgb, rgba(168, 35, 31, 0.5), rgba(200, 161, 90, 0.55) var(--nv-p));
  --c-plinth: color-mix(in srgb, rgba(80, 60, 45, 0.22), rgba(0, 0, 0, 0.92) var(--nv-p));
  --c-trace: color-mix(in srgb, rgba(168, 35, 31, 0.85), rgba(232, 205, 156, 0.9) var(--nv-p));

  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: flex-start;
  min-height: 100%;
  padding: 56px 24px 28px;
  overflow: hidden;
  background: var(--c-bg);
  color: var(--c-ink);
  font-family: "Microsoft YaHei", "PingFang SC", -apple-system, "Segoe UI", Arial, sans-serif;
  -webkit-font-smoothing: antialiased;
}

/* ---------- 背景两层：白宣 / 墨底，用不透明度交叉淡入 ---------- */
.ink-bg {
  position: absolute;
  inset: 0;
  pointer-events: none;
}

.bg-day,
.bg-night {
  position: absolute;
  inset: 0;
}

.bg-day {
  opacity: calc(1 - var(--nv));
}

.day-wash {
  position: absolute;
  inset: 0;
  background:
    radial-gradient(ellipse 60% 46% at 50% 6%, rgba(168, 35, 31, 0.055), transparent 62%),
    radial-gradient(ellipse 76% 60% at 50% 52%, rgba(176, 138, 78, 0.05), transparent 70%);
}

.day-grid {
  position: absolute;
  inset: 0;
  opacity: 0.55;
  background-image:
    linear-gradient(rgba(24, 24, 22, 0.03) 1px, transparent 1px),
    linear-gradient(90deg, rgba(24, 24, 22, 0.03) 1px, transparent 1px);
  background-size: 34px 34px;
  -webkit-mask-image: radial-gradient(ellipse 62% 58% at 50% 42%, #000 30%, transparent 78%);
  mask-image: radial-gradient(ellipse 62% 58% at 50% 42%, #000 30%, transparent 78%);
}

.bg-night {
  opacity: var(--nv);
}

.night-glow {
  position: absolute;
  inset: 0;
  background: radial-gradient(
    ellipse 40% 56% at calc(50% + var(--lx) * 6%) 46%,
    rgba(120, 92, 62, 0.34) 0%,
    rgba(58, 46, 36, 0.22) 32%,
    rgba(14, 16, 17, 0.86) 66%,
    #0b0d0e 86%
  );
}

.night-beam {
  position: absolute;
  left: 50%;
  top: -260px;
  width: 560px;
  height: 600px;
  margin-left: -280px;
  background: linear-gradient(
    rgba(226, 214, 190, 0.1),
    rgba(226, 214, 190, 0.03) 66%,
    rgba(226, 214, 190, 0)
  );
  clip-path: polygon(44% 0, 56% 0, 100% 100%, 0 100%);
  filter: blur(34px);
  transform-origin: 50% 100%;
  transform: rotate(calc(var(--lx) * 6deg));
}

.ink-ring {
  position: absolute;
  left: 50%;
  top: 486px;
  width: 300px;
  height: 46px;
  margin-left: -150px;
  border-radius: 50%;
  border: 1px solid var(--c-ring);
  opacity: 0;
  animation: inkRing 11s cubic-bezier(0.2, 0.6, 0.3, 1) infinite;
}

.ink-ring.r2 {
  animation-delay: 5.5s;
}

.ink-dust {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
}

.ink-vignette {
  position: absolute;
  inset: 0;
  background: radial-gradient(
    ellipse 84% 86% at 50% 44%,
    transparent 56%,
    rgba(0, 0, 0, calc(0.05 + var(--nv) * 0.67)) 100%
  );
}

/* ---------- 牌匾 ---------- */
.monument {
  position: relative;
  z-index: 2;
  display: flex;
  flex-direction: column;
  align-items: center;
  animation: inkLand 1.1s cubic-bezier(0.2, 0.8, 0.2, 1) both;
}

.slab {
  position: relative;
  width: 258px;
  height: 258px;
  border-radius: 12px;
  display: grid;
  place-items: center;
  /* 白天：白瓷 */
  background: linear-gradient(180deg, #ffffff, #f7f5f0 62%, #efece5);
  box-shadow:
    inset 0 0 0 1px rgba(168, 35, 31, 0.26),
    inset 0 0 0 6px rgba(255, 255, 255, 0.9),
    0 22px 40px -26px rgba(60, 40, 30, 0.42),
    0 2px 6px rgba(60, 40, 30, 0.06);
  transform: perspective(1000px) rotateY(calc(var(--lx) * 7deg)) rotateX(calc(var(--ly) * -5deg));
  transition: transform 0.5s ease-out;
}

/* 夜里：墨玉，叠在上面按 --nv 淡入 */
.slab::before {
  content: "";
  position: absolute;
  inset: 0;
  border-radius: inherit;
  opacity: var(--nv);
  background: linear-gradient(178deg, #24282b 0%, #14171a 46%, #08090a 100%);
  box-shadow:
    inset 0 1px 0 rgba(255, 255, 255, 0.28),
    inset 0 0 0 1px rgba(200, 161, 90, 0.3),
    inset 0 -14px 30px rgba(0, 0, 0, 0.8);
}

.seal {
  position: relative;
  z-index: 1;
  width: 132px;
  height: 132px;
  border-radius: 6px;
  display: grid;
  place-items: center;
  background: linear-gradient(160deg, #b22924, #a8231f 40%, #8d1c19 100%);
  box-shadow:
    inset 0 0 0 1px rgba(255, 255, 255, 0.32),
    inset 0 0 0 5px rgba(255, 255, 255, 0.1),
    0 10px 20px -12px rgba(141, 28, 25, 0.7);
}

.seal b {
  font-family: "Songti SC", "STSong", "SimSun", serif;
  font-size: 82px;
  line-height: 1;
  font-weight: 700;
  color: #fff6ef;
  text-shadow: 0 1px 0 rgba(0, 0, 0, 0.18);
}

/* 印章外框缓慢走一圈的描边流光 */
.trace {
  position: absolute;
  inset: -9px;
  width: calc(100% + 18px);
  height: calc(100% + 18px);
  overflow: visible;
}

.trace rect {
  fill: none;
  stroke: var(--c-trace);
  stroke-width: 2;
  stroke-linejoin: round;
  stroke-dasharray: 52 548;
  animation: inkTrace 9s linear infinite;
  filter: drop-shadow(0 0 3px rgba(168, 35, 31, calc(0.2 + var(--nv) * 0.3)));
}

.lamp {
  position: absolute;
  z-index: 1;
  top: 22px;
  right: 24px;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: color-mix(in srgb, #a8231f, #e8cd9c var(--nv-p));
  box-shadow: 0 0 8px 1px color-mix(in srgb, rgba(168, 35, 31, 0.4), rgba(232, 205, 156, 0.75) var(--nv-p));
  animation: inkLamp 4.5s ease-in-out infinite;
}

.sheen {
  position: absolute;
  z-index: 1;
  inset: 0;
  border-radius: inherit;
  pointer-events: none;
  background: linear-gradient(
    116deg,
    transparent 38%,
    rgba(255, 255, 255, calc(0.24 - var(--nv) * 0.14)) 48%,
    rgba(255, 255, 255, 0.02) 55%,
    transparent 63%
  );
  background-size: 260% 100%;
  background-position: calc(50% - var(--lx) * 55%) 0;
}

.plinth {
  width: 210px;
  height: 26px;
  margin-top: 18px;
  border-radius: 50%;
  background: radial-gradient(ellipse at 50% 50%, var(--c-plinth), transparent 72%);
  filter: blur(5px);
}

/* ---------- 文案与表单 ---------- */
.panel {
  position: relative;
  z-index: 2;
  width: 328px;
  margin-top: 26px;
  text-align: center;
  animation: inkRise 0.9s 0.25s cubic-bezier(0.2, 0.8, 0.2, 1) both;
}

.hd {
  margin: 0;
  font-family: "Songti SC", "STSong", "SimSun", serif;
  font-size: 31px;
  font-weight: 600;
  letter-spacing: 0.16em;
  text-indent: 0.16em;
  color: var(--c-ink);
}

.sub {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  margin: 12px 0 30px;
  font-size: 11.5px;
  letter-spacing: 0.22em;
  color: var(--c-ink-3);
  white-space: nowrap;
}

.sub i {
  width: 26px;
  height: 1px;
  background: linear-gradient(90deg, transparent, var(--c-hair));
}

.sub i:last-child {
  background: linear-gradient(90deg, var(--c-hair), transparent);
}

.form {
  text-align: left;
}

.form ::v-deep .el-form-item {
  margin-bottom: 20px;
}

/* 输入：下划线式（登录页自带配色，用 !important 压过全站 el-input 规则） */
.login .form ::v-deep .el-input__inner {
  height: 46px !important;
  padding-left: 28px !important;
  padding-right: 2px !important;
  background: transparent !important;
  border: 0 !important;
  border-bottom: 1px solid var(--c-line) !important;
  border-radius: 0 !important;
  box-shadow: none !important;
  color: var(--c-ink) !important;
  font-size: 14.5px;
  letter-spacing: 0.04em;
  transition: border-color 0.25s, box-shadow 0.25s;
}

.login .form ::v-deep .el-input__inner::placeholder {
  color: var(--c-ink-3) !important;
  letter-spacing: 0.12em;
}

.login .form ::v-deep .el-input__inner:hover {
  border-bottom-color: var(--c-line-hover) !important;
}

.login .form ::v-deep .el-input__inner:focus {
  border-bottom-color: var(--c-focus) !important;
  box-shadow: 0 1px 0 0 var(--c-focus) !important;
}

/* 浏览器自动填充时别变蓝底/黄底 */
.login .form ::v-deep .el-input__inner:-webkit-autofill,
.login .form ::v-deep .el-input__inner:-webkit-autofill:hover,
.login .form ::v-deep .el-input__inner:-webkit-autofill:focus {
  -webkit-text-fill-color: var(--c-ink) !important;
  -webkit-box-shadow: 0 0 0 1000px var(--c-bg) inset !important;
  caret-color: var(--c-ink);
}

.login .form ::v-deep .el-input__icon {
  width: 22px;
  line-height: 46px;
  font-size: 15px;
  color: var(--c-icon) !important;
}

.login .form ::v-deep .el-form-item.is-error .el-input__inner {
  border-bottom-color: #c0563f !important;
}

.login .form ::v-deep .el-form-item__error {
  padding-top: 5px;
  font-size: 11.5px;
  color: #c0563f;
  letter-spacing: 0.06em;
}

/* 记住密码 */
.options {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: 2px 0 26px;
}

.login .options ::v-deep .el-checkbox__label {
  font-size: 12.5px !important;
  color: var(--c-ink-2) !important;
  letter-spacing: 0.06em;
}

.login .options ::v-deep .el-checkbox__inner {
  width: 14px !important;
  height: 14px !important;
  border-radius: 2px !important;
  background: transparent !important;
  border-color: var(--c-line-hover) !important;
}

.login .options ::v-deep .el-checkbox__inner::after {
  left: 4px !important;
  top: 1px !important;
  border-width: 1px !important;
}

.login .options ::v-deep .el-checkbox__input.is-checked .el-checkbox__inner {
  background: #a8231f !important;
  border-color: #a8231f !important;
}

.hint {
  font-size: 12px;
  color: var(--c-ink-3);
  letter-spacing: 0.06em;
}

/* 登录按钮：朱红实心，方角 */
.submit {
  margin-bottom: 0;
}

.login .submit .btn {
  width: 100%;
  height: 46px;
  border: 0;
  border-radius: 4px;
  background: linear-gradient(180deg, #b22924, #981d19) !important;
  border-color: transparent !important;
  color: #fff7f0 !important;
  font-size: 14.5px;
  letter-spacing: 0.34em;
  text-indent: 0.34em;
  box-shadow: 0 10px 20px -12px rgba(168, 35, 31, 0.6), inset 0 1px 0 rgba(255, 255, 255, 0.22) !important;
  transition: transform 0.2s, box-shadow 0.25s, background 0.25s;
}

.login .submit .btn:hover,
.login .submit .btn:focus {
  background: linear-gradient(180deg, #bf2f29, #a5211c) !important;
  color: #fff7f0 !important;
  transform: translateY(-1px);
  box-shadow: 0 14px 24px -12px rgba(168, 35, 31, 0.7), inset 0 1px 0 rgba(255, 255, 255, 0.26);
}

.login .submit .btn.is-loading {
  opacity: 0.86;
}

.terms {
  margin: 22px 0 0;
  font-size: 11.5px;
  line-height: 1.9;
  color: var(--c-ink-3);
  letter-spacing: 0.04em;
}

/* 页脚 */
.foot {
  position: relative;
  z-index: 2;
  margin-top: auto;
  padding-top: 26px;
  font-size: 11px;
  letter-spacing: 0.1em;
  color: var(--c-ink-4);
}

/* ---------- 动效 ---------- */
@keyframes inkLand {
  from { opacity: 0; transform: translateY(-26px) scale(0.98); filter: blur(8px); }
}

@keyframes inkRise {
  from { opacity: 0; transform: translateY(12px); }
}

@keyframes inkTrace {
  to { stroke-dashoffset: -600; }
}

@keyframes inkLamp {
  0%, 100% { opacity: 0.45; }
  50% { opacity: 1; }
}

@keyframes inkRing {
  0% { transform: scale(1); opacity: 0; }
  10% { opacity: 0.55; }
  100% { transform: scale(3.4); opacity: 0; }
}

@media (prefers-reduced-motion: reduce) {
  .monument, .panel, .trace rect, .lamp, .ink-ring {
    animation: none !important;
  }
  .slab { transition: none; }
}

/* ---------- 窄屏 ---------- */
@media (max-width: 520px) {
  .login {
    padding: 34px 20px 20px;
  }
  .slab {
    width: 188px;
    height: 188px;
  }
  .seal {
    width: 96px;
    height: 96px;
  }
  .seal b {
    font-size: 58px;
  }
  .plinth {
    width: 160px;
    margin-top: 14px;
  }
  .panel {
    width: 100%;
    max-width: 328px;
    margin-top: 18px;
  }
  .hd {
    font-size: 25px;
  }
  .sub {
    margin-bottom: 24px;
  }
  .ink-ring {
    top: 366px;
  }
}
</style>

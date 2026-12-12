// 律衡客户端 · WebView2 外壳
// 编译：csc.exe /target:winexe /out:律衡客户端.exe Client.cs /r:lib\*.dll /r:System.Windows.Forms.dll /r:System.Drawing.dll
using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.Text;
using System.Threading;
using System.Windows.Forms;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;
using Microsoft.Win32;
using System.Security.Cryptography.X509Certificates;
using System.Reflection;

namespace LawDesk
{
    static class Program
    {
        [System.Runtime.InteropServices.DllImport("shell32.dll", CharSet = System.Runtime.InteropServices.CharSet.Unicode)]
        static extern int SetCurrentProcessExplicitAppUserModelID(string appId);

        [STAThread]
        static void Main()
        {
            try { SetCurrentProcessExplicitAppUserModelID("LawDesk.Client"); } catch { }
            EnsureCertTrusted();
            bool created;
            using (Mutex m = new Mutex(true, "Global\\LawDeskClientWv2", out created))
            {
                if (!created) { return; }
                Application.EnableVisualStyles();
                Application.SetCompatibleTextRenderingDefault(false);
                Application.Run(new MainForm());
            }
        }
        // ---------------------------------------------------------------
        // 首次运行时把自己签发的代码签名证书装进当前用户的信任存储。
        // 这样解压后直接双击就能显示真实发布者，不需要任何额外步骤。
        // 只写 CurrentUser 存储，不需要管理员权限；失败也只是少个"发布者"显示。
        // ---------------------------------------------------------------
        const string CertThumbprint = "9A76C47A88897784E94286798D53430C88EA96AC";

        static void EnsureCertTrusted()
        {
            try
            {
                foreach (StoreName sn in new[] { StoreName.Root, StoreName.TrustedPublisher })
                {
                    bool missing;
                    using (var st = new X509Store(sn, StoreLocation.CurrentUser))
                    {
                        st.Open(OpenFlags.ReadOnly);
                        missing = st.Certificates.Find(X509FindType.FindByThumbprint, CertThumbprint, false).Count == 0;
                        st.Close();
                    }
                    if (missing) { InstallCert(sn); }
                }
            }
            catch (Exception ex)
            {
                try { AppConfig.Boot("cert trust skipped: " + ex.Message); } catch { }
            }
        }

        static void InstallCert(StoreName sn)
        {
            var asm = Assembly.GetExecutingAssembly();
            using (var rs = asm.GetManifestResourceStream("LvhengCodeSigning.cer"))
            {
                if (rs == null) { AppConfig.Boot("cert resource missing"); return; }
                var buf = new byte[rs.Length];
                int read = 0;
                while (read < buf.Length)
                {
                    int n = rs.Read(buf, read, buf.Length - read);
                    if (n <= 0) break;
                    read += n;
                }
                var cert = new X509Certificate2(buf);
                using (var st = new X509Store(sn, StoreLocation.CurrentUser))
                {
                    st.Open(OpenFlags.ReadWrite);
                    st.Add(cert);
                    st.Close();
                }
                AppConfig.Boot("cert installed to " + sn);
            }
        }

    }


    public class AppConfig
    {
        public string ServerUrl = "http://localhost:8080";
        public string CloseAction = "tray";
        public string Autostart = "off";

        static string Dir { get { return Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "LawDesk"); } }
        public static string FilePath { get { return Path.Combine(Dir, "client.ini"); } }
        public static string BootLogPath { get { return Path.Combine(Dir, "boot.log"); } }

        public static void Boot(string msg)
        {
            string line = DateTime.Now.ToString("yyyy-MM-dd HH:mm:ss") + "  " + msg + Environment.NewLine;
            try
            {
                if (!Directory.Exists(Dir)) Directory.CreateDirectory(Dir);
                System.IO.File.AppendAllText(BootLogPath, line, Encoding.UTF8);
            }
            catch { }
            try
            {
                string d = Path.Combine(AppDomain.CurrentDomain.BaseDirectory, "logs");
                if (!Directory.Exists(d)) Directory.CreateDirectory(d);
                System.IO.File.AppendAllText(Path.Combine(d, "client.log"), line, Encoding.UTF8);
            }
            catch { }
        }

        public static AppConfig Load()
        {
            AppConfig c = new AppConfig();
            try
            {
                if (System.IO.File.Exists(FilePath))
                {
                    foreach (string line in System.IO.File.ReadAllLines(FilePath, Encoding.UTF8))
                    {
                        int eq = line.IndexOf('=');
                        if (eq <= 0) continue;
                        string k = line.Substring(0, eq).Trim();
                        string v = line.Substring(eq + 1).Trim();
                        if (k == "serverUrl" && v.Length > 0) c.ServerUrl = v;
                        else if (k == "closeAction" && (v == "tray" || v == "exit")) c.CloseAction = v;
                        else if (k == "autostart" && (v == "on" || v == "off")) c.Autostart = v;
                    }
                }
                else c.Save();
            }
            catch { }
            return c;
        }

        public void Save()
        {
            try
            {
                if (!Directory.Exists(Dir)) Directory.CreateDirectory(Dir);
                StringBuilder sb = new StringBuilder();
                sb.AppendLine("# LawinJ 客户端配置（改完重启客户端生效）");
                sb.AppendLine("# serverUrl：服务器地址，例如 http://192.168.1.10:8080");
                sb.AppendLine("# closeAction：tray=最小化到托盘 / exit=退出程序");
                sb.AppendLine("# autostart：on=开机自启 / off=不自启");
                sb.AppendLine("serverUrl=" + ServerUrl);
                sb.AppendLine("closeAction=" + CloseAction);
                sb.AppendLine("autostart=" + Autostart);
                System.IO.File.WriteAllText(FilePath, sb.ToString(), Encoding.UTF8);
            }
            catch { }
        }
    }

    public class MainForm : Form
    {
        const string RunKey = @"Software\Microsoft\Windows\CurrentVersion\Run";
        const string RunName = "LawDeskClient";
        const string Title = "LawinJ · 合同与法务工作台";
        // WebView2 user data folder must be ASCII-only; a Chinese path can break browser launch
        static bool HasNonAsciiPath()
        {
            foreach (char c in AppDomain.CurrentDomain.BaseDirectory)
            {
                if (c > 127) return true;
            }
            return false;
        }

        /* 换了新版本的交付包以后，旧内核缓存会把界面留在上一版；比对 exe 时间戳，变了就清一次
           缓存目录（只清 WebView2 的数据目录，不动 client.ini 与日志）。 */
        static void ResetUiCacheIfChanged()
        {
            try
            {
                string baseDir = Path.Combine(
                    Environment.GetFolderPath(Environment.SpecialFolder.CommonApplicationData), "LawDesk");
                string marker = Path.Combine(baseDir, "ui-version.txt");
                string stamp = new FileInfo(Application.ExecutablePath).LastWriteTimeUtc.Ticks.ToString();
                string old = "";
                try { if (File.Exists(marker)) old = File.ReadAllText(marker).Trim(); } catch { }
                if (old == stamp) return;
                string wvDir = WebViewDataDir();
                try { if (Directory.Exists(wvDir)) Directory.Delete(wvDir, true); } catch (Exception ex) { AppConfig.Boot("cache purge failed: " + ex.Message); }
                try
                {
                    if (!Directory.Exists(baseDir)) Directory.CreateDirectory(baseDir);
                    File.WriteAllText(marker, stamp);
                }
                catch (Exception ex) { AppConfig.Boot("cache marker failed: " + ex.Message); }
                AppConfig.Boot("ui cache reset for new build (" + stamp + ")");
            }
            catch (Exception ex) { AppConfig.Boot("cache check failed: " + ex.Message); }
        }

        static string WebViewDataDir()
        {
            // override for diagnostics / multi-instance isolation
            string ov = Environment.GetEnvironmentVariable("LV_WEBDATA");
            string d = string.IsNullOrEmpty(ov)
                ? Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.CommonApplicationData), "LawDesk", "WebView2")
                : ov;
            try { if (!Directory.Exists(d)) Directory.CreateDirectory(d); } catch { }
            return d;
        }

        readonly string root;
        readonly AppConfig cfg;
        WebView2 wv;
        NotifyIcon tray;
        bool offlineShown;
        bool browserReady;

        public MainForm()
        {
            root = Path.GetDirectoryName(Application.ExecutablePath);
            cfg = AppConfig.Load();
            AppConfig.Boot("MainForm init, server=" + cfg.ServerUrl);

            Text = Title;
            Width = 1280; Height = 860;
            MinimumSize = new Size(1000, 640);
            StartPosition = FormStartPosition.CenterScreen;
            BackColor = Color.FromArgb(244, 241, 234);
            string ico = Path.Combine(root, "assets\\app.ico");
            try { if (System.IO.File.Exists(ico)) Icon = new Icon(ico); } catch { }
            try { ShowIcon = true; } catch { }

            wv = new WebView2();
            wv.Dock = DockStyle.Fill;
            try
            {
                CoreWebView2CreationProperties cp = new CoreWebView2CreationProperties();
                ResetUiCacheIfChanged();
                cp.UserDataFolder = WebViewDataDir();
                string extraArgs = Environment.GetEnvironmentVariable("LV_WEBARGS");
                if (!string.IsNullOrEmpty(extraArgs)) cp.AdditionalBrowserArguments = extraArgs;
                wv.CreationProperties = cp;
            }
            catch (Exception ex) { AppConfig.Boot("CreationProperties failed: " + ex.Message); }
            Controls.Add(wv);

            Shown += OnShown;
            FormClosing += OnClosing;
            BuildTray();
            SyncAutostart();
        }

        /* ---------- 托盘 ---------- */
        void BuildTray()
        {
            tray = new NotifyIcon();
            string ico = Path.Combine(root, "assets\\app.ico");
            try { tray.Icon = System.IO.File.Exists(ico) ? new Icon(ico) : SystemIcons.Application; }
            catch { tray.Icon = SystemIcons.Application; }
            tray.Text = Title;
            tray.Visible = true;
            tray.DoubleClick += delegate { ShowMain(); };

            ContextMenuStrip menu = new ContextMenuStrip();
            menu.Items.Add("打开 LawinJ", null, delegate { ShowMain(); });
            menu.Items.Add(new ToolStripSeparator());
            menu.Items.Add("重新连接服务器", null, delegate { OpenApp(); ShowMain(); });
            ToolStripMenuItem srv = new ToolStripMenuItem("服务器：" + cfg.ServerUrl);
            srv.Enabled = false;
            menu.Items.Add(srv);
            menu.Items.Add(new ToolStripSeparator());

            ToolStripMenuItem auto = new ToolStripMenuItem("开机自动启动");
            auto.CheckOnClick = true;
            auto.Checked = AutostartOn();
            auto.Click += delegate { SetAutostart(auto.Checked); };
            menu.Items.Add(auto);

            ToolStripMenuItem close = new ToolStripMenuItem("关闭窗口时");
            ToolStripMenuItem t1 = new ToolStripMenuItem("最小化到托盘（推荐）");
            ToolStripMenuItem t2 = new ToolStripMenuItem("退出程序");
            t1.CheckOnClick = true; t2.CheckOnClick = true;
            t1.Checked = cfg.CloseAction == "tray";
            t2.Checked = cfg.CloseAction == "exit";
            t1.Click += delegate { cfg.CloseAction = "tray"; cfg.Save(); t1.Checked = true; t2.Checked = false; };
            t2.Click += delegate { cfg.CloseAction = "exit"; cfg.Save(); t1.Checked = false; t2.Checked = true; };
            close.DropDownItems.Add(t1);
            close.DropDownItems.Add(t2);
            menu.Items.Add(close);
            menu.Items.Add(new ToolStripSeparator());

            menu.Items.Add("打开配置文件…", null, delegate { try { Process.Start("notepad.exe", AppConfig.FilePath); } catch { } });
            menu.Items.Add("关于 LawinJ", null, delegate { ShowAbout(); });
            menu.Items.Add(new ToolStripSeparator());
            menu.Items.Add("退出", null, delegate { ExitApp(); });
            tray.ContextMenuStrip = menu;
        }

        void ShowAbout()
        {
            string msg = "LawinJ · 合同与法务工作台　客户端\r\n\r\n"
                + "版本：WebView2 客户端 1.0\r\n"
                + "服务器：" + cfg.ServerUrl + "\r\n"
                + "配置文件：" + AppConfig.FilePath + "\r\n\r\n"
                + "本程序只是浏览器外壳，业务数据都在服务器上，本机不保存案件与合同内容。";
            MessageBox.Show(this, msg, "关于 LawinJ", MessageBoxButtons.OK, MessageBoxIcon.Information);
        }

        void ShowMain()
        {
            Show();
            if (WindowState == FormWindowState.Minimized) WindowState = FormWindowState.Normal;
            Activate();
        }

        void ExitApp()
        {
            try { if (tray != null) tray.Visible = false; } catch { }
            Application.Exit();
        }

        /* ---------- 自启 ---------- */
        bool AutostartOn()
        {
            try
            {
                using (RegistryKey k = Registry.CurrentUser.OpenSubKey(RunKey, false))
                {
                    if (k == null) return false;
                    return k.GetValue(RunName) != null;
                }
            }
            catch { return false; }
        }

        void SetAutostart(bool on)
        {
            try
            {
                using (RegistryKey k = Registry.CurrentUser.CreateSubKey(RunKey))
                {
                    if (k == null) return;
                    if (on) k.SetValue(RunName, "\"" + Application.ExecutablePath + "\"");
                    else k.DeleteValue(RunName, false);
                }
                cfg.Autostart = on ? "on" : "off";
                cfg.Save();
            }
            catch { }
        }

        void SyncAutostart()
        {
            bool on = AutostartOn();
            cfg.Autostart = on ? "on" : "off";
            cfg.Save();
        }

        /* ---------- 浏览器 ---------- */
        async void OnShown(object sender, EventArgs e)
        {
            try
            {
                string avail = "?";
                try { avail = CoreWebView2Environment.GetAvailableBrowserVersionString(); }
                catch (Exception exv) { AppConfig.Boot("GetAvailableBrowserVersionString failed: " + exv.Message); }
                AppConfig.Boot("runtime version = " + avail + " ; udd = " + WebViewDataDir()
                    + " ; hwnd = " + wv.Handle.ToInt64());

                await wv.EnsureCoreWebView2Async(null);
                AppConfig.Boot("core ready");

                // 每次启动清一次浏览器缓存：交付包换版后网页资源（css/js）改名，不清会继续用旧样式。
                try
                {
                    await wv.CoreWebView2.CallDevToolsProtocolMethodAsync("Network.clearBrowserCache", "{}");
                    AppConfig.Boot("browser cache cleared");
                }
                catch (Exception cacheEx)
                {
                    AppConfig.Boot("cache clear skipped: " + cacheEx.Message);
                }

                wv.CoreWebView2.Settings.AreDevToolsEnabled = false;
                wv.CoreWebView2.Settings.IsStatusBarEnabled = false;
                wv.CoreWebView2.Settings.AreDefaultContextMenusEnabled = true;
                wv.CoreWebView2.Settings.IsPasswordAutosaveEnabled = true;

                wv.CoreWebView2.NavigationCompleted += OnNavCompleted;
                wv.CoreWebView2.NewWindowRequested += OnNewWindow;
                wv.CoreWebView2.WebMessageReceived += OnWebMessage;

                browserReady = true;
                AppConfig.Boot("WebView2 ready");
                OpenApp();
            }
            catch (Exception ex)
            {
                AppConfig.Boot("WebView2 init failed: " + ex.GetType().FullName + " :: " + ex.ToString());
                string hint = HasNonAsciiPath()
                    ? "客户端所在的文件夹路径含中文。WebView2 内核要求安装目录为纯英文路径（如 D:\\LawDeskClient），请把整个客户端文件夹移到英文路径下再打开。"
                    : "请确认本机已安装 Microsoft Edge / WebView2 运行时。";
                MessageBox.Show(this, "浏览器内核启动失败：" + ex.Message + Environment.NewLine + Environment.NewLine + hint,
                    "LawinJ", MessageBoxButtons.OK, MessageBoxIcon.Error);
                ShowOffline("浏览器内核启动失败：" + ex.Message);
            }
        }

        void OpenApp()
        {
            offlineShown = false;
            if (!browserReady) return;
            try
            {
                wv.CoreWebView2.Navigate(cfg.ServerUrl);
                Text = Title;
                AppConfig.Boot("navigate -> " + cfg.ServerUrl);
            }
            catch (Exception ex) { AppConfig.Boot("navigate error: " + ex.Message); }
        }

        void OnNavCompleted(object sender, CoreWebView2NavigationCompletedEventArgs e)
        {
            AppConfig.Boot("nav done success=" + e.IsSuccess + " status=" + e.WebErrorStatus
                + " url=" + (wv.CoreWebView2 != null ? wv.CoreWebView2.Source : "?"));
            if (!e.IsSuccess)
            {
                AppConfig.Boot("nav failed: " + e.WebErrorStatus);
                ShowOffline("无法连接服务器（" + e.WebErrorStatus + "）");
            }
        }

        void OnNewWindow(object sender, CoreWebView2NewWindowRequestedEventArgs e)
        {
            e.Handled = true;
            try { Process.Start(e.Uri); } catch { }
        }

        void OnWebMessage(object sender, CoreWebView2WebMessageReceivedEventArgs e)
        {
            try
            {
                string msg = e.TryGetWebMessageAsString();
                if (msg == null) return;
                if (msg.IndexOf("retry", StringComparison.Ordinal) >= 0) OpenApp();
                else if (msg.IndexOf("config", StringComparison.Ordinal) >= 0) Process.Start("notepad.exe", AppConfig.FilePath);
                else if (msg.IndexOf("quit", StringComparison.Ordinal) >= 0) ExitApp();
            }
            catch { }
        }

        void ShowOffline(string reason)
        {
            try
            {
                string p = Path.Combine(root, "offline.html");
                if (!System.IO.File.Exists(p) || !browserReady) return;
                string html = System.IO.File.ReadAllText(p, Encoding.UTF8);
                html = html.Replace("{{REASON}}", System.Security.SecurityElement.Escape(reason));
                html = html.Replace("{{SERVER}}", System.Security.SecurityElement.Escape(cfg.ServerUrl));
                offlineShown = true;
                wv.CoreWebView2.NavigateToString(html);
            }
            catch (Exception ex) { AppConfig.Boot("offline error: " + ex.Message); }
        }

        void OnClosing(object sender, FormClosingEventArgs e)
        {
            if (cfg.CloseAction == "tray" && e.CloseReason == CloseReason.UserClosing)
            {
                e.Cancel = true;
                Hide();
                HideToTrayHint();
            }
        }

        bool hinted;
        void HideToTrayHint()
        {
            if (hinted) return;
            hinted = true;
            try
            {
                tray.BalloonTipTitle = "LawinJ 仍在后台运行";
                tray.BalloonTipText = "客户端已最小化到托盘。要彻底退出，请右键托盘图标选择「退出」。";
                tray.BalloonTipIcon = ToolTipIcon.Info;
                tray.ShowBalloonTip(3000);
            }
            catch { }
        }

        protected override void Dispose(bool disposing)
        {
            if (disposing && tray != null) { tray.Visible = false; tray.Dispose(); }
            base.Dispose(disposing);
        }
    }
}
